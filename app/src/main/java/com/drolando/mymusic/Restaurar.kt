package com.drolando.mymusic

import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

data class Analisis(
    val archivo: String, val bytes: Long, val mime: String, val formato: String, val sinPerdida: Boolean,
    val duracionMs: Long, val kbpsReal: Int, val kbpsDeclarado: Int, val hz: Int, val canales: Int,
    val corteHz: Int, val rmsDb: Float, val picoDb: Float, val recortePct: Float, val correlacion: Float,
    val dc: Float, val espectro: FloatArray, val nota: Int, val calidad: String,
    val hallazgos: List<Pair<String, String>>, val consejos: List<String>
)

data class Resumen(val nota: Int, val calidad: String, val formato: String, val corteHz: Int, val kbps: Int)

data class Opciones(
    val normalizar: Boolean = true,
    val subsonicos: Boolean = true,
    val recortar: Boolean = false,
    val calidez: Float = 0f,
    val claridad: Float = 0f,
    val wav: Boolean = false
)

class Resultado(val cancion: Cancion?, val error: String?)

private class Cancelado : Exception()

/** Lee un audio y lo entrega como muestras decimales entrelazadas (-1..1). */
class Decodificador private constructor(context: Context, uri: String) {
    private val extractor = MediaExtractor()
    private lateinit var codec: MediaCodec
    lateinit var formato: MediaFormat
        private set
    lateinit var mime: String
        private set
    var hz = 0
        private set
    var canales = 0
        private set
    var duracionUs = 0L
        private set
    private val info = MediaCodec.BufferInfo()
    private var entradaTerminada = false
    private var salidaTerminada = false
    private var decimales = false

    init {
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            val pista = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            formato = extractor.getTrackFormat(pista)
            extractor.selectTrack(pista)
            mime = formato.getString(MediaFormat.KEY_MIME)!!
            hz = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            canales = formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            duracionUs = if (formato.containsKey(MediaFormat.KEY_DURATION)) formato.getLong(MediaFormat.KEY_DURATION) else 0L
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(formato, null, null, 0)
            codec.start()
        } catch (e: Exception) {
            runCatching { extractor.release() }
            throw e
        }
    }

    fun buscar(us: Long) {
        extractor.seekTo(us, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        codec.flush()
        entradaTerminada = false
        salidaTerminada = false
    }

    /** Siguiente bloque de muestras, o null al terminar. */
    fun leer(): FloatArray? {
        var vueltas = 0
        while (!salidaTerminada && vueltas++ < 5000) {
            if (!entradaTerminada) {
                val i = codec.dequeueInputBuffer(2000)
                if (i >= 0) {
                    val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        entradaTerminada = true
                    } else {
                        codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 2000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val f = codec.outputFormat
                decimales = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) hz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else if (o >= 0) {
                val buf = codec.getOutputBuffer(o)!!
                buf.position(info.offset)
                buf.limit(info.offset + info.size)
                val datos = buf.slice().order(ByteOrder.nativeOrder())
                val total = datos.remaining() / if (decimales) 4 else 2
                val salida = FloatArray(total) { if (decimales) datos.getFloat(it * 4) else datos.getShort(it * 2) / 32768f }
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) salidaTerminada = true
                codec.releaseOutputBuffer(o, false)
                if (total > 0) return salida
            }
        }
        return null
    }

    fun cerrar() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }

    companion object {
        fun abrir(context: Context, uri: String): Decodificador? = runCatching { Decodificador(context, uri) }.getOrNull()
    }
}

