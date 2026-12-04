package com.drolando.mymusic

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun VistaEcualizador() {
    if (!Efectos.disponible) {
        Text("Este celular no permite usar el ecualizador.", color = Color.Gray)
        return
    }
    var cambios by remember { mutableStateOf(0) } // fuerza a releer los valores
    val activo = remember(cambios) { Efectos.activo }
    val niveles = remember(cambios) { List(Efectos.bandas()) { Efectos.nivel(it) } }
    val bajos = remember(cambios) { Efectos.fuerzaBajos }
    val colores = SliderDefaults.colors(thumbColor = Acento, activeTrackColor = Principal)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ecualizador", Modifier.weight(1f), color = Texto, fontSize = 18.sp)
            Switch(activo, { Efectos.activar(it); cambios++ })
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            Efectos.ajustes.keys.forEach { nombre ->
                BotonTexto(nombre) { Efectos.aplicar(nombre); cambios++ }
            }
        }
        niveles.forEachIndexed { i, nivel ->
            val hz = Efectos.frecuencia(i)
            val nombre = if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz"
            Text("$nombre   %+.1f dB".format(nivel / 100f), color = Color.Gray, fontSize = 12.sp)
            Slider(
                value = nivel.toFloat(),
                onValueChange = { Efectos.ponerNivel(i, it.toInt()); cambios++ },
                valueRange = Efectos.minimo().toFloat()..Efectos.maximo().toFloat(),
                enabled = activo, colors = colores, modifier = Modifier.height(36.dp)
            )
        }
        if (Efectos.hayBajos) {
            Spacer(Modifier.height(8.dp))
            Text("Refuerzo de bajos: ${bajos / 10}%", color = Texto)
            Slider(
                value = bajos.toFloat(),
                onValueChange = { Efectos.ponerBajos(it.toInt()); cambios++ },
                valueRange = 0f..1000f, enabled = activo, colors = colores
            )
        }
    }
}
