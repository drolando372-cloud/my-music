package com.drolando.mymusic

import android.content.ComponentName
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Negro = Color(0xFF000000)
private val Panel = Color(0xFF111111)
private val Dorado = Color(0xFFFFD700)
private val Rojo = Color(0xFFFF1744)

class MainActivity : ComponentActivity() {
    private var futuro: ListenableFuture<MediaController>? = null
    private var control by mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val biblioteca = Biblioteca(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Dorado, background = Negro, surface = Negro)) {
                Pantalla(biblioteca, control)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val nuevo = MediaController.Builder(this, token).buildAsync()
        futuro = nuevo
        nuevo.addListener({ if (!nuevo.isCancelled) control = nuevo.get() }, mainExecutor)
    }

    override fun onStop() {
        control = null
        futuro?.let { MediaController.releaseFuture(it) }
        super.onStop()
    }
}

@Composable
private fun Pantalla(biblioteca: Biblioteca, control: MediaController?) {
    var canciones by remember { mutableStateOf(biblioteca.cargar()) }
    val tareas = rememberCoroutineScope()

    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        tareas.launch {
            val nuevas = withContext(Dispatchers.IO) { uris.mapNotNull { biblioteca.leer(it) } }
            canciones = (canciones + nuevas).distinctBy { it.uri }
            biblioteca.guardar(canciones)
        }
    }

    // Estado del reproductor, actualizado dos veces por segundo.
    var actual by remember { mutableStateOf<String?>(null) }
    var sonando by remember { mutableStateOf(false) }
    var posicion by remember { mutableStateOf(0L) }
    var duracion by remember { mutableStateOf(0L) }
    var aleatorio by remember { mutableStateOf(false) }
    var repetir by remember { mutableStateOf(false) }
    var arrastre by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(control) {
        while (control != null) {
            actual = control.currentMediaItem?.mediaId
            sonando = control.isPlaying
            posicion = control.currentPosition
            duracion = control.duration.coerceAtLeast(0L)
            aleatorio = control.shuffleModeEnabled
            repetir = control.repeatMode == Player.REPEAT_MODE_ALL
            delay(500)
        }
    }

    fun reproducir(indice: Int) {
        val c = control ?: return
        val elementos = canciones.map {
            MediaItem.Builder()
                .setMediaId(it.uri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(it.titulo).setArtist(it.artista).build())
                .build()
        }
        c.setMediaItems(elementos, indice, 0L)
        c.prepare()
        c.play()
    }

    Column(Modifier.fillMaxSize().background(Negro).safeDrawingPadding().padding(16.dp)) {
        Text(
            "My Music",
            style = TextStyle(color = Dorado, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                shadow = Shadow(color = Rojo, blurRadius = 28f))
        )
        Spacer(Modifier.height(12.dp))
        BotonNeon("+ Agregar canciones") { elegir.launch(arrayOf("audio/*")) }
        Spacer(Modifier.height(12.dp))

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canciones.isEmpty()) {
                item { Text("Aún no hay canciones.", color = Color.Gray) }
            }
            itemsIndexed(canciones, key = { _, c -> c.uri }) { indice, cancion ->
                val activa = cancion.uri == actual
                Column(
                    Modifier.fillMaxWidth()
                        .border(1.dp, if (activa) Rojo else Dorado.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .background(Panel, RoundedCornerShape(12.dp))
                        .clickable { reproducir(indice) }
                        .padding(12.dp)
                ) {
                    Text(cancion.titulo, color = if (activa) Rojo else Dorado, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(cancion.artista, color = Color.Gray, fontSize = 13.sp, maxLines = 1)
                }
            }
        }

        Slider(
            value = arrastre ?: if (duracion > 0) posicion.toFloat() / duracion else 0f,
            onValueChange = { arrastre = it },
            onValueChangeFinished = {
                arrastre?.let { control?.seekTo((it * duracion).toLong()) }
                arrastre = null
            },
            colors = SliderDefaults.colors(thumbColor = Rojo, activeTrackColor = Dorado)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(tiempo(posicion), color = Color.Gray, fontSize = 12.sp)
            Text(tiempo(duracion), color = Color.Gray, fontSize = 12.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            BotonNeon("⏮") { control?.seekToPrevious() }
            BotonNeon(if (sonando) "⏸" else "▶") { control?.let { if (it.isPlaying) it.pause() else it.play() } }
            BotonNeon("⏭") { control?.seekToNext() }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton({ control?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled } }) {
                Text(if (aleatorio) "Aleatorio: sí" else "Aleatorio: no", color = if (aleatorio) Rojo else Dorado)
            }
            TextButton({
                control?.let { it.repeatMode = if (repetir) Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ALL }
            }) {
                Text(if (repetir) "Repetir: sí" else "Repetir: no", color = if (repetir) Rojo else Dorado)
            }
        }
    }
}

@Composable
private fun BotonNeon(texto: String, alPulsar: () -> Unit) {
    OutlinedButton(
        onClick = alPulsar,
        border = BorderStroke(2.dp, Rojo),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Dorado)
    ) { Text(texto, fontSize = 18.sp) }
}

private fun tiempo(ms: Long): String = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
