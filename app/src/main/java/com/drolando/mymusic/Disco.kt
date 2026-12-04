package com.drolando.mymusic

import android.Manifest
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.session.MediaController
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val BARRAS = 36

/** Niveles reales de la música; null si no hay permiso o el celular no lo permite. */
@Composable
private fun nivelesDeAudio(sonando: Boolean): FloatArray? {
    val context = LocalContext.current
    var permiso by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permiso = it }
    LaunchedEffect(Unit) { if (!permiso) pedir.launch(Manifest.permission.RECORD_AUDIO) }

    var niveles by remember { mutableStateOf<FloatArray?>(null) }
    DisposableEffect(permiso, sonando) {
        var visor: Visualizer? = null
        if (permiso && sonando) {
            runCatching {
                val nuevo = Visualizer(Efectos.sesion)
                visor = nuevo
                nuevo.setCaptureSize(Visualizer.getCaptureSizeRange()[1])
                nuevo.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, onda: ByteArray?, hz: Int) {}
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, hz: Int) {
                        if (fft == null) return
                        val tope = fft.size / 6
                        val antes = niveles
                        niveles = FloatArray(BARRAS) { i ->
                            // reparto logarítmico: más detalle en los graves
                            val k = tope.toDouble().pow(i.toDouble() / BARRAS).toInt().coerceIn(1, fft.size / 2 - 1)
                            val fuerza = hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
                            val nivel = (ln(1f + fuerza) / ln(128f)).coerceIn(0f, 1f)
                            maxOf(nivel, (antes?.get(i) ?: 0f) * 0.75f)
                        }
                    }
                }, Visualizer.getMaxCaptureRate(), false, true)
                nuevo.setEnabled(true)
            }
        }
        onDispose {
            runCatching { visor?.setEnabled(false); visor?.release() }
            niveles = null
        }
    }
    return niveles
}

@Composable
fun Disco(biblioteca: Biblioteca, control: MediaController?, cancion: Cancion, sonando: Boolean) {
    val caratula by produceState<Pair<String, android.graphics.Bitmap?>?>(null, cancion.uri, Caratulas.version) {
        value = withContext(Dispatchers.IO) { cancion.uri to biblioteca.caratula(cancion.uri) }
    }
    val imagen = caratula?.takeIf { it.first == cancion.uri }?.second
    val reales = nivelesDeAudio(sonando)

    val giro = remember { Animatable(0f) }
    LaunchedEffect(sonando) {
        while (sonando) giro.animateTo(giro.value + 360f, tween(6000, easing = LinearEasing))
    }
    val fase by rememberInfiniteTransition(label = "barras").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "fase"
    )
    // 0 = aguja sobre el disco; 28 = aguja apartada
    val brazo by animateFloatAsState(if (sonando) 0f else -28f, tween(700), label = "brazo")

    var recorrido by remember { mutableStateOf(0f) }
    Box(
        Modifier.fillMaxSize().pointerInput(control) {
            detectHorizontalDragGestures(
                onDragStart = { recorrido = 0f },
                onDragEnd = {
                    if (recorrido < -100f) control?.seekToNextMediaItem()
                    if (recorrido > 100f) control?.seekToPreviousMediaItem()
                },
                onHorizontalDrag = { _, cantidad -> recorrido += cantidad }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
            // Barras alrededor del disco
            Canvas(Modifier.fillMaxSize()) {
                val radio = size.minDimension / 2
                for (i in 0 until BARRAS * 2) {
                    val banda = if (i < BARRAS) i else BARRAS * 2 - 1 - i
                    val nivel = reales?.get(banda)
                        ?: if (sonando) 0.25f + 0.35f * abs(sin(fase * 2 + banda * 0.55f)) else 0.08f
                    val angulo = (i + 0.5f) / (BARRAS * 2) * 2 * PI.toFloat() - PI.toFloat() / 2
                    val direccion = Offset(cos(angulo), sin(angulo))
                    val desde = center + direccion * (radio * 0.79f)
                    val hasta = center + direccion * (radio * (0.81f + 0.18f * nivel))
                    val color = if (i % 2 == 0) Principal else Acento
                    drawLine(color.copy(alpha = 0.25f), desde, hasta, radio * 0.045f, StrokeCap.Round)
                    drawLine(color, desde, hasta, radio * 0.018f, StrokeCap.Round)
                }
            }
            // Vinilo
            Box(
                Modifier.fillMaxSize(0.76f).neon(Principal, 400.dp, 2.dp)
                    .graphicsLayer { rotationZ = giro.value % 360f }
                    .clip(CircleShape).background(Color(0xFF101014)),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val radio = size.minDimension / 2
                    for (n in 0..10) {
                        drawCircle(Color(0xFF2C2C34), radio * (0.56f + n * 0.04f), style = Stroke(1.dp.toPx()))
                    }
                    // reflejos que dejan ver el giro
                    listOf(20f, 200f).forEach {
                        drawArc(Color.White.copy(alpha = 0.10f), it, 45f, false,
                            topLeft = center - Offset(radio * 0.78f, radio * 0.78f),
                            size = androidx.compose.ui.geometry.Size(radio * 1.56f, radio * 1.56f),
                            style = Stroke(radio * 0.36f))
                    }
                }
                Box(Modifier.fillMaxSize(0.52f).clip(CircleShape).background(Acento), contentAlignment = Alignment.Center) {
                    if (imagen != null) {
                        Image(imagen.asImageBitmap(), "Carátula", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(Principal, size.minDimension * 0.07f, center.copy(y = size.height * 0.2f))
                        }
                    }
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Negro))
                }
            }
            // Brazo del tocadiscos
            Canvas(Modifier.fillMaxSize()) {
                val lado = size.minDimension
                val eje = Offset(lado * 0.93f, lado * 0.07f)
                val codo = Offset(lado * 0.88f, lado * 0.27f)
                val aguja = Offset(lado * 0.76f, lado * 0.35f)
                val plata = Color(0xFFCFCFD6)
                rotate(brazo, eje) {
                    drawLine(plata, eje, codo, lado * 0.018f, StrokeCap.Round)
                    drawLine(plata, codo, aguja, lado * 0.018f, StrokeCap.Round)
                    drawCircle(Principal.copy(alpha = 0.3f), lado * 0.04f, aguja)
                    drawCircle(Principal, lado * 0.022f, aguja)
                }
                drawCircle(plata, lado * 0.045f, eje)
            }
        }
    }
}
