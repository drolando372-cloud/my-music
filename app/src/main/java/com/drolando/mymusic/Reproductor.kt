package com.drolando.mymusic

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.session.MediaController

@Composable
fun Reproductor(
    biblioteca: Biblioteca,
    control: MediaController?,
    cancion: Cancion,
    estado: Estado,
    vistaInicial: String,
    alCerrar: () -> Unit
) {
    var vista by remember { mutableStateOf(vistaInicial) }
    var temporizador by remember { mutableStateOf(false) }
    if (temporizador) DialogoTemporizador { temporizador = false }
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
        Modifier.fillMaxSize().fondoNeon().safeDrawingPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            BotonTexto("‹ Lista", alPulsar = alCerrar)
            listOf("Disco", "Letra", "Lab").forEach {
                BotonTexto(it, vista == it) { vista = it }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Crossfade(vista, animationSpec = tween(260), label = "vista") { v ->
                when (v) {
                    "Letra" -> VistaLetra(control, cancion, estado)
                    "Lab" -> Laboratorio(cancion, estado.sonando)
                    else -> Disco(biblioteca, control, cancion, estado.sonando)
                }
            }
        }

        if (vista != "Lab") {
            Text(cancion.titulo, color = Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Text(cancion.artista, color = Gris, maxLines = 1)
        } else Text(cancion.titulo, color = Gris, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        BarraNeon(
            valor = arrastre ?: if (estado.duracion > 0) (estado.posicion.toFloat() / estado.duracion).coerceIn(0f, 1f) else 0f,
            alCambiar = { arrastre = it },
            alSoltar = {
                arrastre?.let { control?.seekTo((it * estado.duracion).toLong()) }
                arrastre = null
            }
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tiempo(estado.posicion), color = Gris, fontSize = 12.sp)
            Text(tiempo(estado.duracion), color = Gris, fontSize = 12.sp)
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
            BotonTexto("⏾ Dormir", Temporizador.activo) { temporizador = true }
            BotonTexto(if (estado.repetir) "Repetir: sí" else "Repetir: no", estado.repetir) {
                control?.let { it.repeatMode = if (estado.repetir) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ALL }
            }
        }
    }
}

fun tiempo(ms: Long): String = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
