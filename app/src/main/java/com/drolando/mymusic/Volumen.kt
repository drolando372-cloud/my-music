package com.drolando.mymusic

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

data class Medida(val rms: Float, val pico: Float)

/** Mide el volumen de un archivo escuchando varios fragmentos, y recuerda el resultado. */
class Volumen(private val context: Context) {
    private val prefs = context.getSharedPreferences("volumen", Context.MODE_PRIVATE)
    private val ajustes = context.getSharedPreferences("ajustes_audio", Context.MODE_PRIVATE)

    var normalizar: Boolean
        get() = ajustes.getBoolean("normalizar", false)
        set(valor) = ajustes.edit().putBoolean("normalizar", valor).apply()

    fun medida(uri: String): Medida? {
        val partes = prefs.getString(uri, null)?.split(";") ?: return null
        return Medida(partes[0].toFloat(), partes[1].toFloat())
    }

    /** Tarda unos segundos: llamar fuera del hilo principal. */
    fun medir(uri: String): Medida? = runCatching {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, Uri.parse(uri), null)
            val pista = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            }
            val formato = extractor.getTrackFormat(pista)
            extractor.selectTrack(pista)
            val deco = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME)!!)
            codec = deco
            deco.configure(formato, null, null, 0)
            deco.start()

            val duracion = if (formato.containsKey(MediaFormat.KEY_DURATION)) formato.getLong(MediaFormat.KEY_DURATION) else 0L
            val porFragmento = formato.getInteger(MediaFormat.KEY_SAMPLE_RATE) *
                formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT) * 2
            val info = MediaCodec.BufferInfo()
            var decimales = false
            var suma = 0.0
            var cuantas = 0L
            var pico = 0f

            for (parte in listOf(0.1, 0.3, 0.5, 0.7, 0.9)) {
                extractor.seekTo((duracion * parte).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                deco.flush()
                var leidas = 0
                var fin = false
                var vueltas = 0
                while (leidas < porFragmento && vueltas++ < 1500) {
                    if (!fin) {
                        val i = deco.dequeueInputBuffer(5000)
                        if (i >= 0) {
                            val n = extractor.readSampleData(deco.getInputBuffer(i)!!, 0)
                            if (n < 0) {
                                deco.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                fin = true
                            } else {
                                deco.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val o = deco.dequeueOutputBuffer(info, 5000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val nuevo = deco.outputFormat
                        decimales = nuevo.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            nuevo.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    } else if (o >= 0) {
                        val salida = deco.getOutputBuffer(o)!!
                        salida.position(info.offset)
                        salida.limit(info.offset + info.size)
                        val datos = salida.slice().order(ByteOrder.nativeOrder())
                        val total = datos.remaining() / if (decimales) 4 else 2
                        for (n in 0 until total) {
                            val x = if (decimales) datos.getFloat(n * 4) else datos.getShort(n * 2) / 32768f
                            suma += (x * x).toDouble()
                            pico = maxOf(pico, abs(x))
                        }
                        cuantas += total
                        leidas += total
                        val ultimo = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        deco.releaseOutputBuffer(o, false)
                        if (ultimo) break
                    }
                }
            }
            if (cuantas == 0L || suma == 0.0) return@runCatching null
            val medida = Medida(
                (20 * log10(sqrt(suma / cuantas))).toFloat(),
                (20 * log10(pico.toDouble().coerceAtLeast(0.001))).toFloat()
            )
            prefs.edit().putString(uri, "${medida.rms};${medida.pico}").apply()
            medida
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }.getOrNull()
}
