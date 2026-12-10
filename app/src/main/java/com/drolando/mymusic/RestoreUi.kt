package com.drolando.mymusic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ln

fun colorNota(n: Int): Color = when {
    n >= 85 -> Color(0xFF3DDC84)
    n >= 70 -> Color(0xFF9BE15D)
    n >= 50 -> Color(0xFFFFC247)
    else -> Color(0xFFFF5A5A)
}

private fun colorCalidad(c: String): Color = when (c) {
    "Excelente" -> colorNota(90)
    "Buena" -> colorNota(75)
    "Media" -> colorNota(60)
    "Baja" -> colorNota(20)
    else -> Gris
}

private fun khz(hz: Int) = if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz"

@Composable
private fun Anillo(nota: Int, color: Color) {
    val avance by animateFloatAsState(nota / 100f * 270f, tween(900), label = "nota")
    Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val trazo = 9.dp.toPx()
            val tope = Offset(trazo / 2, trazo / 2)
            val lado = Size(size.width - trazo, size.height - trazo)
            drawArc(Gris.copy(alpha = 0.2f), 135f, 270f, false, topLeft = tope, size = lado, style = Stroke(trazo, cap = StrokeCap.Round))
            drawArc(color, 135f, avance, false, topLeft = tope, size = lado, style = Stroke(trazo, cap = StrokeCap.Round))
        }
        Text("$nota", color = color, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GraficoEspectro(a: Analisis) {
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        val alto = size.height - 16.dp.toPx()
        val ancho = size.width
        val n = a.espectro.size
        val pincel = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Gris.toArgb()
            textSize = 9.sp.toPx()
            typeface = android.graphics.Typeface.MONOSPACE
        }
        for (db in listOf(0, -30, -60)) {
            val y = alto * (15 - db) / 105f
            drawLine(Principal.copy(alpha = 0.15f), Offset(0f, y), Offset(ancho, y), 1f)
        }
        val camino = Path()
        a.espectro.forEachIndexed { i, v ->
            val x = ancho * i / (n - 1)
            val y = alto * (15f - v) / 105f
            if (i == 0) camino.moveTo(x, y) else camino.lineTo(x, y)
        }
        val relleno = Path().apply { addPath(camino); lineTo(ancho, alto); lineTo(0f, alto); close() }
        drawPath(relleno, Brush.verticalGradient(listOf(Principal.copy(alpha = 0.45f), Color.Transparent), 0f, alto))
        drawPath(camino, Acento, style = Stroke(2.dp.toPx()))
        val nyquist = a.hz / 2f
        val rango = ln(nyquist / 40f)
        val xc = ancho * (ln(a.corteHz.coerceAtLeast(40) / 40f) / rango).coerceIn(0f, 1f)
        drawLine(Color(0xFFFF5A5A), Offset(xc, 0f), Offset(xc, alto), 1.5.dp.toPx())
        listOf(100 to "100", 1000 to "1k", 10000 to "10k").forEach { (hz, texto) ->
            if (hz < nyquist) {
                val x = ancho * (ln(hz / 40f) / rango)
                drawIntoCanvas { it.nativeCanvas.drawText(texto, x - 8.dp.toPx(), size.height - 2f, pincel) }
            }
        }
    }
}