private object Fft {
    /** Transformada rápida de Fourier en el mismo lugar (el largo debe ser potencia de 2). */
    fun transformar(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var largo = 2
        while (largo <= n) {
            val ang = -2 * PI / largo
            val wr = cos(ang)
            val wi = sin(ang)
            var i = 0
            while (i < n) {
                var cr = 1.0
                var ci = 0.0
                val mitad = largo / 2
                for (k in 0 until mitad) {
                    val ur = re[i + k]
                    val ui = im[i + k]
                    val vr = re[i + k + mitad] * cr - im[i + k + mitad] * ci
                    val vi = re[i + k + mitad] * ci + im[i + k + mitad] * cr
                    re[i + k] = ur + vr; im[i + k] = ui + vi
                    re[i + k + mitad] = ur - vr; im[i + k + mitad] = ui - vi
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                i += largo
            }
            largo = largo shl 1
        }
    }
}

// ---------------- Filtros y salida ----------------

private class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
    private var z1 = 0.0
    private var z2 = 0.0
    fun p(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    companion object {
        fun pasaAltos(hz: Int, fc: Double): Biquad {
            val w = 2 * PI * fc / hz
            val c = cos(w)
            val a = sin(w) / (2 * 0.7071)
            val a0 = 1 + a
            return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - a) / a0)
        }

        fun estanteGraves(hz: Int, fc: Double, db: Double): Biquad {
            val A = 10.0.pow(db / 40)
            val w = 2 * PI * fc / hz
            val c = cos(w)
            val a = sin(w) / 2 * sqrt(2.0)
            val r = 2 * sqrt(A) * a
            val a0 = (A + 1) + (A - 1) * c + r
            return Biquad(
                A * ((A + 1) - (A - 1) * c + r) / a0, 2 * A * ((A - 1) - (A + 1) * c) / a0,
                A * ((A + 1) - (A - 1) * c - r) / a0, -2 * ((A - 1) + (A + 1) * c) / a0,
                ((A + 1) + (A - 1) * c - r) / a0
            )
        }

        fun estanteAgudos(hz: Int, fc: Double, db: Double): Biquad {
            val A = 10.0.pow(db / 40)
            val w = 2 * PI * fc / hz
            val c = cos(w)
            val a = sin(w) / 2 * sqrt(2.0)
            val r = 2 * sqrt(A) * a
            val a0 = (A + 1) - (A - 1) * c + r
            return Biquad(
                A * ((A + 1) + (A - 1) * c + r) / a0, -2 * A * ((A - 1) + (A + 1) * c) / a0,
                A * ((A + 1) + (A - 1) * c - r) / a0, 2 * ((A - 1) - (A + 1) * c) / a0,
                ((A + 1) - (A - 1) * c - r) / a0
            )
        }
    }
}

/** Filtros, ganancia y limitador suave que se aplican a cada bloque. */
private class Cadena(hz: Int, private val canales: Int, o: Opciones, gananciaDb: Float) {
    private val filtros: List<List<Biquad>> = List(canales) {
        buildList {
            if (o.subsonicos) add(Biquad.pasaAltos(hz, 20.0))
            if (o.calidez > 0f) add(Biquad.estanteGraves(hz, 200.0, o.calidez.toDouble()))
            if (o.claridad > 0f) add(Biquad.estanteAgudos(hz, 8000.0, o.claridad.toDouble()))
        }
    }
    private val ganancia = 10.0.pow(gananciaDb / 20.0)

    private fun suave(x: Double): Double {
        val a = abs(x)
        return if (a <= 0.8) x else sign(x) * (0.8 + 0.2 * tanh((a - 0.8) / 0.2))
    }

    fun procesar(b: FloatArray) {
        val frames = b.size / canales
        for (f in 0 until frames) for (c in 0 until canales) {
            var x = b[f * canales + c].toDouble()
            for (filtro in filtros[c]) x = filtro.p(x)
            b[f * canales + c] = suave(x * ganancia).toFloat()
        }
    }
}

private interface SalidaPcm {
    fun escribir(pcm: ShortArray)
    fun cerrar(ok: Boolean)
}

private class EscritorWav(fd: FileDescriptor, private val hz: Int, private val canales: Int) : SalidaPcm {
    private val salida = FileOutputStream(fd)
    private var bytes = 0L

    init { salida.write(cabecera(0)) }

    private fun cabecera(datos: Long): ByteArray {
        val b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()); b.putInt((36 + datos).toInt()); b.put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()); b.putInt(16); b.putShort(1); b.putShort(canales.toShort())
        b.putInt(hz); b.putInt(hz * canales * 2); b.putShort((canales * 2).toShort()); b.putShort(16)
        b.put("data".toByteArray()); b.putInt(datos.toInt())
        return b.array()
    }

    override fun escribir(pcm: ShortArray) {
        val b = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) b.putShort(s)
        salida.write(b.array())
        bytes += pcm.size * 2L
    }

    override fun cerrar(ok: Boolean) {
        runCatching {
            if (ok) {
                salida.channel.position(0)
                salida.write(cabecera(bytes))
            }
            salida.flush()
        }
    }
}

