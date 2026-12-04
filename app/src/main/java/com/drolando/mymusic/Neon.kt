package com.drolando.mymusic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val Negro = Color(0xFF000000)
val Panel = Color(0xFF111111)
val Dorado = Color(0xFFFFD700)
val Rojo = Color(0xFFFF1744)

enum class Icono(val nombre: String) {
    PLAY("Reproducir"), PAUSA("Pausa"), ANTERIOR("Anterior"), SIGUIENTE("Siguiente")
}

@Composable
fun BotonRedondo(icono: Icono, tamano: Dp = 60.dp, alPulsar: () -> Unit) {
    Box(
        Modifier.size(tamano).clip(CircleShape).background(Panel).border(2.dp, Rojo, CircleShape)
            .clickable(onClick = alPulsar).semantics { contentDescription = icono.nombre },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(tamano * 0.38f)) {
            val a = size.width
            val h = size.height
            fun triangulo(desde: Float, hasta: Float) = drawPath(
                Path().apply { moveTo(desde, 0f); lineTo(hasta, h / 2); lineTo(desde, h); close() }, Dorado
            )
            fun barra(x: Float, ancho: Float) = drawRect(Dorado, Offset(x, 0f), Size(ancho, h))
            when (icono) {
                Icono.PLAY -> triangulo(a * 0.12f, a)
                Icono.PAUSA -> { barra(a * 0.12f, a * 0.28f); barra(a * 0.6f, a * 0.28f) }
                Icono.SIGUIENTE -> { triangulo(0f, a * 0.8f); barra(a * 0.82f, a * 0.18f) }
                Icono.ANTERIOR -> { triangulo(a, a * 0.2f); barra(0f, a * 0.18f) }
            }
        }
    }
}

@Composable
fun BotonTexto(texto: String, marcado: Boolean = false, alPulsar: () -> Unit) {
    TextButton(onClick = alPulsar) { Text(texto, color = if (marcado) Rojo else Dorado) }
}
