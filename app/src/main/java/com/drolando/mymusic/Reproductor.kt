package com.drolando.mymusic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Reproductor(
    biblioteca: Biblioteca,
    control: MediaController?,
    cancion: Cancion,
    estado: Estado,
    alCerrar: () -> Unit
) {
    var vista by remember { mutableStateOf("Disco") }
    var arrastre by remember(cancion.uri) { mutableStateOf<Float?>(null) }
    val context = LocalContext.current
    BackHandler(onBack = alCerrar)

    // La pantalla no se apaga mientras se ve la letra.
    val ventana = (context as? android.app.Activity)?.window
    DisposableEffect(vista) {
        if (vista == "Letra") ventana?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { ventana?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BotonTexto("‹ Lista", alPulsar = alCerrar)
            listOf("Disco", "Letra", "Ecualizador").forEach {
                BotonTexto(it, vista == it) { vista = it }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (vista) {
                "Letra" -> VistaLetra(control, cancion, estado)
                "Ecualizador" -> VistaEcualizador()
                else -> Disco(biblioteca, control, cancion, estado.sonando)
            }
        }

        Text(cancion.titulo, color = Dorado, fontSize = 20.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(cancion.artista, color = Color.Gray, maxLines = 1)
        Slider(
            value = arrastre ?: if (estado.duracion > 0) (estado.posicion.toFloat() / estado.duracion).coerceIn(0f, 1f) else 0f,
            onValueChange = { arrastre = it },
            onValueChangeFinished = {
                arrastre?.let { control?.seekTo((it * estado.duracion).toLong()) }
                arrastre = null
            },
            colors = SliderDefaults.colors(thumbColor = Rojo, activeTrackColor = Dorado)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tiempo(estado.posicion), color = Color.Gray, fontSize = 12.sp)
            Text(tiempo(estado.duracion), color = Color.Gray, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            BotonRedondo(Icono.ANTERIOR) { control?.seekToPrevious() }
            BotonRedondo(if (estado.sonando) Icono.PAUSA else Icono.PLAY, 76.dp) {
                control?.let { if (it.isPlaying) it.pause() else it.play() }
            }
            BotonRedondo(Icono.SIGUIENTE) { control?.seekToNext() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            BotonTexto(if (estado.aleatorio) "Aleatorio: sí" else "Aleatorio: no", estado.aleatorio) {
                control?.let { it.shuffleModeEnabled = !estado.aleatorio }
            }
            BotonTexto(if (estado.repetir) "Repetir: sí" else "Repetir: no", estado.repetir) {
                control?.let { it.repeatMode = if (estado.repetir) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ALL }
            }
        }
    }
}

@Composable
private fun Disco(biblioteca: Biblioteca, control: MediaController?, cancion: Cancion, sonando: Boolean) {
    val caratula by produceState<Pair<String, android.graphics.Bitmap?>?>(null, cancion.uri) {
        value = withContext(Dispatchers.IO) { cancion.uri to biblioteca.caratula(cancion.uri) }
    }
    val imagen = caratula?.takeIf { it.first == cancion.uri }?.second

    val giro = remember { Animatable(0f) }
    LaunchedEffect(sonando) {
        while (sonando) {
            giro.animateTo(giro.value + 360f, tween(12000, easing = LinearEasing))
        }
    }
    val pulso by rememberInfiniteTransition(label = "neon").animateFloat(
        initialValue = 0.25f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulso"
    )
    val brillo = if (sonando) pulso else 0.25f

    var recorrido by remember { mutableStateOf(0f) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(control) {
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
        Canvas(Modifier.fillMaxSize()) {
            val radio = size.minDimension / 2
            drawCircle(
                Brush.radialGradient(
                    0.65f to Rojo.copy(alpha = brillo), 1f to Color.Transparent, radius = radio
                ), radio
            )
        }
        Box(
            Modifier.padding(24.dp).aspectRatio(1f)
                .graphicsLayer { rotationZ = giro.value % 360f }
                .clip(CircleShape).background(Panel).border(3.dp, Dorado, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (imagen != null) {
                Image(imagen.asImageBitmap(), "Carátula", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    val radio = size.minDimension / 2
                    listOf(0.85f, 0.7f, 0.55f).forEach {
                        drawCircle(Dorado.copy(alpha = 0.25f), radio * it, style = Stroke(2f))
                    }
                    drawCircle(Rojo, radio * 0.32f)
                    drawCircle(Dorado, radio * 0.08f)
                    drawCircle(Dorado, radio * 0.04f, center.copy(y = center.y - radio * 0.7f))
                }
            }
        }
    }
}

fun tiempo(ms: Long): String = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