private class CodificadorAac(fd: FileDescriptor, private val hz: Int, private val canales: Int) : SalidaPcm {
    private lateinit var enc: MediaCodec
    private lateinit var muxer: MediaMuxer
    private var pista = -1
    private var iniciado = false
    private var muestras = 0L
    private val info = MediaCodec.BufferInfo()

    init {
        val formato = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, hz, canales).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000 * canales)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
        }
        enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            enc.configure(formato, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
            muxer = MediaMuxer(fd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (e: Exception) {
            runCatching { enc.release() }
            throw e
        }
    }

    /** Pasa al archivo lo que el codificador ya terminó. Devuelve true al llegar al final. */
    private fun drenar(espera: Long): Boolean {
        while (true) {
            val o = enc.dequeueOutputBuffer(info, espera)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                pista = muxer.addTrack(enc.outputFormat)
                muxer.start()
                iniciado = true
            } else if (o >= 0) {
                val buf = enc.getOutputBuffer(o)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && iniciado) {
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    muxer.writeSampleData(pista, buf, info)
                }
                enc.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
            } else return false
        }
    }

    override fun escribir(pcm: ShortArray) {
        val b = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in pcm) b.putShort(s)
        val datos = b.array()
        val marco = 2 * canales
        var pos = 0
        var intentos = 0
        while (pos < datos.size && intentos++ < 20000) {
            val i = enc.dequeueInputBuffer(5000)
            if (i < 0) { drenar(0); continue }
            val buf = enc.getInputBuffer(i)!!
            buf.clear()
            var n = min(buf.remaining(), datos.size - pos)
            n -= n % marco
            if (n <= 0) break
            buf.put(datos, pos, n)
            enc.queueInputBuffer(i, 0, n, muestras * 1_000_000L / hz, 0)
            pos += n
            muestras += n / marco
            drenar(0)
        }
    }

    override fun cerrar(ok: Boolean) {
        try {
            if (ok) {
                var enviado = false
                var vueltas = 0
                while (!enviado && vueltas++ < 2000) {
                    val i = enc.dequeueInputBuffer(5000)
                    if (i >= 0) {
                        enc.queueInputBuffer(i, 0, 0, muestras * 1_000_000L / hz, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        enviado = true
                    } else drenar(0)
                }
                var fin = false
                vueltas = 0
                while (!fin && vueltas++ < 5000) fin = drenar(10_000)
                if (iniciado) muxer.stop()
            }
        } finally {
            runCatching { enc.stop() }
            runCatching { enc.release() }
            runCatching { muxer.release() }
        }
    }
}

// ---------------- Motor principal ----------------

class Restaurar(private val context: Context) {
    private val prefs = context.getSharedPreferences("restaurar", Context.MODE_PRIVATE)

    fun resumen(uri: String): Resumen? {
        val p = prefs.getString(uri, null)?.split("|") ?: return null
        if (p.size != 5) return null
        return runCatching { Resumen(p[0].toInt(), p[1], p[2], p[3].toInt(), p[4].toInt()) }.getOrNull()
    }

    fun olvidar(uri: String) = prefs.edit().remove(uri).apply()

    /** Tarda unos segundos: llamar fuera del hilo principal. */
    fun analizar(uri: String): Analisis? {
        val a = runCatching { analizarInterno(uri) }.getOrNull()
        prefs.edit().putString(
            uri, if (a != null) "${a.nota}|${a.calidad}|${a.formato}|${a.corteHz}|${a.kbpsReal}" else "0|Sin datos|—|0|0"
        ).apply()
        return a
    }

