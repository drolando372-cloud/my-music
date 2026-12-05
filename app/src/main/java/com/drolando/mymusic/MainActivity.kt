package com.drolando.mymusic

import android.content.ComponentName
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
        biblioteca.limpiarAntiguas()
        Tema.indice = biblioteca.estilo.coerceIn(0, Tema.estilos.lastIndex)
        setContent {
            val letra = if (Tema.actual.retro) FontFamily.Monospace else FontFamily.Default
            val base = Typography()
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Principal, onPrimary = Negro, background = Negro, surface = Negro, onSurface = Texto,
                    surfaceContainerHigh = Panel, surfaceContainer = Panel
                ),
                typography = base.copy(
                    bodyLarge = base.bodyLarge.copy(fontFamily = letra),
                    bodyMedium = base.bodyMedium.copy(fontFamily = letra),
                    bodySmall = base.bodySmall.copy(fontFamily = letra),
                    labelLarge = base.labelLarge.copy(fontFamily = letra),
                    headlineSmall = base.headlineSmall.copy(fontFamily = letra)
                )
            ) {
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

private val ORDENES = listOf("Nombre", "Artista", "Duración", "Más escuchadas", "Recientes")
private const val TODAS = "\u0000todas"
private const val FAVORITAS = "\u0000favoritas"

private fun total(ms: Long): String {
    val minutos = ms / 60000
    return if (minutos >= 60) "${minutos / 60} h ${minutos % 60} min" else "$minutos min"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pantalla(biblioteca: Biblioteca, control: MediaController?) {
    var canciones by remember { mutableStateOf(biblioteca.cargar()) }
    var abierto by remember { mutableStateOf(false) }
    var vistaInicial by remember { mutableStateOf("Disco") }
    var editando by remember { mutableStateOf<Cancion?>(null) }
    var quitando by remember { mutableStateOf<Cancion?>(null) }
    var estado by remember { mutableStateOf(Estado()) }
    val tareas = rememberCoroutineScope()
    var busqueda by remember { mutableStateOf("") }
    var filtro by remember { mutableStateOf(TODAS) }
    var listas by remember { mutableStateOf(biblioteca.listas()) }
    var orden by remember { mutableStateOf(biblioteca.orden.coerceIn(0, ORDENES.lastIndex)) }
    var menuOrden by remember { mutableStateOf(false) }
    var conteos by remember { mutableStateOf(biblioteca.conteos()) }
    var seleccion by remember { mutableStateOf(emptySet<String>()) }
    var paraLista by remember { mutableStateOf<Set<String>?>(null) } // canciones que van a una lista
    var nuevaLista by remember { mutableStateOf(false) }
    var borrarLista by remember { mutableStateOf(false) }
    var quitarVarias by remember { mutableStateOf(false) }
    var temporizador by remember { mutableStateOf(false) }
    var destinoCaratula by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    var favoritas by remember { mutableStateOf(biblioteca.favoritas) }
    var ajustes by remember { mutableStateOf(false) }
    val lista = rememberLazyListState()

    // Las canciones nuevas y las antiguas sin duración se miden en segundo plano.
    LaunchedEffect(Unit) {
        val faltan = canciones.filter { it.duracion == 0L }
        if (faltan.isNotEmpty()) {
            val medidas = withContext(Dispatchers.IO) { faltan.associate { it.uri to biblioteca.duracionDe(it.uri) } }
            canciones = canciones.map { c -> medidas[c.uri]?.let { c.copy(duracion = it) } ?: c }
            biblioteca.guardar(canciones)
        }
    }
    LaunchedEffect(estado.actual, estado.posicion / 5000, orden) { conteos = biblioteca.conteos() }

    // Se ocultan los archivos de la papelera; luego filtro, búsqueda y orden.
    val filtradas = canciones.filter {
        !it.titulo.startsWith(".trashed-") &&
            when (filtro) {
                TODAS -> true
                FAVORITAS -> it.uri in favoritas
                else -> it.uri in listas[filtro].orEmpty()
            } &&
            Nombres.coincide(it, busqueda)
    }
    val visibles = when (orden) {
        0 -> filtradas.sortedBy { Nombres.plano(it.titulo) }
        1 -> filtradas.sortedWith(compareBy({ Nombres.plano(it.artista) }, { Nombres.plano(it.titulo) }))
        2 -> filtradas.sortedBy { it.duracion }
        3 -> filtradas.sortedByDescending { conteos[it.uri] ?: 0 }
        else -> filtradas.reversed()
    }

    fun alternarFavorita(uri: String) {
        favoritas = if (uri in favoritas) favoritas - uri else favoritas + uri
        biblioteca.favoritas = favoritas
    }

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
        val elegida = visibles[indice]
        // Los audios largos continúan donde los dejaste.
        val desde = if (elegida.duracion >= 10 * 60_000L) biblioteca.marca(elegida.uri) else 0L
        c.setMediaItems(visibles.map { elemento(it) }, indice, desde)
        c.prepare()
        c.play()
    }

    fun alAzar() {
        val c = control ?: return
        if (visibles.isEmpty()) return
        c.setMediaItems(visibles.map { elemento(it) }, visibles.indices.random(), 0L)
        c.shuffleModeEnabled = true
        c.prepare()
        c.play()
    }

    fun quitar(uris: Set<String>) {
        uris.forEach { uri ->
            control?.let { c -> posicionEnCola(c, uri)?.let { c.removeMediaItem(it) } }
            biblioteca.olvidar(uri)
        }
        canciones = canciones.filterNot { it.uri in uris }
        biblioteca.guardar(canciones)
        favoritas = favoritas - uris
        biblioteca.favoritas = favoritas
        listas = listas.mapValues { (_, l) -> l.filterNot { it in uris } }
        biblioteca.guardarListas(listas)
    }

    fun agregarALista(nombre: String, uris: Set<String>) {
        listas = (listas + (nombre to (listas[nombre].orEmpty() + uris).distinct())).toSortedMap()
        biblioteca.guardarListas(listas)
        seleccion = emptySet()
        Toast.makeText(context, "Añadido a $nombre", Toast.LENGTH_SHORT).show()
    }

    fun sacarDeLista(uris: Set<String>) {
        listas = listas + (filtro to listas[filtro].orEmpty().filterNot { it in uris })
        biblioteca.guardarListas(listas)
        seleccion = emptySet()
    }

    fun marcarSeleccion(uri: String) {
        seleccion = if (uri in seleccion) seleccion - uri else seleccion + uri
    }

    val elegirImagen = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { imagen ->
        val destino = destinoCaratula
        if (imagen != null && destino.isNotEmpty()) {
            tareas.launch {
                val bien = withContext(Dispatchers.IO) { biblioteca.ponerCaratula(destino, imagen) }
                if (bien) Caratulas.version++
                else Toast.makeText(context, "No se pudo usar esa imagen", Toast.LENGTH_LONG).show()
            }
        }
    }

    BackHandler(enabled = seleccion.isNotEmpty()) { seleccion = emptySet() }

    val actual = canciones.firstOrNull { it.uri == estado.actual }

    if (abierto && actual != null) {
        Reproductor(biblioteca, control, actual, estado, vistaInicial) { abierto = false }
    } else {
        Column(Modifier.fillMaxSize().fondoNeon().safeDrawingPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "My Music", Modifier.weight(1f),
                    style = TextStyle(color = Texto, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        shadow = Shadow(color = Acento, blurRadius = 36f))
                )
                BotonTexto("⏾", Temporizador.activo) { temporizador = true }
                BotonTexto("🎨 Estilo") { ajustes = true }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                busqueda, { busqueda = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Buscar canción o artista") },
                trailingIcon = { if (busqueda.isNotEmpty()) BotonTexto("✕") { busqueda = "" } }
            )
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                BotonTexto("Todas", filtro == TODAS) { filtro = TODAS }
                BotonTexto("★ Favoritas", filtro == FAVORITAS) { filtro = FAVORITAS }
                listas.keys.forEach { nombre -> BotonTexto(nombre, filtro == nombre) { filtro = nombre } }
                BotonTexto("+ Lista") { nuevaLista = true }
            }
            if (seleccion.isNotEmpty()) {
                Text("${seleccion.size} seleccionadas", color = Texto)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    BotonTexto("Marcar todas") { seleccion = visibles.map { it.uri }.toSet() }
                    BotonTexto("A lista") { paraLista = seleccion }
                    if (filtro in listas) BotonTexto("Sacar de la lista") { sacarDeLista(seleccion) }
                    BotonTexto("Quitar", true) { quitarVarias = true }
                    BotonTexto("Cancelar") { seleccion = emptySet() }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${visibles.size} canciones · ${total(visibles.sumOf { it.duracion.coerceAtLeast(0L) })}",
                        Modifier.weight(1f), color = Gris, fontSize = 13.sp
                    )
                    Box {
                        BotonTexto("${ORDENES[orden]} ▾") { menuOrden = true }
                        DropdownMenu(expanded = menuOrden, onDismissRequest = { menuOrden = false }) {
                            ORDENES.forEachIndexed { i, nombre ->
                                DropdownMenuItem(text = { Text(nombre) }, onClick = {
                                    orden = i
                                    biblioteca.orden = i
                                    menuOrden = false
                                    tareas.launch { lista.scrollToItem(0) }
                                })
                            }
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    BotonTexto("⤨ Al azar") { alAzar() }
                    BotonTexto("◎ Actual") {
                        val i = visibles.indexOfFirst { it.uri == estado.actual }
                        if (i >= 0) tareas.launch { lista.animateScrollToItem(i) }
                    }
                    BotonTexto("+ Agregar") { elegir.launch(arrayOf("audio/*")) }
                    BotonTexto("⚗ Laboratorio") {
                        if (actual != null) {
                            vistaInicial = "Lab"
                            abierto = true
                        } else Toast.makeText(context, "Pon una canción para entrar al laboratorio", Toast.LENGTH_SHORT).show()
                    }
                    if (filtro in listas) BotonTexto("Eliminar lista", true) { borrarLista = true }
                }
            }

            LazyColumn(
                Modifier.weight(1f), state = lista,
                contentPadding = PaddingValues(4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibles.isEmpty()) {
                    item { Text("No hay canciones para mostrar.", color = Gris) }
                }
                itemsIndexed(visibles, key = { _, c -> c.uri }) { indice, cancion ->
                    val activa = cancion.uri == estado.actual
                    var menu by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth()
                            .background(Panel, RoundedCornerShape(Tema.esquina))
                            .then(
                                if (activa) Modifier.neon(Acento, Tema.esquina)
                                else Modifier.border(1.dp, Principal.copy(alpha = 0.22f), RoundedCornerShape(Tema.esquina))
                            )
                            .combinedClickable(
                                onClick = { if (seleccion.isEmpty()) reproducir(indice) else marcarSeleccion(cancion.uri) },
                                onLongClick = { marcarSeleccion(cancion.uri) }
                            )
                            .padding(start = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (seleccion.isNotEmpty()) {
                            Checkbox(cancion.uri in seleccion, { marcarSeleccion(cancion.uri) })
                        }
                        Miniatura(biblioteca, cancion.uri)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 12.dp)) {
                            Text(cancion.titulo, color = if (activa) Principal else Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val veces = conteos[cancion.uri] ?: 0
                            val detalle = buildString {
                                if (cancion.duracion > 0) append(tiempo(cancion.duracion)).append(" · ")
                                if (orden == 3) append("$veces veces · ")
                                append(cancion.artista)
                            }
                            Text(detalle, color = Gris, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val favorita = cancion.uri in favoritas
                        Text(
                            if (favorita) "★" else "☆",
                            Modifier.clickable { alternarFavorita(cancion.uri) }.padding(8.dp),
                            color = if (favorita) Principal else Gris, fontSize = 22.sp
                        )
                        Box {
                            TextButton(onClick = { menu = true }) { Text("⋮", color = Texto, fontSize = 22.sp) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Editar nombre y artista") },
                                    onClick = { menu = false; editando = cancion })
                                DropdownMenuItem(text = { Text("Añadir a una lista") },
                                    onClick = { menu = false; paraLista = setOf(cancion.uri) })
                                if (filtro in listas) {
                                    DropdownMenuItem(text = { Text("Sacar de esta lista") },
                                        onClick = { menu = false; sacarDeLista(setOf(cancion.uri)) })
                                }
                                DropdownMenuItem(text = { Text("Elegir carátula") }, onClick = {
                                    menu = false
                                    destinoCaratula = cancion.uri
                                    elegirImagen.launch(arrayOf("image/*"))
                                })
                                DropdownMenuItem(text = { Text("Seleccionar varias") },
                                    onClick = { menu = false; marcarSeleccion(cancion.uri) })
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
                        .background(Panel, RoundedCornerShape(Tema.esquina))
                        .neon(Acento, Tema.esquina)
                        .clickable { vistaInicial = "Disco"; abierto = true }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(actual.titulo, color = Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Toca para abrir el reproductor", color = Gris, fontSize = 12.sp)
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

    if (ajustes) {
        AlertDialog(
            onDismissRequest = { ajustes = false },
            title = { Text("Elige tu estilo") },
            text = {
                Column(
                    Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()).padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Tema.estilos.forEachIndexed { i, opcion ->
                        Row(
                            Modifier.fillMaxWidth()
                                .background(Panel, RoundedCornerShape(Tema.esquina))
                                .neon(opcion.principal, Tema.esquina)
                                .clickable { Tema.indice = i; biblioteca.estilo = i; MiWidget.actualizar(context) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(opcion.nombre, Modifier.weight(1f), color = Texto)
                            Box(Modifier.size(18.dp).background(opcion.principal, CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.size(18.dp).background(opcion.acento, CircleShape))
                            Text(if (Tema.indice == i) "  ✓" else "     ", color = Texto)
                        }
                    }
                }
            },
            confirmButton = { BotonTexto("Listo") { ajustes = false } }
        )
    }

    if (temporizador) DialogoTemporizador { temporizador = false }

    paraLista?.let { uris ->
        DialogoLista(listas.keys.toList(), { paraLista = null }) { nombre ->
            agregarALista(nombre, uris)
            paraLista = null
        }
    }

    if (nuevaLista) {
        DialogoLista(emptyList(), { nuevaLista = false }) { nombre ->
            if (nombre !in listas) {
                listas = (listas + (nombre to emptyList<String>())).toSortedMap()
                biblioteca.guardarListas(listas)
            }
            filtro = nombre
            nuevaLista = false
        }
    }

    if (borrarLista) {
        Confirmar("¿Eliminar la lista $filtro?", "Las canciones siguen en My Music.", { borrarLista = false }) {
            listas = listas - filtro
            biblioteca.guardarListas(listas)
            filtro = TODAS
            borrarLista = false
        }
    }

    if (quitarVarias) {
        Confirmar("¿Quitar ${seleccion.size} canciones?", "Se quitan de My Music. Los archivos siguen en tu celular.",
            { quitarVarias = false }) {
            quitar(seleccion)
            seleccion = emptySet()
            quitarVarias = false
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
                    quitar(setOf(cancion.uri))
                    quitando = null
                }
            },
            dismissButton = { BotonTexto("Cancelar") { quitando = null } }
        )
    }
}
