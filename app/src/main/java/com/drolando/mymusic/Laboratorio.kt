package com.drolando.mymusic

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val BARRAS_ESPECTRO = 40

@Composable
fun Laboratorio(cancion: Cancion, sonando: Boolean) {
    var pestana by remember { mutableStateOf("Analizador") }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf("Analizador", "Ecualizador", "Volumen", "Info", "Restore").forEach {
                BotonTexto(if (pestana == it) "[$it]" else it, pestana == it) { pestana = it }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            when (pestana) {
                "Analizador" -> Analizador(sonando)
                "Ecualizador" -> PanelEcualizador()
                "Volumen" -> PanelVolumen(cancion)
                "Restore" -> PanelRestore(cancion, remember { Biblioteca(context.applicationContext) })
                else -> PanelInfo(cancion)
            }
        }
    }
}

@Composable
fun Marco(titulo: String, contenido: @Composable ColumnScope.() -> Unit) {
    Tarjeta(Modifier.padding(vertical = 5.dp)) {
        Text(titulo.uppercase(), color = Principal, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        contenido()
    }
}

// ---------------- Analizador ----------------

@Composable
private fun Analizador(sonando: Boolean) {
    val senal = capturarAudio(sonando, nivelReal = true)
    if (senal == null) {
        Text(
            if (sonando) "No hay señal. Revisa que la app tenga permiso de micrófono (Ajustes del celular > Apps > Resonancia > Permisos)."
            else "Dale play para analizar la canción.",
            color = Gris, modifier = Modifier.padding(8.dp)
        )
    }
    // Las barras bajan poco a poco para que se puedan leer.
    var suaves by remember { mutableStateOf(FloatArray(BARRAS_ESPECTRO) { -60f }) }
    LaunchedEffect(senal) {
        val nuevas = if (senal == null) FloatArray(BARRAS_ESPECTRO) { -60f }
        else Dsp.bandas(senal.magnitudes, senal.hzPorPunto, BARRAS_ESPECTRO)
        suaves = FloatArray(BARRAS_ESPECTRO) { max(nuevas[it], suaves[it] - 4f) }
    }

    Marco("Espectro en tiempo real") {
        Canvas(Modifier.fillMaxWidth().height(190.dp)) {
            val izquierda = 30.dp.toPx()
            val alto = size.height - 16.dp.toPx()
            val ancho = size.width - izquierda
            val pincel = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = Gris.toArgb()
                textSize = 9.sp.toPx()
                typeface = android.graphics.Typeface.MONOSPACE
            }
            for (db in 0 downTo -60 step 15) {
                val y = alto * (-db / 60f)
                drawLine(Principal.copy(alpha = 0.15f), Offset(izquierda, y), Offset(size.width, y), 1f)
                drawIntoCanvas { it.nativeCanvas.drawText("$db", 0f, y + 9.sp.toPx() * 0.8f, pincel) }
            }
            val paso = ancho / BARRAS_ESPECTRO
            suaves.forEachIndexed { i, db ->
                val h = alto * ((db + 60f) / 60f)
                drawRect(Principal, Offset(izquierda + i * paso, alto - h), Size(paso * 0.7f, h))
                if (h > 3f) drawRect(Acento, Offset(izquierda + i * paso, alto - h), Size(paso * 0.7f, 3f))
            }
            listOf(100 to "100", 300 to "300", 1000 to "1k", 3000 to "3k", 10000 to "10k").forEach { (hz, texto) ->
                val x = izquierda + ancho * (ln(hz / 40f) / ln(400f))
                drawIntoCanvas { it.nativeCanvas.drawText(texto, x - 8.dp.toPx(), size.height - 2f, pincel) }
            }
        }
    }

    Marco("Osciloscopio") {
        Canvas(Modifier.fillMaxWidth().height(80.dp)) {
            drawLine(Principal.copy(alpha = 0.2f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1f)
            val onda = senal?.onda
            if (onda != null && onda.size > 1) {
                val camino = Path()
                for (i in onda.indices) {
                    val x = size.width * i / (onda.size - 1)
                    val y = size.height * (1f - (onda[i].toInt() and 0xFF) / 255f)
                    if (i == 0) camino.moveTo(x, y) else camino.lineTo(x, y)
                }
                drawPath(camino, Acento, style = Stroke(1.5.dp.toPx()))
            }
        }
    }

    Marco("Analizador de frecuencias") {
        val pico = senal?.let { Dsp.pico(it.magnitudes, it.hzPorPunto) } ?: 0f
        val nivel = senal?.let { Dsp.rms(it.onda) } ?: -60f
        val (graves, medios, agudos) = senal?.let { Dsp.reparto(it.magnitudes, it.hzPorPunto) } ?: Triple(0, 0, 0)
        Dato("Frecuencia dominante", if (pico > 0f) "${pico.roundToInt()} Hz" else "—")
        Dato("Nivel (RMS)", if (nivel > -60f) "%.1f dB".format(nivel) else "—")
        Medidor("Graves  < 250 Hz", graves)
        Medidor("Medios  250 Hz – 4 kHz", medios)
        Medidor("Agudos  > 4 kHz", agudos)
        Text("Los valores son aproximados y relativos: sirven para comparar, no son un instrumento calibrado.",
            color = Gris, fontSize = 11.sp)
    }
}

@Composable
fun Dato(nombre: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(nombre, color = Gris, fontSize = 13.sp)
        Text(valor, color = Texto, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
fun Medidor(nombre: String, porciento: Int) {
    Dato(nombre, "$porciento %")
    Box(Modifier.fillMaxWidth().height(6.dp).background(Negro)) {
        Box(Modifier.fillMaxWidth(porciento.coerceIn(0, 100) / 100f).fillMaxHeight().background(Principal))
    }
}

// ---------------- Ecualizador ----------------

@Composable
private fun PanelEcualizador() {
    // Al leer la versión, la pantalla se actualiza con cada cambio.
    val version = Efectos.version
    var guardando by remember { mutableStateOf(false) }
    var nombre by remember { mutableStateOf("") }

    if (!Efectos.disponible) {
        Text("Este celular no permite usar el ecualizador, o la música aún no ha empezado.", color = Gris, modifier = Modifier.padding(8.dp))
        return
    }

    key(version) {
        Marco("Ajuste") {
            Interruptor("Ecualizador encendido", Efectos.activo) { Efectos.activar(it) }
            Interruptor("Solo para esta canción", Efectos.propia) { Efectos.soloParaEstaCancion(it) }
            Text(
                if (Efectos.propia) "Los cambios se guardan solo en esta canción."
                else "Los cambios valen para todas las canciones sin ajuste propio.",
                color = Gris, fontSize = 11.sp
            )
        }

        Marco("Presets") {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                Efectos.ajustes.keys.forEach { BotonTexto(it) { Efectos.aplicar(it) } }
            }
        }
    }

    Marco("Bandas") {
        for (i in 0 until Efectos.bandas()) {
            var valor by remember(version) { mutableStateOf(Efectos.nivel(i).toFloat()) }
            val hz = Efectos.frecuencia(i)
            Dato(if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz", "%+.1f dB".format(valor / 100f))
            Slider(
                value = valor,
                onValueChange = { valor = it; Efectos.ponerNivel(i, it.toInt()) },
                valueRange = Efectos.minimo().toFloat()..Efectos.maximo().toFloat(),
                enabled = Efectos.activo
            )
        }
        if (Efectos.hayBajos) {
            var fuerza by remember(version) { mutableStateOf(Efectos.fuerzaBajos.toFloat()) }
            Dato("Refuerzo de bajos", "${(fuerza / 10).toInt()} %")
            Slider(
                value = fuerza,
                onValueChange = { fuerza = it; Efectos.ponerBajos(it.toInt()) },
                valueRange = 0f..1000f,
                enabled = Efectos.activo
            )
        }
    }

    Marco("Mis perfiles") {
        key(version) {
            val mios = Efectos.misPerfiles()
            if (mios.isEmpty()) Text("Mueve las bandas a tu gusto y guárdalas con un nombre.", color = Gris, fontSize = 12.sp)
            mios.forEach {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BotonTexto(it) { Efectos.usarPerfil(it) }
                    BotonTexto("Borrar") { Efectos.borrarPerfil(it) }
                }
            }
        }
        BotonTexto("+ Guardar ajuste actual") { nombre = ""; guardando = true }
    }

    if (guardando) {
        AlertDialog(
            onDismissRequest = { guardando = false },
            title = { Text("Guardar perfil") },
            text = { OutlinedTextField(nombre, { nombre = it.take(24) }, label = { Text("Nombre") }, singleLine = true) },
            confirmButton = {
                BotonTexto("Guardar") {
                    if (nombre.isNotBlank()) {
                        Efectos.guardarPerfil(nombre.trim())
                        guardando = false
                    }
                }
            },
            dismissButton = { BotonTexto("Cancelar") { guardando = false } }
        )
    }
}

@Composable
fun Interruptor(texto: String, marcado: Boolean, alCambiar: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(texto, color = Texto)
        Switch(checked = marcado, onCheckedChange = alCambiar)
    }
}

// ---------------- Volumen ----------------

@Composable
private fun PanelVolumen(cancion: Cancion) {
    val context = LocalContext.current
    val volumen = remember { Volumen(context.applicationContext) }
    var normalizar by remember { mutableStateOf(volumen.normalizar) }
    var midiendo by remember(cancion.uri) { mutableStateOf(true) }
    val medida by produceState<Medida?>(null, cancion.uri) {
        value = null
        delay(100)
        value = volumen.medida(cancion.uri) ?: withContext(Dispatchers.IO) { volumen.medir(cancion.uri) }
        midiendo = false
    }

    Marco("Normalización de volumen") {
        Interruptor("Igualar el volumen", normalizar) {
            normalizar = it
            volumen.normalizar = it
        }
        Text("Baja las canciones muy fuertes y sube las suaves, para no estar ajustando el volumen. El cambio se aplica en un par de segundos.",
            color = Gris, fontSize = 12.sp)
    }

    Marco("Esta canción") {
        val m = medida?.takeIf { !midiendo }
        if (midiendo) Text("Midiendo…", color = Texto)
        else if (m == null) Text("No se pudo medir este archivo.", color = Texto)
        else {
            val ajuste = Dsp.ganancia(m.rms, m.pico)
            Dato("Volumen promedio", "%.1f dBFS".format(m.rms))
            Dato("Pico", "%.1f dBFS".format(m.pico))
            Dato("Objetivo", "%.0f dBFS".format(Dsp.OBJETIVO_DB))
            Dato(if (normalizar) "Ajuste aplicado" else "Ajuste que se aplicaría", "%+.1f dB".format(ajuste))
        }
        Text("Se calcula con cinco fragmentos de la canción.", color = Gris, fontSize = 11.sp)
    }
}

// ---------------- Información del archivo ----------------

@Composable
private fun PanelInfo(cancion: Cancion) {
    val context = LocalContext.current
    val datos by produceState<List<Pair<String, String>>?>(null, cancion.uri) {
        value = withContext(Dispatchers.IO) { leerInfo(context, cancion) }
    }
    Marco("Información técnica") {
        val lista = datos
        if (lista == null) Text("Leyendo…", color = Gris)
        else lista.forEach { (nombre, valor) -> Dato(nombre, valor) }
    }
}

private fun leerInfo(context: Context, cancion: Cancion): List<Pair<String, String>> {
    val uri = Uri.parse(cancion.uri)
    val lista = mutableListOf<Pair<String, String>>()

    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                lista.add("Archivo" to (it.getString(0) ?: "—"))
                if (!it.isNull(1)) lista.add("Tamaño" to "%.2f MB".format(it.getLong(1) / 1048576.0))
            }
        }
    }
    runCatching {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val tipo = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (!tipo.startsWith("audio/")) continue
                lista.add("Formato" to nombreFormato(tipo))
                if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                    lista.add("Frecuencia de muestreo" to "%.1f kHz".format(f.getInteger(MediaFormat.KEY_SAMPLE_RATE) / 1000f))
                if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                    val canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    lista.add("Canales" to when (canales) { 1 -> "Mono"; 2 -> "Estéreo"; else -> "$canales" })
                }
                break
            }
        } finally {
            extractor.release()
        }
    }
    runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(context, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
                ?.let { lista.add("Bitrate" to "${it / 1000} kbps") }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.let { lista.add("Duración" to tiempo(it)) }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { lista.add("Álbum" to it) }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let { lista.add("Género" to it) }
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let { lista.add("Año" to it) }
        } finally {
            r.release()
        }
    }
    if (lista.isEmpty()) lista.add("Aviso" to "No se pudo leer el archivo")
    return lista
}

fun nombreFormato(tipo: String): String = when (tipo) {
    "audio/mpeg" -> "MP3"
    "audio/mp4a-latm" -> "AAC"
    "audio/flac" -> "FLAC"
    "audio/raw" -> "WAV / PCM"
    "audio/vorbis" -> "OGG Vorbis"
    "audio/opus" -> "Opus"
    "audio/alac" -> "ALAC"
    else -> tipo.removePrefix("audio/")
}
