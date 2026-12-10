package com.drolando.mymusic

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun hace(ms: Long): String {
    val s = (System.currentTimeMillis() - ms) / 1000
    return when {
        s < 60 -> "hace un momento"
        s < 3600 -> "hace ${s / 60} min"
        s < 86400 -> "hace ${s / 3600} h"
        else -> "hace ${s / 86400} días"
    }
}

@Composable
fun PantallaAjustes(
    activo: Boolean, faltaPermiso: Boolean, zona: Int, buscando: Boolean, ocultas: Int, ultima: Long,
    alActivar: () -> Unit, alDesactivar: () -> Unit, alZona: (Int) -> Unit, alBuscar: () -> Unit,
    alMostrarOcultas: () -> Unit, alEstilo: () -> Unit, alTemporizador: () -> Unit,
    alRestore: () -> Unit, alLaboratorio: () -> Unit, alCerrar: () -> Unit
) {
    BackHandler { alCerrar() }
    Column(Modifier.fillMaxSize().fondoNeon().safeDrawingPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("‹") { alCerrar() }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Ajustes", color = Texto, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Todo se guarda en tu teléfono", color = Gris, fontSize = 12.sp)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Marco("Biblioteca automática") {
                Interruptor("Agregar canciones solas", activo) { if (it) alActivar() else alDesactivar() }
                Text(
                    "Lo que descargues o copies al teléfono aparece aquí sin hacer nada. Se revisa al abrir la app y mientras la usas.",
                    color = Gris, fontSize = 12.sp
                )
                if (faltaPermiso) {
                    Text("⚠ Falta el permiso de audio.", color = Color(0xFFFFC247), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                    Spacer(Modifier.height(6.dp))
                    BotonAccion("Dar permiso") { alActivar() }
                }
                if (activo) {
                    Text("Dónde buscar", color = Texto, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip("Música y Descargas", zona == 0) { alZona(0) }
                        Chip("Todo el audio", zona == 1) { alZona(1) }
                    }
                    Text(
                        if (zona == 0) "Carpetas Música y Descargas: lo más ordenado."
                        else "Todo el audio de más de 30 segundos, sin tonos ni notas de voz.",
                        color = Gris, fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    BotonAccion(if (buscando) "Buscando…" else "Buscar ahora", activo = !buscando) { alBuscar() }
                    Text(
                        if (ultima > 0) "Última búsqueda: ${hace(ultima)}" else "Todavía no se ha buscado.",
                        color = Gris, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                    if (ocultas > 0) {
                        Text(
                            "$ocultas ${if (ocultas == 1) "canción que quitaste no vuelve" else "canciones que quitaste no vuelven"} a entrar solas.",
                            color = Gris, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp)
                        )
                        Chip("Volver a permitirlas") { alMostrarOcultas() }
                    }
                }
            }
            Marco("Apariencia") {
                Chip("🎨 Estilo: ${Tema.actual.nombre}") { alEstilo() }
            }
            Marco("Herramientas") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("⏾ Temporizador") { alTemporizador() }
                    Chip("⚗ Laboratorio") { alLaboratorio() }
                    Chip("✦ Audio Restore", true) { alRestore() }
                }
            }
            Marco("Acerca de") {
                Text("Resonancia 0.9", color = Texto, fontWeight = FontWeight.Bold)
                Text("Sin anuncios y sin internet. Tus canciones nunca salen de tu teléfono.", color = Gris, fontSize = 12.sp)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