/** Diagnóstico de calidad y exportación de una copia mejorada para una canción. */
@Composable
fun PanelRestore(cancion: Cancion, biblioteca: Biblioteca) {
    val context = LocalContext.current
    val motor = remember { Restaurar(context.applicationContext) }
    val resultado by produceState(Pair<Boolean, Analisis?>(true, null), cancion.uri) {
        value = Pair(true, null)
        value = Pair(false, withContext(Dispatchers.IO) { motor.analizar(cancion.uri) })
    }
    val cargando = resultado.first
    val a = resultado.second

    var normalizar by remember { mutableStateOf(true) }
    var subsonicos by remember { mutableStateOf(true) }
    var recortar by remember { mutableStateOf(false) }
    var calidez by remember { mutableStateOf(0f) }
    var claridad by remember { mutableStateOf(0f) }
    var wav by remember { mutableStateOf(false) }
    var exportando by remember { mutableStateOf(false) }
    var avance by remember { mutableStateOf(0f) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val bandera = remember { AtomicBoolean(false) }
    val alcance = rememberCoroutineScope()

    Marco("Diagnóstico de calidad") {
        if (cargando) {
            Text("Analizando el archivo… puede tardar unos segundos.", color = Gris, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Principal, trackColor = Gris.copy(alpha = 0.2f))
        } else if (a == null) {
            Text("No se pudo analizar este archivo.", color = Gris)
        } else {
            val color = colorNota(a.nota)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Anillo(a.nota, color)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.calidad.uppercase(), color = color, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("${a.formato} · ${if (a.sinPerdida) "sin pérdida" else "con pérdida"}", color = Texto, fontSize = 13.sp)
                    Text("${khz(a.hz)} · ${if (a.canales == 1) "mono" else "estéreo"}" +
                        (if (a.kbpsReal > 0) " · ~${a.kbpsReal} kbps" else ""), color = Gris, fontSize = 12.sp)
                    Text("%.2f MB · ${tiempo(a.duracionMs)}".format(a.bytes / 1048576.0), color = Gris, fontSize = 12.sp)
                }
            }
        }
    }

    if (a != null) {
        Marco("Espectro de frecuencias") {
            GraficoEspectro(a)
            Text("La línea roja marca donde terminan los agudos del archivo (≈ ${khz(a.corteHz)}).", color = Gris, fontSize = 11.sp)
        }
        Marco("Hallazgos") {
            a.hallazgos.forEach { (icono, texto) ->
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(icono, color = if (icono == "⚠") Color(0xFFFFC247) else if (icono == "✓") colorNota(90) else Gris,
                        modifier = Modifier.width(22.dp))
                    Text(texto, color = Texto, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            a.consejos.forEach { Text("→ $it", color = Gris, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp)) }
            Text("Los resultados son estimaciones a partir de fragmentos del archivo.", color = Gris, fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp))
        }
    }

    Marco("Optimizar y exportar") {
        Interruptor("Igualar volumen (−16 dBFS)", normalizar) { normalizar = it }
        Interruptor("Quitar subsonidos (< 20 Hz)", subsonicos) { subsonicos = it }
        Interruptor("Recortar silencio al inicio y al final", recortar) { recortar = it }
        Dato("Calidez (graves)", "+%.1f dB".format(calidez))
        Slider(calidez, { calidez = it }, valueRange = 0f..4f, steps = 7)
        Dato("Claridad (agudos)", "+%.1f dB".format(claridad))
        Slider(claridad, { claridad = it }, valueRange = 0f..4f, steps = 7)
        Text("Formato de la copia", color = Gris, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
            Chip("M4A · AAC 256 kbps", !wav) { wav = false }
            Spacer(Modifier.width(6.dp))
            Chip("WAV · sin comprimir", wav) { wav = true }
        }
        Text(
            if (wav) "WAV no vuelve a comprimir el sonido, pero ocupa mucho espacio."
            else "M4A ocupa poco; al ser con pérdida, usa WAV si quieres evitar otra compresión.",
            color = Gris, fontSize = 11.sp
        )
        Text("La copia se guarda en Música/Resonancia y se añade a tu biblioteca. El archivo original no se modifica.",
            color = Gris, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        if (exportando) {
            LinearProgressIndicator(progress = { avance }, modifier = Modifier.fillMaxWidth(), color = Acento, trackColor = Gris.copy(alpha = 0.2f))
            Text("Procesando… ${(avance * 100).toInt()} %", color = Texto, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Chip("Cancelar", true) { bandera.set(true) }
        } else {
            BotonAccion("Exportar copia mejorada", Modifier.fillMaxWidth()) {
                exportando = true
                avance = 0f
                mensaje = null
                bandera.set(false)
                val opciones = Opciones(normalizar, subsonicos, recortar, calidez, claridad, wav)
                alcance.launch {
                    val r = withContext(Dispatchers.IO) {
                        motor.exportar(cancion.uri, cancion.titulo, cancion.artista, opciones, { avance = it }, { bandera.get() })
                    }
                    val nueva = r.cancion
                    if (nueva != null) {
                        biblioteca.guardar((biblioteca.cargar() + nueva).distinctBy { it.uri })
                        biblioteca.copiarCaratula(cancion.uri, nueva.uri)
                        Cambios.version++
                        mensaje = "Listo: «${nueva.titulo}» ya está en tu biblioteca."
                    } else mensaje = r.error ?: "No se pudo exportar."
                    exportando = false
                }
            }
        }
        mensaje?.let { Text(it, color = Texto, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** Pantalla completa: revisa toda la biblioteca y abre el diagnóstico de cada canción. */
@Composable
fun PantallaRestore(canciones: List<Cancion>, biblioteca: Biblioteca, inicial: Cancion? = null, alCerrar: () -> Unit) {
    val context = LocalContext.current
    val motor = remember { Restaurar(context.applicationContext) }
    val visibles = canciones.filter { !it.titulo.startsWith(".trashed-") }
    var elegida by remember { mutableStateOf<Cancion?>(inicial) }
    var escaneando by remember { mutableStateOf(false) }
    var avance by remember { mutableStateOf(0f) }
    var resumenes by remember { mutableStateOf(visibles.associate { it.uri to motor.resumen(it.uri) }) }
    val bandera = remember { AtomicBoolean(false) }
    val alcance = rememberCoroutineScope()

    BackHandler { if (elegida != null) elegida = null else alCerrar() }

    Column(Modifier.fillMaxSize().fondoNeon().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("‹") { if (elegida != null) elegida = null else alCerrar() }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Audio Restore", color = Texto, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(elegida?.titulo ?: "Analiza, mejora y exporta copias", color = Gris, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val sel = elegida
        if (sel != null) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                PanelRestore(sel, biblioteca)
                Spacer(Modifier.height(16.dp))
            }
        } else {
            val hechos = resumenes.values.filterNotNull().filter { it.nota > 0 }
            Tarjeta(Modifier.padding(bottom = 8.dp)) {
                Text("${hechos.size} de ${visibles.size} canciones analizadas", color = Texto, fontWeight = FontWeight.Bold)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Excelente", "Buena", "Media", "Baja").forEach { c ->
                        Insignia("$c ${hechos.count { it.calidad == c }}", colorCalidad(c))
                    }
                }
                if (escaneando) {
                    LinearProgressIndicator(progress = { avance }, modifier = Modifier.fillMaxWidth(), color = Acento, trackColor = Gris.copy(alpha = 0.2f))
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Analizando… ${(avance * 100).toInt()} %", color = Gris, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Chip("Detener", true) { bandera.set(true) }
                    }
                } else {
                    BotonAccion(if (hechos.isEmpty()) "Analizar mi biblioteca" else "Analizar las que faltan", Modifier.fillMaxWidth()) {
                        val pendientes = visibles.filter { resumenes[it.uri] == null }
                        if (pendientes.isNotEmpty()) {
                            escaneando = true
                            avance = 0f
                            bandera.set(false)
                            alcance.launch {
                                withContext(Dispatchers.IO) {
                                    for ((i, c) in pendientes.withIndex()) {
                                        if (bandera.get()) break
                                        motor.analizar(c.uri)
                                        avance = (i + 1f) / pendientes.size
                                    }
                                }
                                resumenes = visibles.associate { it.uri to motor.resumen(it.uri) }
                                escaneando = false
                            }
                        }
                    }
                    Text("Toca una canción para ver su diagnóstico y exportar una copia mejorada.", color = Gris, fontSize = 11.sp,
                        modifier = Modifier.padding(top = 6.dp))
                }
            }
            val ordenadas = visibles.sortedWith(compareBy({ resumenes[it.uri]?.nota ?: 1000 }, { Nombres.plano(it.titulo) }))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                items(ordenadas, key = { it.uri }) { c ->
                    val r = resumenes[c.uri]
                    val forma = RoundedCornerShape(Tema.esquina)
                    Row(
                        Modifier.fillMaxWidth().clip(forma).background(Panel)
                            .border(1.dp, Principal.copy(alpha = 0.2f), forma)
                            .clickable { elegida = c }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(c.titulo, color = Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (r != null && r.nota > 0) "${r.formato} · ${r.kbps} kbps · agudos hasta ${khz(r.corteHz)}" else c.artista,
                                color = Gris, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (r != null && r.nota > 0) Insignia("${r.calidad} ${r.nota}", colorCalidad(r.calidad))
                        else if (r != null) Insignia("Sin datos", Gris)
                        else Text("›", color = Gris, fontSize = 20.sp)
                    }
                }
            }
        }
    }
}
