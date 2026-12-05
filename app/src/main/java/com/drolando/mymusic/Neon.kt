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

/** Dibujo principal del reproductor en cada tema. */
enum class Arte { VINILO, ANTENA_ROJA, LLUVIA, SONAR, PAISAJE, ANTENA_AMBAR, CINTA }

data class Estilo(
    val nombre: String,
    val principal: Color,
    val acento: Color,
    val arte: Arte = Arte.VINILO,
    val fondo: Color = Color(0xFF07070A),
    val panel: Color = Color(0xFF121217),
    val texto: Color = Color(0xFFF5F2EA),
    val gris: Color = Color(0xFF9A97A0)
) {
    val retro get() = arte != Arte.VINILO
}

object Tema {
    // El orden no se cambia: la app guarda el número del estilo elegido.
    val estilos = listOf(
        Estilo("Oro y rubí", Color(0xFFFFC65C), Color(0xFFFF2D55)),
        Estilo("Rojo neón", Color(0xFFFF1F4B), Color(0xFFFF6A3D)),
        Estilo("Cian y magenta", Color(0xFF21E6FF), Color(0xFFFF2BD6)),
        Estilo("Terminal soviética", Color(0xFFFF3B30), Color(0xFFFF6A4D), Arte.ANTENA_ROJA,
            Color(0xFF0D0404), Color(0xFF1A0807), Color(0xFFFFD9D2), Color(0xFFB58078)),
        Estilo("Matrix digital", Color(0xFF39FF5A), Color(0xFF9DFF3A), Arte.LLUVIA,
            Color(0xFF020A03), Color(0xFF07150A), Color(0xFFD5FFDB), Color(0xFF6FA978)),
        Estilo("Radar naval", Color(0xFF28E0F0), Color(0xFF5CF2FF), Arte.SONAR,
            Color(0xFF02090C), Color(0xFF07161B), Color(0xFFD8FBFF), Color(0xFF6FA3AD)),
        Estilo("Industrial CRT", Color(0xFF2EA8FF), Color(0xFF54D2FF), Arte.PAISAJE,
            Color(0xFF03070F), Color(0xFF0A1322), Color(0xFFDCEEFF), Color(0xFF7394B5)),
        Estilo("Comando ámbar", Color(0xFFFFA51E), Color(0xFFFFC24D), Arte.ANTENA_AMBAR,
            Color(0xFF0C0701), Color(0xFF191005), Color(0xFFFFE9C2), Color(0xFFB08E5A)),
        Estilo("Analógico vintage", Color(0xFFE6CF9A), Color(0xFFD9A45B), Arte.CINTA,
            Color(0xFF100D08), Color(0xFF1D1810), Color(0xFFF6ECD2), Color(0xFFA89A7C))
    )
    var indice by mutableStateOf(0)
    val actual get() = estilos[indice]
    val esquina: Dp get() = if (actual.retro) 5.dp else 14.dp
}

val Principal: Color get() = Tema.actual.principal
val Acento: Color get() = Tema.actual.acento
val Negro: Color get() = Tema.actual.fondo
val Panel: Color get() = Tema.actual.panel
val Texto: Color get() = Tema.actual.texto
val Gris: Color get() = Tema.actual.gris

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
    if (Tema.actual.retro) {
        // líneas de pantalla antigua
        val paso = 4.dp.toPx()
        var y = 0f
        while (y < size.height) {
            drawLine(Principal.copy(alpha = 0.045f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            y += paso
        }
    }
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
