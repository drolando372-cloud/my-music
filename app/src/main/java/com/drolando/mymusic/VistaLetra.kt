package com.drolando.mymusic

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.session.MediaController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun VistaLetra(control: MediaController?, cancion: Cancion, estado: Estado) {
    // key: al cambiar de canción se descarta cualquier edición a medias.
    key(cancion.uri) { Letra(control, cancion, estado) }
}

@Composable
private fun Letra(control: MediaController?, cancion: Cancion, estado: Estado) {
    val context = LocalContext.current
    var texto by remember { mutableStateOf<String?>(null) }
    var borrador by remember { mutableStateOf<String?>(null) }
    var marcadas by remember { mutableStateOf<List<Linea>?>(null) } // no nulo = sincronizando

    LaunchedEffect(Unit) {
        texto = withContext(Dispatchers.IO) { Letras.cargar(context, cancion.uri) }
    }
    val lineas = remember(texto) { Letras.interpretar(texto ?: "") }
    val frases = lineas.map { it.texto }.filter { it.isNotBlank() }
    val sincronizada = lineas.any { it.ms != null }

    fun guardar(nuevo: String) {
        Letras.guardar(context, cancion.uri, nuevo)
        texto = nuevo
    }

    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val leido = Letras.leerArchivo(context, uri)
            if (leido.isNullOrBlank()) {
                Toast.makeText(context, "Ese archivo no tiene una letra legible", Toast.LENGTH_LONG).show()
            } else guardar(leido)
        }
    }

    val enCurso = marcadas
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (enCurso != null) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Toca MARCAR cuando empiece:", color = Color.Gray)
                Spacer(Modifier.height(12.dp))
                Text(frases.getOrElse(enCurso.size) { "" }, color = Texto, fontSize = 22.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(frases.getOrElse(enCurso.size + 1) { "(fin)" }, color = Color.Gray, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = {
                    control?.let { c ->
                        val nuevas = enCurso + Linea(c.currentPosition, frases[enCurso.size])
                        if (nuevas.size >= frases.size) {
                            guardar(Letras.aLrc(nuevas))
                            marcadas = null
                        } else marcadas = nuevas
                    }
                }) { Text("MARCAR", fontSize = 20.sp) }
            }
            Row {
                BotonTexto("Deshacer última") { marcadas = enCurso.dropLast(1) }
                BotonTexto("Cancelar", true) { marcadas = null }
            }
        } else {
            val lista = rememberLazyListState()
            val activa = if (sincronizada) lineas.indexOfLast { (it.ms ?: 0L) <= estado.posicion } else -1
            LaunchedEffect(activa) {
                if (activa >= 0) lista.animateScrollToItem((activa - 2).coerceAtLeast(0))
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = lista) {
                if (texto != null && frases.isEmpty()) {
                    item {
                        Text("Esta canción aún no tiene letra.\nCarga un archivo .lrc o pega el texto.",
                            Modifier.fillMaxWidth().padding(top = 32.dp), color = Color.Gray, textAlign = TextAlign.Center)
                    }
                }
                itemsIndexed(lineas) { i, linea ->
                    val es = i == activa
                    Text(
                        linea.texto,
                        Modifier.fillMaxWidth()
                            .clickable(enabled = linea.ms != null) { linea.ms?.let { control?.seekTo(it) } }
                            .padding(vertical = 6.dp),
                        style = TextStyle(
                            color = if (es) Principal else if (sincronizada) Color.Gray else Color.White,
                            fontSize = if (es) 23.sp else 17.sp,
                            textAlign = TextAlign.Center,
                            shadow = if (es) Shadow(color = Acento, blurRadius = 24f) else null
                        )
                    )
                }
            }
            Row {
                BotonTexto("Cargar .lrc") { abrir.launch(arrayOf("*/*")) }
                BotonTexto("Pegar / editar") { borrador = texto ?: "" }
                if (frases.isNotEmpty()) {
                    BotonTexto("Sincronizar") {
                        control?.let { it.seekTo(0L); it.play(); marcadas = emptyList() }
                    }
                }
            }
        }
    }

    borrador?.let { actual ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Letra") },
            text = {
                OutlinedTextField(actual, { borrador = it }, Modifier.fillMaxWidth().height(280.dp),
                    placeholder = { Text("Pega o escribe aquí, una frase por línea") })
            },
            confirmButton = { BotonTexto("Guardar") { guardar(actual); borrador = null } },
            dismissButton = { BotonTexto("Cancelar") { borrador = null } }
        )
    }
}
