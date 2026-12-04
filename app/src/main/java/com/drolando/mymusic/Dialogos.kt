package com.drolando.mymusic

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DialogoTemporizador(alCerrar: () -> Unit) {
    val estado = when {
        Temporizador.alTerminarCancion -> "Se pausará al terminar la canción."
        Temporizador.fin > 0L -> "Faltan unos ${Temporizador.restanteMinutos()} min."
        else -> "Pausar la música después de:"
    }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Temporizador para dormir") },
        text = {
            Column {
                Text(estado, color = Texto)
                listOf(15, 30, 60).forEach { n ->
                    BotonTexto("$n minutos") { Temporizador.minutos(n); alCerrar() }
                }
                BotonTexto("Al terminar la canción") { Temporizador.finDeCancion(); alCerrar() }
                if (Temporizador.activo) BotonTexto("Desactivar", true) { Temporizador.cancelar(); alCerrar() }
            }
        },
        confirmButton = { BotonTexto("Cerrar", alPulsar = alCerrar) }
    )
}

/** Elegir una lista existente o escribir el nombre de una nueva. */
@Composable
fun DialogoLista(existentes: List<String>, alCerrar: () -> Unit, alElegir: (String) -> Unit) {
    var nombre by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text("Lista de reproducción") },
        text = {
            Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                existentes.forEach { BotonTexto(it) { alElegir(it) } }
                OutlinedTextField(nombre, { nombre = it.take(30) }, label = { Text("Nueva lista") }, singleLine = true)
            }
        },
        confirmButton = {
            BotonTexto("Crear") { if (nombre.isNotBlank()) alElegir(nombre.trim()) }
        },
        dismissButton = { BotonTexto("Cancelar", alPulsar = alCerrar) }
    )
}

@Composable
fun Confirmar(titulo: String, detalle: String, alCerrar: () -> Unit, alAceptar: () -> Unit) {
    AlertDialog(
        onDismissRequest = alCerrar,
        title = { Text(titulo) },
        text = { Text(detalle) },
        confirmButton = { BotonTexto("Sí", true, alAceptar) },
        dismissButton = { BotonTexto("Cancelar", alPulsar = alCerrar) }
    )
}