    private fun analizarInterno(uri: String): Analisis? {
        var nombre = "—"
        var bytes = 0L
        runCatching {
            context.contentResolver.query(Uri.parse(uri), arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    nombre = it.getString(0) ?: "—"
                    if (!it.isNull(1)) bytes = it.getLong(1)
                }
            }
        }
        val dec = Decodificador.abrir(context, uri) ?: return null
        try {
            val mime = dec.mime
            val duracionUs = dec.duracionUs
            val kbpsDecl = if (dec.formato.containsKey(MediaFormat.KEY_BIT_RATE)) dec.formato.getInteger(MediaFormat.KEY_BIT_RATE) / 1000 else 0

            val n = 2048
            val ventana = DoubleArray(n) { 0.5 - 0.5 * cos(2 * PI * it / (n - 1)) }
            val potencia = DoubleArray(n / 2)
            val re = DoubleArray(n)
            val im = DoubleArray(n)
            val mono = DoubleArray(n)
            var llenas = 0
            var ventanas = 0
            var suma = 0.0
            var cuantas = 0L
            var pico = 0f
            var recortes = 0L
            var sumaDc = 0.0
            var sLR = 0.0
            var sLL = 0.0
            var sRR = 0.0
            var hz = 0
            var canales = 1
            val trozos = if (duracionUs > 0) 6 else 1

            for (p in 0 until trozos) {
                if (duracionUs > 0) dec.buscar((duracionUs * (0.08 + 0.84 * p / (trozos - 1))).toLong())
                var vistos = 0L
                var objetivo = Long.MAX_VALUE
                llenas = 0
                while (vistos < objetivo) {
                    val b = dec.leer() ?: break
                    hz = dec.hz
                    canales = dec.canales.coerceAtLeast(1)
                    if (objetivo == Long.MAX_VALUE) objetivo = hz.toLong() * 3
                    val frames = b.size / canales
                    for (f in 0 until frames) {
                        val l = b[f * canales]
                        val r = if (canales >= 2) b[f * canales + 1] else l
                        val m = (l + r) / 2.0
                        suma += m * m
                        cuantas++
                        pico = max(pico, max(abs(l), abs(r)))
                        if (abs(l) >= 0.999f || abs(r) >= 0.999f) recortes++
                        sumaDc += l
                        sLR += l * r; sLL += l * l; sRR += r * r
                        mono[llenas++] = m
                        if (llenas == n) {
                            for (k in 0 until n) { re[k] = mono[k] * ventana[k]; im[k] = 0.0 }
                            Fft.transformar(re, im)
                            for (k in 0 until n / 2) potencia[k] += re[k] * re[k] + im[k] * im[k]
                            ventanas++
                            llenas = 0
                        }
                    }
                    vistos += frames
                }
            }
            if (cuantas == 0L || ventanas == 0 || hz == 0) return null

            val rms = (20 * log10(sqrt(suma / cuantas).coerceAtLeast(1e-6))).toFloat()
            val picoDb = (20 * log10(pico.toDouble().coerceAtLeast(1e-6))).toFloat()
            val recortePct = recortes * 100f / cuantas
            val correlacion = if (canales >= 2 && sLL > 0 && sRR > 0) (sLR / sqrt(sLL * sRR)).toFloat() else 1f
            val dc = (sumaDc / cuantas).toFloat()

            // Espectro promedio y frecuencia de corte
            val hzPorBin = hz / n.toDouble()
            val db = DoubleArray(n / 2) { 10 * log10(potencia[it] / ventanas + 1e-12) }
            val suave = DoubleArray(n / 2) { k ->
                var s = 0.0
                var c = 0
                for (j in max(0, k - 4)..min(n / 2 - 1, k + 4)) { s += db[j]; c++ }
                s / c
            }
            val b500 = (500 / hzPorBin).toInt().coerceIn(1, n / 2 - 2)
            val b3000 = (3000 / hzPorBin).toInt().coerceIn(b500 + 1, n / 2 - 1)
            var referencia = 0.0
            for (k in b500..b3000) referencia += suave[k]
            referencia /= (b3000 - b500 + 1)

            val paso = max(4, (500 / hzPorBin).toInt())
            val inicio = (8000 / hzPorBin).toInt().coerceAtMost(n / 2 - paso - 2).coerceAtLeast(1)
            var mayorCaida = 0.0
            var posCaida = -1
            for (k in inicio until n / 2 - paso - 1) {
                val caida = suave[k] - suave[k + paso]
                if (caida > mayorCaida) { mayorCaida = caida; posCaida = k }
            }
            val corte: Double = if (posCaida >= 0 && mayorCaida >= 20 && suave[posCaida + paso] < referencia - 55) {
                (posCaida + paso / 2) * hzPorBin
            } else {
                var k = n / 2 - 1
                while (k > b3000 && suave[k] < referencia - 75) k--
                k * hzPorBin
            }
            val nyquist = hz / 2.0

            val bandas = 64
            val espectro = FloatArray(bandas) { i ->
                val f0 = 40.0 * (nyquist / 40.0).pow(i / bandas.toDouble())
                val f1 = 40.0 * (nyquist / 40.0).pow((i + 1) / bandas.toDouble())
                val a = (f0 / hzPorBin).toInt().coerceIn(1, n / 2 - 1)
                val c = (f1 / hzPorBin).toInt().coerceIn(a, n / 2 - 1)
                var m = -200.0
                for (k in a..c) m = max(m, suave[k])
                (m - referencia).coerceIn(-90.0, 15.0).toFloat()
            }

            // Formato y calidad estimada
            val sinPerdida = mime == "audio/flac" || mime == "audio/raw" || mime == "audio/alac"
            val duracionMs = if (duracionUs > 0) duracionUs / 1000 else 0L
            val kbpsReal = if (duracionMs > 0 && bytes > 0) (bytes * 8 / duracionMs).toInt() else 0
            val kbps = if (kbpsDecl > 0) kbpsDecl else kbpsReal
            var nota: Int
            if (sinPerdida) {
                nota = if (corte < 17000 && hz >= 40000) 55 else 92
            } else {
                nota = when {
                    kbps >= 256 -> 84
                    kbps >= 192 -> 74
                    kbps >= 160 -> 66
                    kbps >= 128 -> 58
                    kbps >= 96 -> 46
                    else -> 34
                }
                nota += when {
                    corte >= 19500 -> 8
                    corte >= 18000 -> 4
                    corte >= 16500 -> 0
                    corte >= 15000 -> -8
                    else -> -16
                }
            }
            if (recortePct > 0.5f) nota -= 10 else if (recortePct > 0.1f) nota -= 5
            nota = nota.coerceIn(0, 100)
            val calidad = when {
                nota >= 85 -> "Excelente"
                nota >= 70 -> "Buena"
                nota >= 50 -> "Media"
                else -> "Baja"
            }

            val formato = nombreFormato(mime)
            val hallazgos = mutableListOf<Pair<String, String>>()
            hallazgos += "ℹ" to "$formato, ${if (sinPerdida) "sin pérdida" else "con pérdida"}, %.1f kHz, ${if (canales == 1) "mono" else "estéreo"}.".format(hz / 1000f)
            if (kbpsReal > 0) hallazgos += "ℹ" to "Tasa real del archivo: unos $kbpsReal kbps" +
                (if (kbpsDecl > 0 && abs(kbpsDecl - kbpsReal) > 40) " (declara $kbpsDecl kbps)." else ".")
            val corteK = corte / 1000.0
            val tipico = when {
                corte <= 16500 -> "típico de un MP3 de unos 128 kbps"
                corte <= 17800 -> "típico de unos 160 kbps"
                corte <= 19200 -> "típico de unos 192 kbps"
                else -> "propio de alta calidad"
            }
            if (corte >= nyquist * 0.93) hallazgos += "✓" to "El sonido llega casi hasta el límite del formato (%.1f kHz): sin recorte de agudos.".format(corteK)
            else hallazgos += (if (corte < 17000) "⚠" else "ℹ") to "Los agudos terminan en unos %.1f kHz, %s.".format(corteK, tipico)
            if (sinPerdida && corte < 17000 && hz >= 40000) hallazgos += "⚠" to
                "Es un archivo sin pérdida, pero su contenido se corta como el de un MP3 o AAC: casi seguro se convirtió desde un formato comprimido. Ocupa más espacio sin sonar mejor."
            if (!sinPerdida && kbpsDecl >= 256 && corte < 17000) hallazgos += "⚠" to
                "Declara $kbpsDecl kbps, pero su contenido termina en %.1f kHz: parece reconvertido desde una calidad menor.".format(corteK)
            val cresta = picoDb - rms
            hallazgos += "ℹ" to "Volumen promedio %.1f dBFS, pico %.1f dBFS.".format(rms, picoDb)
            if (rms > -9f || cresta < 8f) hallazgos += "⚠" to "Muy comprimido: poca diferencia entre sonidos suaves y fuertes."
            else if (cresta > 18f) hallazgos += "ℹ" to "Mucha dinámica: suena suave comparado con otras canciones."
            if (recortePct > 0.1f) hallazgos += "⚠" to "Saturación (clipping) en el %.2f %% de las muestras.".format(recortePct)
            if (canales >= 2 && correlacion > 0.995f) hallazgos += "ℹ" to "Los dos canales son casi idénticos: es mono guardado como estéreo."
            if (abs(dc) > 0.005f) hallazgos += "ℹ" to "Tiene un pequeño desplazamiento de continua; se corrige al quitar subsonidos."

            val consejos = mutableListOf<String>()
            if (rms < -22f) consejos += "Volumen bajo: igualarlo a -16 dBFS evita subir y bajar el volumen."
            if (rms > -9f) consejos += "Ya viene muy fuerte: no conviene subirlo más; la copia mejorada evita saturar."
            if (recortePct > 0.1f) consejos += "Hay saturación: la copia con limitador suave la disimula, pero no la deshace."
            if (abs(dc) > 0.005f) consejos += "Activa \"Quitar subsonidos\"."
            consejos += if (nota < 70) "La compresión ya eliminó información que no se puede recuperar. Si puedes, consigue una versión de mayor calidad."
            else "El archivo está en buena forma; los cambios serán sutiles."

            return Analisis(nombre, bytes, mime, formato, sinPerdida, duracionMs, kbpsReal, kbpsDecl, hz, canales,
                corte.roundToInt(), rms, picoDb, recortePct, correlacion, dc, espectro, nota, calidad, hallazgos, consejos)
        } finally {
            dec.cerrar()
        }
    }

    // ---------------- Exportar una copia mejorada ----------------

    private fun crearSalida(nombre: String, mime: String, titulo: String, artista: String): Pair<Uri, ParcelFileDescriptor> {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val valores = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, nombre)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.TITLE, titulo)
                put(MediaStore.Audio.Media.ARTIST, artista)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Resonancia")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val u = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), valores)
                ?: error("No se pudo crear el archivo")
            return u to resolver.openFileDescriptor(u, "rw")!!
        }
        val carpeta = File(context.getExternalFilesDir(null), "Mejoradas").apply { mkdirs() }
        var f = File(carpeta, nombre)
        var n = 1
        while (f.exists()) f = File(carpeta, nombre.substringBeforeLast('.') + " (${n++})." + nombre.substringAfterLast('.'))
        f.createNewFile()
        return Uri.fromFile(f) to ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_WRITE)
    }

    private fun borrarSalida(destino: Uri) {
        runCatching {
            if (destino.scheme == "file") File(destino.path!!).delete()
            else context.contentResolver.delete(destino, null, null)
        }
    }

    /** Crea una copia procesada. El archivo original no se toca. Tarda: llamar fuera del hilo principal. */
    fun exportar(
        uri: String, titulo: String, artista: String, o: Opciones,
        progreso: (Float) -> Unit, cancelado: () -> Boolean
    ): Resultado {
        var destino: Uri? = null
        var descriptor: ParcelFileDescriptor? = null
        var dec: Decodificador? = null
        var salida: SalidaPcm? = null
        try {
            var gananciaDb = 0f
            if (o.normalizar) {
                val volumen = Volumen(context)
                val m = volumen.medida(uri) ?: volumen.medir(uri)
                if (m != null) gananciaDb = min(Dsp.OBJETIVO_DB - m.rms, -1f - m.pico + 4f).coerceIn(-12f, 12f)
            }
            val d = Decodificador.abrir(context, uri) ?: return Resultado(null, "No se pudo abrir el archivo.")
            dec = d
            val primero = d.leer() ?: return Resultado(null, "El archivo no tiene audio legible.")
            val hz = d.hz
            val canales = d.canales
            if (canales !in 1..2) return Resultado(null, "Solo se admiten archivos mono o estéreo.")

            val limpio = titulo.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().take(80).ifEmpty { "Cancion" }
            val nuevoTitulo = "$titulo (mejorada)"
            val extension = if (o.wav) "wav" else "m4a"
            val (nuevaUri, pfd) = crearSalida("$limpio (mejorada).$extension", if (o.wav) "audio/x-wav" else "audio/mp4", nuevoTitulo, artista)
            destino = nuevaUri
            descriptor = pfd
            val s: SalidaPcm = if (o.wav) EscritorWav(pfd.fileDescriptor, hz, canales) else CodificadorAac(pfd.fileDescriptor, hz, canales)
            salida = s

            val cadena = Cadena(hz, canales, o, gananciaDb)
            val azar = kotlin.random.Random(7)
            val totalFrames = if (d.duracionUs > 0) d.duracionUs * hz / 1_000_000L else 0L
            var leidos = 0L
            var escritos = 0L
            var empezo = !o.recortar
            val pendiente = ArrayList<ShortArray>()
            var pendienteMuestras = 0
            var ultimoAviso = 0L

            fun emitir(pcm: ShortArray) {
                s.escribir(pcm)
                escritos += pcm.size / canales
            }

            fun aShort(b: FloatArray): ShortArray = ShortArray(b.size) {
                val x = (b[it] + (azar.nextFloat() - azar.nextFloat()) / 32768f).coerceIn(-1f, 1f)
                (x * 32767f).roundToInt().toShort()
            }

            fun vaciar() {
                pendiente.forEach { emitir(it) }
                pendiente.clear()
                pendienteMuestras = 0
            }

            var bloque: FloatArray? = primero
            while (bloque != null) {
                if (cancelado()) throw Cancelado()
                var silencio = false
                if (o.recortar) {
                    var e = 0.0
                    for (x in bloque) e += x * x
                    silencio = 20 * log10(sqrt(e / bloque.size).coerceAtLeast(1e-9)) < -55
                }
                leidos += bloque.size / canales
                if (!empezo && silencio) {
                    bloque = d.leer()
                    continue
                }
                empezo = true
                cadena.procesar(bloque)
                val pcm = aShort(bloque)
                if (o.recortar && silencio) {
                    pendiente.add(pcm)
                    pendienteMuestras += pcm.size
                    if (pendienteMuestras > hz * canales * 20) vaciar()
                } else {
                    vaciar()
                    emitir(pcm)
                }
                val ahora = System.nanoTime() / 1_000_000L
                if (totalFrames > 0 && ahora - ultimoAviso > 200) {
                    progreso((leidos.toFloat() / totalFrames).coerceIn(0f, 0.99f))
                    ultimoAviso = ahora
                }
                bloque = d.leer()
            }
            // El silencio que quede pendiente al final se descarta.
            s.cerrar(true)
            salida = null
            runCatching { pfd.close() }
            descriptor = null
            if (Build.VERSION.SDK_INT >= 29 && nuevaUri.scheme != "file") {
                context.contentResolver.update(nuevaUri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            }
            progreso(1f)
            val nueva = Cancion(nuevaUri.toString(), nuevoTitulo, artista, escritos * 1000L / hz)
            return Resultado(nueva, null)
        } catch (e: Cancelado) {
            salida?.let { runCatching { it.cerrar(false) } }
            runCatching { descriptor?.close() }
            destino?.let { borrarSalida(it) }
            return Resultado(null, "Cancelado.")
        } catch (e: Exception) {
            salida?.let { runCatching { it.cerrar(false) } }
            runCatching { descriptor?.close() }
            destino?.let { borrarSalida(it) }
            val aviso = if (!o.wav) " Prueba con WAV." else ""
            return Resultado(null, "No se pudo exportar: ${e.message ?: "error desconocido"}.$aviso")
        } finally {
            dec?.cerrar()
        }
    }
}
