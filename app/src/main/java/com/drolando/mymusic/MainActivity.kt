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

class MainActivity : ComponentActivity() {
    private var futuro: ListenableFuture<MediaController>? = null
    private var control by mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val biblioteca = Biblioteca(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Dorado, background = Negro, surface = Negro)) {
                Surface(Modifier.fillMaxSize(), color = Negro) { Pantalla(biblioteca, control) }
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

data class Estado(
    val actual: String? = null,
    val sonando: Boolean = false,
    val posicion: Long = 0L,
    val duracion: Long = 0L,
    val aleatorio: Boolean = false,
    val repetir: Boolean = false
)

private fun elemento(c: Cancion): MediaItem = MediaItem.Builder()
    .setMediaId(c.uri)
    .setUri(c.uri)
    .setMediaMetadata(MediaMetadata.Builder().setTitle(c.titulo).setArtist(c.artista).build())
    .build()

private fun posicionEnCola(control: MediaController, uri: String): Int? =
    (0 until control.mediaItemCount).firstOrNull { control.getMediaItemAt(it).mediaId == uri }

@Composable
private fun Pantalla(biblioteca: Biblioteca, control: MediaController?) {
    var canciones by remember { mutableStateOf(biblioteca.cargar()) }
    var abierto by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<Cancion?>(null) }
    var quitando by remember { mutableStateOf<Cancion?>(null) }
    var estado by remember { mutableStateOf(Estado()) }
    val tareas = rememberCoroutineScope()

    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        tareas.launch {
            val nuevas = withContext(Dispatchers.IO) { uris.mapNotNull { biblioteca.leer(it) } }
            canciones = (canciones + nuevas).distinctBy { it.uri }
            biblioteca.guardar(canciones)
        }
    }

    LaunchedEffect(control) {
        while (control != null) {
            estado = Estado(
                actual = control.currentMediaItem?.mediaId,
                sonando = control.isPlaying,
                posicion = control.currentPosition,
                duracion = control.duration.coerceAtLeast(0L),
                aleatorio = control.shuffleModeEnabled,
                repetir = control.repeatMode == Player.REPEAT_MODE_ALL
            )
            delay(200)
        }
    }

    fun reproducir(indice: Int) {
        val c = control ?: return
        c.setMediaItems(canciones.map { elemento(it) }, indice, 0L)
        c.prepare()
        c.play()
    }

    val actual = canciones.firstOrNull { it.uri == estado.actual }

    if (abierto && actual != null) {
        Reproductor(biblioteca, control, actual, estado) { abierto = false }
    } else {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            Text(
                "My Music",
                style = TextStyle(color = Dorado, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                    shadow = Shadow(color = Rojo, blurRadius = 28f))
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { elegir.launch(arrayOf("audio/*")) }, border = BorderStroke(2.dp, Rojo)) {
                Text("+ Agregar canciones", color = Dorado, fontSize = 18.sp)
            }
            Spacer(Modifier.height(12.dp))

            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canciones.isEmpty()) {
                    item { Text("Aún no hay canciones.", color = Color.Gray) }
                }
                itemsIndexed(canciones, key = { _, c -> c.uri }) { indice, cancion ->
                    val activa = cancion.uri == estado.actual
                    var menu by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth()
                            .border(1.dp, if (activa) Rojo else Dorado.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .background(Panel, RoundedCornerShape(12.dp))
                            .clickable { reproducir(indice) }
                            .padding(start = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                            Text(cancion.titulo, color = if (activa) Rojo else Dorado, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(cancion.artista, color = Color.Gray, fontSize = 13.sp, maxLines = 1)
                        }
                        Box {
                            TextButton(onClick = { menu = true }) { Text("⋮", color = Dorado, fontSize = 22.sp) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Editar nombre y artista") },
                                    onClick = { menu = false; editando = cancion })
                                DropdownMenuItem(text = { Text("Quitar de My Music") },
                                    onClick = { menu = false; quitando = cancion })
                            }
                        }
                    }
                }
            }

            if (actual != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth()
                        .border(2.dp, Rojo, RoundedCornerShape(18.dp))
                        .background(Panel, RoundedCornerShape(18.dp))
                        .clickable { abierto = true }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(actual.titulo, color = Dorado, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Toca para abrir el reproductor", color = Color.Gray, fontSize = 12.sp)
                    }
                    BotonRedondo(if (estado.sonando) Icono.PAUSA else Icono.PLAY, 48.dp) {
                        control?.let { if (it.isPlaying) it.pause() else it.play() }
                    }
                    Spacer(Modifier.width(8.dp))
                    BotonRedondo(Icono.SIGUIENTE, 48.dp) { control?.seekToNext() }
                }
            }
        }
    }

    editando?.let { cancion ->
        var titulo by remember(cancion.uri) { mutableStateOf(cancion.titulo) }
        var artista by remember(cancion.uri) { mutableStateOf(cancion.artista) }
        AlertDialog(
            onDismissRequest = { editando = null },
            title = { Text("Editar canción") },
            text = {
                Column {
                    OutlinedTextField(titulo, { titulo = it }, label = { Text("Nombre") }, singleLine = true)
                    OutlinedTextField(artista, { artista = it }, label = { Text("Artista") }, singleLine = true)
                }
            },
            confirmButton = {
                BotonTexto("Guardar") {
                    val nueva = cancion.copy(
                        titulo = titulo.trim().ifEmpty { cancion.titulo },
                        artista = artista.trim().ifEmpty { "Artista desconocido" }
                    )
                    canciones = canciones.map { if (it.uri == nueva.uri) nueva else it }
                    biblioteca.guardar(canciones)
                    control?.let { c -> posicionEnCola(c, nueva.uri)?.let { c.replaceMediaItem(it, elemento(nueva)) } }
                    editando = null
                }
            },
            dismissButton = { BotonTexto("Cancelar") { editando = null } }
        )
    }

    quitando?.let { cancion ->
        AlertDialog(
            onDismissRequest = { quitando = null },
            title = { Text("¿Quitar canción?") },
            text = { Text("${cancion.titulo}\n\nSe quita de My Music junto con su letra guardada. El archivo sigue en tu celular.") },
            confirmButton = {
                BotonTexto("Quitar", true) {
                    control?.let { c -> posicionEnCola(c, cancion.uri)?.let { c.removeMediaItem(it) } }
                    canciones = canciones.filterNot { it.uri == cancion.uri }
                    biblioteca.guardar(canciones)
                    biblioteca.olvidar(cancion.uri)
                    quitando = null
                }
            },
            dismissButton = { BotonTexto("Cancelar") { quitando = null } }
        )
    }
}
