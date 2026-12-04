package com.drolando.mymusic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class Estilo(val nombre: String, val principal: Color, val acento: Color)

object Tema {
    val estilos = listOf(
        Estilo("Oro y rubí", Color(0xFFFFC65C), Color(0xFFFF2D55)),
        Estilo("Rojo neón", Color(0xFFFF1F4B), Color(0xFFFF6A3D)),
        Estilo("Cian y magenta", Color(0xFF21E6FF), Color(0xFFFF2BD6))
    )
    var indice by mutableStateOf(0)
}

val Principal: Color get() = Tema.estilos[Tema.indice].principal
val Acento: Color get() = Tema.estilos[Tema.indice].acento
val Negro = Color(0xFF07070A)
val Panel = Color(0xFF121217)
val Texto = Color(0xFFF5F2EA)
val Gris = Color(0xFF9A97A0)

/** Borde con halo de luz (el halo se ve desde Android 9). */
fun Modifier.neon(color: Color, esquina: Dp, grosor: Dp = 1.5.dp): Modifier = drawBehind {
    val pincel = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = grosor.toPx()
        this.color = color.toArgb()
        setShadowLayer(10.dp.toPx(), 0f, 0f, color.toArgb())
    }
    val radio = minOf(esquina.toPx(), size.minDimension / 2)
    drawIntoCanvas { it.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radio, radio, pincel) }
}

fun Modifier.fondoNeon(): Modifier = drawBehind {
    drawRect(Negro)
    val centro = Offset(size.width / 2, size.height * 0.3f)
    drawRect(Brush.radialGradient(listOf(Acento.copy(alpha = 0.16f), Color.Transparent), centro, size.width))
}

@Composable
fun BarraNeon(valor: Float, alCambiar: (Float) -> Unit, alSoltar: () -> Unit) {
    val cambiar by rememberUpdatedState(alCambiar)
    val soltar by rememberUpdatedState(alSoltar)
    Canvas(
        Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 8.dp)
            .pointerInput(Unit) {
                detectTapGestures { cambiar((it.x / size.width).coerceIn(0f, 1f)); soltar() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { soltar() }, onDragCancel = { soltar() }) { toque, _ ->
                    cambiar((toque.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val y = size.height / 2
        val x = size.width * valor
        fun linea(hasta: Float, color: Color, ancho: Float) =
            drawLine(color, Offset(0f, y), Offset(hasta, y), ancho, StrokeCap.Round)
        linea(size.width, Color(0xFF2A2A30), 4.dp.toPx())
        linea(x, Principal.copy(alpha = 0.15f), 14.dp.toPx())
        linea(x, Principal.copy(alpha = 0.35f), 8.dp.toPx())
        linea(x, Principal, 4.dp.toPx())
        drawCircle(Principal.copy(alpha = 0.3f), 13.dp.toPx(), Offset(x, y))
        drawCircle(Principal, 7.dp.toPx(), Offset(x, y))
    }
}

enum class Icono(val nombre: String) {
    PLAY("Reproducir"), PAUSA("Pausa"), ANTERIOR("Anterior"), SIGUIENTE("Siguiente")
}

@Composable
fun BotonRedondo(icono: Icono, tamano: Dp = 60.dp, alPulsar: () -> Unit) {
    Box(
        Modifier.size(tamano).neon(Acento, tamano / 2, 2.dp).clip(CircleShape).background(Panel)
            .clickable(onClick = alPulsar).semantics { contentDescription = icono.nombre },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(tamano * 0.38f)) {
            val a = size.width
            val h = size.height
            fun triangulo(desde: Float, hasta: Float) = drawPath(
                Path().apply { moveTo(desde, 0f); lineTo(hasta, h / 2); lineTo(desde, h); close() }, Texto
            )
            fun barra(x: Float, ancho: Float) = drawRect(Texto, Offset(x, 0f), Size(ancho, h))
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
    TextButton(onClick = alPulsar) { Text(texto, color = if (marcado) Acento else Principal) }
}
