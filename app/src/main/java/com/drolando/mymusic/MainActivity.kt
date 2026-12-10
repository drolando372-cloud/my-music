package com.drolando.mymusic

import android.content.ComponentName
import android.os.Bundle
import android.widget.Toast
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
        Errores.instalar(applicationContext)
        biblioteca.limpiarAntiguas()
        Tema.indice = biblioteca.estilo.coerceIn(0, Tema.estilos.lastIndex)
        MiWidget.actualizar(applicationContext)
        setContent {
            // Reloj de las animaciones de fondo (unos 30 cuadros por segundo; se detiene si la app no se ve).
            LaunchedEffect(Unit) {
                var antes = 0L
                while (true) withFrameNanos { ahora ->
                    if (antes == 0L) antes = ahora
                    val dt = (ahora - antes) / 1e9f
                    if (dt >= 0.033f) {
                        Tema.tiempo += dt
                        antes = ahora
                    }
                }
            }
            val letra = Tema.actual.fuente
            val esquina = Tema.esquina
            val base = Typography()
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Principal, onPrimary = Negro, secondary = Acento, background = Negro, surface = Negro,
                    onSurface = Texto, onSurfaceVariant = Gris, outline = Principal.copy(alpha = 0.4f),
                    surfaceContainerHigh = Panel, surfaceContainer = Panel
                ),
                shapes = Shapes(
                    extraSmall = RoundedCornerShape(esquina), small = RoundedCornerShape(esquina),
                    medium = RoundedCornerShape(esquina), large = RoundedCornerShape(esquina),
                    extraLarge = RoundedCornerShape(esquina)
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

    // Cuando el teléfono avisa que hay música nueva, se espera un par de segundos y se busca.
    private val manejador = Handler(Looper.getMainLooper())
    private val avisar = Runnable { Cambios.visita++ }
    private val observador = object : ContentObserver(manejador) {
        override fun onChange(selfChange: Boolean) {
            manejador.removeCallbacks(avisar)
            manejador.postDelayed(avisar, 2000)
        }
    }

    override fun onStart() {
        super.onStart()
        Cambios.visita++
        contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observador)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val nuevo = MediaController.Builder(this, token).buildAsync()
        futuro = nuevo
        nuevo.addListener({ if (!nuevo.isCancelled) control = nuevo.get() }, mainExecutor)
    }

    override fun onStop() {
        contentResolver.unregisterContentObserver(observador)
        manejador.removeCallbacks(avisar)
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
    val contextoError = LocalContext.current
    var errorPrevio by remember { mutableStateOf(Errores.pendiente(contextoError)) }
    errorPrevio?.let { texto ->
        AlertDialog(
            onDismissRequest = { Errores.borrar(contextoError); errorPrevio = null },
            title = { Text("La app se cerró la vez pasada") },
            text = { Text(texto.take(900), fontSize = 10.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { Errores.borrar(contextoError); errorPrevio = null }) { Text("Entendido") } }
        )
    }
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
    var restaurar by remember { mutableStateOf(false) }
    var restaurarCon by remember { mutableStateOf<Cancion?>(null) }
    var pantallaAjustes by remember { mutableStateOf(false) }
    val escaner = remember { Escaner(context.applicationContext) }
    var autoOn by remember { mutableStateOf(escaner.activado) }
    var permiso by remember { mutableStateOf(escaner.tienePermiso()) }
    var zona by remember { mutableIntStateOf(escaner.zona) }
    var buscando by remember { mutableStateOf(false) }
    var recien by remember { mutableStateOf(emptySet<String>()) }
    var ocultasN by remember { mutableIntStateOf(escaner.ocultas.count { it.startsWith("content://") }) }
    val lista = rememberLazyListState()

    // Una copia mejorada (u otra pantalla) añadió canciones: se vuelve a leer la biblioteca.
    LaunchedEffect(Cambios.version) { if (Cambios.version > 0) canciones = biblioteca.cargar() }

    // Agregar solas las canciones nuevas del teléfono (y quitar las que ya no existen).
    suspend fun buscarNuevas() {
        if (autoOn != true || !escaner.tienePermiso()) return
        buscando = true
        val h = withContext(Dispatchers.IO) { runCatching { escaner.buscar(canciones) }.getOrNull() }
        buscando = false
        if (h == null) return
        if (h.nuevas.isNotEmpty() || h.perdidas.isNotEmpty()) {
            canciones = (canciones.filterNot { it.uri in h.perdidas } + h.nuevas).distinctBy { it.uri }
            biblioteca.guardar(canciones)
            h.perdidas.forEach { biblioteca.olvidar(it) }
        }
        if (h.nuevas.isNotEmpty()) {
            recien = recien + h.nuevas.map { it.uri }
            val n = h.nuevas.size
            Toast.makeText(context, if (n == 1) "Se agregó 1 canción nueva" else "Se agregaron $n canciones nuevas", Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(Cambios.visita, autoOn, permiso) { buscarNuevas() }

    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permiso = ok
        escaner.activado = ok
        autoOn = ok
        if (!ok) Toast.makeText(context, "Sin el permiso de audio no puedo buscar tu música. Puedes dárselo en los ajustes del teléfono.", Toast.LENGTH_LONG).show()
    }
    fun activarAuto() {
        if (escaner.tienePermiso()) {
            permiso = true
            escaner.activado = true
            autoOn = true
        } else pedirPermiso.launch(escaner.permiso())
    }
    fun desactivarAuto() {
        escaner.activado = false
        autoOn = false
    }

    // Cola: reproducir a continuación o al final
    fun encolar(cancion: Cancion, siguiente: Boolean) {
        val c = control ?: return
        if (c.mediaItemCount == 0) {
            c.setMediaItems(listOf(elemento(cancion)), 0, 0L)
            c.prepare()
            c.play()
            return
        }
        if (c.currentMediaItem?.mediaId == cancion.uri) {
            Toast.makeText(context, "Esa canción ya está sonando", Toast.LENGTH_SHORT).show()
            return
        }
        posicionEnCola(c, cancion.uri)?.let { c.removeMediaItem(it) }
        val lugar = if (siguiente) c.currentMediaItemIndex + 1 else c.mediaItemCount
        c.addMediaItem(lugar, elemento(cancion))
        Toast.makeText(context, if (siguiente) "Sonará a continuación" else "Añadida a la cola", Toast.LENGTH_SHORT).show()
    }

    fun compartir(cancion: Cancion) {
        runCatching {
            val intento = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "audio/*"
                putExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri.parse(cancion.uri))
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(android.content.Intent.createChooser(intento, "Compartir canción"))
        }
    }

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
        escaner.ocultar(uris)
        ocultasN = escaner.ocultas.count { it.startsWith("content://") }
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
    val destino = when {
        restaurar -> 2
        pantallaAjustes -> 3
        abierto && actual != null -> 1
        else -> 0
    }

    AnimatedContent(
        targetState = destino,
        transitionSpec = {
            if (targetState > initialState) {
                (fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 12 }) togetherWith fadeOut(tween(160))
            } else {
                fadeIn(tween(240)) togetherWith (fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 12 })
            }
        },
        label = "pantallas"
    ) { pantalla ->
        if (pantalla == 2) {
            PantallaRestore(canciones, biblioteca, restaurarCon) { restaurar = false; restaurarCon = null }
        } else if (pantalla == 3) {
            PantallaAjustes(
                activo = autoOn == true && escaner.tienePermiso(),
                faltaPermiso = autoOn == true && !escaner.tienePermiso(),
                zona = zona, buscando = buscando, ocultas = ocultasN, ultima = escaner.ultima,
                alActivar = { activarAuto() },
                alDesactivar = { desactivarAuto() },
                alZona = { zona = it; escaner.zona = it; Cambios.visita++ },
                alBuscar = { Cambios.visita++ },
                alMostrarOcultas = { escaner.ocultas = emptySet(); ocultasN = 0; Cambios.visita++ },
                alEstilo = { ajustes = true },
                alTemporizador = { temporizador = true },
                alRestore = { restaurarCon = null; pantallaAjustes = false; restaurar = true },
                alLaboratorio = {
                    if (actual != null) {
                        vistaInicial = "Lab"
                        pantallaAjustes = false
                        abierto = true
                    } else Toast.makeText(context, "Pon una canción para entrar al laboratorio", Toast.LENGTH_SHORT).show()
                },
                alCerrar = { pantallaAjustes = false }
            )
        } else if (pantalla == 1 && actual != null) {
            Reproductor(biblioteca, control, actual, estado, vistaInicial) { abierto = false }
        } else {
            val forma = RoundedCornerShape(Tema.esquina)
            Column(Modifier.fillMaxSize().fondoNeon().safeDrawingPadding().padding(horizontal = 16.dp)) {
                // ---- Cabecera ----
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Resonancia",
                            style = TextStyle(color = Texto, fontSize = 32.sp, fontWeight = FontWeight.Bold,
                                shadow = Shadow(color = Acento, blurRadius = 30f))
                        )
                        Text("${Tema.actual.etiqueta}  ·  ${visibles.size} canciones" + if (buscando) "  ·  buscando…" else "", color = Gris, fontSize = 12.sp)
                    }
                    Chip("⏾", Temporizador.activo) { temporizador = true }
                    Spacer(Modifier.width(4.dp))
                    Chip("🎨") { ajustes = true }
                    Spacer(Modifier.width(4.dp))
                    Chip("⚙") { pantallaAjustes = true }
                }
                if (autoOn == null) {
                    Tarjeta(Modifier.padding(bottom = 8.dp), resaltada = true) {
                        Text("✨ Agregar canciones solas", color = Texto, fontWeight = FontWeight.Bold)
                        Text(
                            "Lo que descargues o copies a Música y Descargas aparecerá aquí sin que hagas nada.",
                            color = Gris, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            BotonAccion("Activar", Modifier.weight(1f)) { activarAuto() }
                            Chip("Ahora no") { desactivarAuto() }
                        }
                    }
                }
                OutlinedTextField(
                    busqueda, { busqueda = it }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = forma,
                    placeholder = { Text("Buscar canción o artista") },
                    leadingIcon = { Text("⌕", color = Gris, fontSize = 20.sp) },
                    trailingIcon = { if (busqueda.isNotEmpty()) Chip("✕") { busqueda = "" } },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Acento, unfocusedBorderColor = Principal.copy(alpha = 0.3f), cursorColor = Acento,
                        focusedContainerColor = Panel, unfocusedContainerColor = Panel
                    )
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp)) {
                    Chip("Todas", filtro == TODAS, Modifier.padding(end = 6.dp)) { filtro = TODAS }
                    Chip("★ Favoritas", filtro == FAVORITAS, Modifier.padding(end = 6.dp)) { filtro = FAVORITAS }
                    listas.keys.forEach { nombre -> Chip(nombre, filtro == nombre, Modifier.padding(end = 6.dp)) { filtro = nombre } }
                    Chip("+ Lista") { nuevaLista = true }
                }
                if (seleccion.isNotEmpty()) {
                    Tarjeta(Modifier.padding(bottom = 6.dp), resaltada = true) {
                        Text("${seleccion.size} seleccionadas", color = Texto, fontWeight = FontWeight.Bold)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("Marcar todas") { seleccion = visibles.map { it.uri }.toSet() }
                            Chip("A lista") { paraLista = seleccion }
                            if (filtro in listas) Chip("Sacar de la lista") { sacarDeLista(seleccion) }
                            Chip("Quitar", true) { quitarVarias = true }
                            Chip("Cancelar") { seleccion = emptySet() }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${visibles.size} canciones · ${total(visibles.sumOf { it.duracion.coerceAtLeast(0L) })}",
                            Modifier.weight(1f), color = Gris, fontSize = 13.sp
                        )
                        Box {
                            Chip("${ORDENES[orden]} ▾") { menuOrden = true }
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
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("⤨ Al azar") { alAzar() }
                        Chip("◎ Actual") {
                            val i = visibles.indexOfFirst { it.uri == estado.actual }
                            if (i >= 0) tareas.launch { lista.animateScrollToItem(i) }
                        }
                        Chip("+ Agregar") { elegir.launch(arrayOf("audio/*")) }
                        if (autoOn == true) Chip(if (buscando) "⟳ Buscando…" else "⟳ Buscar nuevas") { Cambios.visita++ }
                        Chip("⚗ Laboratorio") {
                            if (actual != null) {
                                vistaInicial = "Lab"
                                abierto = true
                            } else Toast.makeText(context, "Pon una canción para entrar al laboratorio", Toast.LENGTH_SHORT).show()
                        }
                        Chip("✦ Audio Restore", true) { restaurarCon = null; restaurar = true }
                        if (filtro in listas) Chip("Eliminar lista", true) { borrarLista = true }
                    }
                }

                // ---- Lista ----
                LazyColumn(
                    Modifier.weight(1f), state = lista,
                    contentPadding = PaddingValues(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (visibles.isEmpty()) {
                        item { Text("No hay canciones para mostrar.", color = Gris) }
                    }
                    itemsIndexed(visibles, key = { _, c -> c.uri }) { indice, cancion ->
                        val activa = cancion.uri == estado.actual
                        var menu by remember { mutableStateOf(false) }
                        Row(
                            Modifier.fillMaxWidth().animateItem()
                                .then(if (activa) Modifier.neon(Acento, Tema.esquina) else Modifier)
                                .clip(forma)
                                .background(if (activa) Acento.copy(alpha = 0.10f) else Panel)
                                .border(1.dp, if (activa) Acento else Principal.copy(alpha = 0.2f), forma)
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (activa) {
                                        BarrasMini(estado.sonando)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(cancion.titulo, Modifier.weight(1f, fill = false), color = if (activa) Principal else Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (cancion.uri in recien) {
                                        Spacer(Modifier.width(6.dp))
                                        Insignia("NUEVA", Acento)
                                    }
                                }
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
                                color = if (favorita) Acento else Gris, fontSize = 22.sp
                            )
                            Box {
                                TextButton(onClick = { menu = true }) { Text("⋮", color = Texto, fontSize = 22.sp) }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("▶  Reproducir a continuación") },
                                        onClick = { menu = false; encolar(cancion, true) })
                                    DropdownMenuItem(text = { Text("☰  Añadir a la cola") },
                                        onClick = { menu = false; encolar(cancion, false) })
                                    HorizontalDivider(color = Principal.copy(alpha = 0.2f))
                                    DropdownMenuItem(text = { Text("Añadir a una lista") },
                                        onClick = { menu = false; paraLista = setOf(cancion.uri) })
                                    if (filtro in listas) {
                                        DropdownMenuItem(text = { Text("Sacar de esta lista") },
                                            onClick = { menu = false; sacarDeLista(setOf(cancion.uri)) })
                                    }
                                    DropdownMenuItem(text = { Text("Editar nombre y artista") },
                                        onClick = { menu = false; editando = cancion })
                                    DropdownMenuItem(text = { Text("Elegir carátula") }, onClick = {
                                        menu = false
                                        destinoCaratula = cancion.uri
                                        elegirImagen.launch(arrayOf("image/*"))
                                    })
                                    HorizontalDivider(color = Principal.copy(alpha = 0.2f))
                                    DropdownMenuItem(text = { Text("✦  Analizar calidad") },
                                        onClick = { menu = false; restaurarCon = cancion; restaurar = true })
                                    DropdownMenuItem(text = { Text("Compartir") },
                                        onClick = { menu = false; compartir(cancion) })
                                    HorizontalDivider(color = Principal.copy(alpha = 0.2f))
                                    DropdownMenuItem(text = { Text("Seleccionar varias") },
                                        onClick = { menu = false; marcarSeleccion(cancion.uri) })
                                    DropdownMenuItem(text = { Text("Quitar de Resonancia") },
                                        onClick = { menu = false; quitando = cancion })
                                }
                            }
                        }
                    }
                }

                // ---- Mini reproductor ----
                AnimatedVisibility(
                    visible = actual != null,
                    enter = slideInVertically(tween(300)) { it } + fadeIn(tween(300)),
                    exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(200))
                ) {
                    if (actual != null) {
                        val fraccion = if (estado.duracion > 0) (estado.posicion.toFloat() / estado.duracion).coerceIn(0f, 1f) else 0f
                        Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) {
                            Column(
                                Modifier.fillMaxWidth().neon(Acento, Tema.esquina).clip(forma).background(Panel)
                                    .clickable { vistaInicial = "Disco"; abierto = true }
                            ) {
                                Box(Modifier.fillMaxWidth().height(3.dp).background(Principal.copy(alpha = 0.15f))) {
                                    Box(Modifier.fillMaxWidth(fraccion).fillMaxHeight().background(Acento))
                                }
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Miniatura(biblioteca, actual.uri)
                                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                        Text(actual.titulo, color = Texto, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(actual.artista, color = Gris, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    BotonRedondo(Icono.ANTERIOR, 40.dp) { control?.seekToPrevious() }
                                    Spacer(Modifier.width(6.dp))
                                    BotonRedondo(if (estado.sonando) Icono.PAUSA else Icono.PLAY, 48.dp) {
                                        control?.let { if (it.isPlaying) it.pause() else it.play() }
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    BotonRedondo(Icono.SIGUIENTE, 40.dp) { control?.seekToNext() }
                                }
                            }
                        }
                    }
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
                    Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Tema.estilos.forEachIndexed { i, opcion ->
                        val elegido = Tema.indice == i
                        Row(
                            Modifier.fillMaxWidth()
                                .neon(if (elegido) opcion.acento else opcion.principal.copy(alpha = 0.6f), opcion.esquina, if (elegido) 2.dp else 1.dp)
                                .clip(RoundedCornerShape(opcion.esquina))
                                .background(Brush.linearGradient(listOf(opcion.panel, opcion.fondo)))
                                .clickable { Tema.indice = i; biblioteca.estilo = i; MiWidget.actualizar(context) }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(opcion.nombre, color = opcion.texto, fontFamily = opcion.fuente, fontWeight = FontWeight.Bold)
                                Text(opcion.descripcion, color = opcion.gris, fontFamily = opcion.fuente, fontSize = 12.sp)
                            }
                            Box(Modifier.size(18.dp).background(opcion.principal, CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.size(18.dp).background(opcion.acento, CircleShape))
                            Text(if (elegido) "  ✓" else "     ", color = opcion.acento)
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
        Confirmar("¿Eliminar la lista $filtro?", "Las canciones siguen en Resonancia.", { borrarLista = false }) {
            listas = listas - filtro
            biblioteca.guardarListas(listas)
            filtro = TODAS
            borrarLista = false
        }
    }

    if (quitarVarias) {
        Confirmar("¿Quitar ${seleccion.size} canciones?", "Se quitan de Resonancia. Los archivos siguen en tu celular.",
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
            text = { Text("${cancion.titulo}\n\nSe quita de Resonancia junto con su letra guardada. El archivo sigue en tu celular.") },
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
