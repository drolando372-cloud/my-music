package com.drolando.mymusic

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

/** Dibujo principal del reproductor en cada tema. */
enum class Arte { VINILO, ANTENA_ROJA, LLUVIA, SONAR, PAISAJE, ANTENA_AMBAR, CINTA, ONDAS, ATARDECER, ESPECTRO }

data class Estilo(
    val nombre: String,
    val principal: Color,
    val acento: Color,
    val arte: Arte = Arte.VINILO,
    val fondo: Color = Color(0xFF07070A),
    val panel: Color = Color(0xFF121217),
    val texto: Color = Color(0xFFF5F2EA),
    val gris: Color = Color(0xFF9A97A0),
    val esquina: Dp = 8.dp,
    val fuente: FontFamily = FontFamily.Monospace,
    val etiqueta: String = "",
    val descripcion: String = ""
) {
    val retro get() = arte != Arte.VINILO
}

object Tema {
    // Versión 6: se quitaron los tres primeros estilos (neón). Biblioteca migra el número guardado.
    val estilos = listOf(
        Estilo("Terminal soviética", Color(0xFFFF3B30), Color(0xFFFF6A4D), Arte.ANTENA_ROJA,
            Color(0xFF0D0404), Color(0xFF1A0807), Color(0xFFFFD9D2), Color(0xFFB58078),
            esquina = 3.dp, etiqueta = "SOVIÉTICA", descripcion = "Antena roja que emite ondas con la música"),
        Estilo("Matrix digital", Color(0xFF39FF5A), Color(0xFF9DFF3A), Arte.LLUVIA,
            Color(0xFF020A03), Color(0xFF07150A), Color(0xFFD5FFDB), Color(0xFF6FA978),
            esquina = 2.dp, etiqueta = "MATRIX", descripcion = "Lluvia de código que late con el ritmo"),
        Estilo("Radar naval", Color(0xFF28E0F0), Color(0xFF5CF2FF), Arte.SONAR,
            Color(0xFF02090C), Color(0xFF07161B), Color(0xFFD8FBFF), Color(0xFF6FA3AD),
            esquina = 14.dp, etiqueta = "NAVAL", descripcion = "Radar con barrido, ecos y ondas de sonar"),
        Estilo("Industrial CRT", Color(0xFF2EA8FF), Color(0xFF54D2FF), Arte.PAISAJE,
            Color(0xFF03070F), Color(0xFF0A1322), Color(0xFFDCEEFF), Color(0xFF7394B5),
            esquina = 6.dp, etiqueta = "CRT", descripcion = "Paisaje de píxeles con montañas que se mueven"),
        Estilo("Comando ámbar", Color(0xFFFFA51E), Color(0xFFFFC24D), Arte.ANTENA_AMBAR,
            Color(0xFF0C0701), Color(0xFF191005), Color(0xFFFFE9C2), Color(0xFFB08E5A),
            esquina = 10.dp, etiqueta = "ÁMBAR", descripcion = "Planeta, satélite y telemetría"),
        Estilo("Analógico vintage", Color(0xFFE6CF9A), Color(0xFFD9A45B), Arte.CINTA,
            Color(0xFF100D08), Color(0xFF1D1810), Color(0xFFF6ECD2), Color(0xFFA89A7C),
            esquina = 16.dp, fuente = FontFamily.Serif, etiqueta = "VINTAGE",
            descripcion = "Casete con carretes, vúmetros y contador"),
        Estilo("Aurora boreal", Color(0xFF5CFFC8), Color(0xFFB07CFF), Arte.ONDAS,
            Color(0xFF030A12), Color(0xFF0A1622), Color(0xFFE6FFF6), Color(0xFF7FA8A0),
            esquina = 20.dp, fuente = FontFamily.SansSerif, etiqueta = "AURORA",
            descripcion = "Cintas de luz que ondulan con los graves"),
        Estilo("Sintetizador 80s", Color(0xFFFF4FD8), Color(0xFFFFB13B), Arte.ATARDECER,
            Color(0xFF0B0418), Color(0xFF150A2B), Color(0xFFFFE6FA), Color(0xFFA98BB8),
            esquina = 12.dp, etiqueta = "SYNTH",
            descripcion = "Sol retro y horizonte de rejilla en movimiento"),
        Estilo("Espectro mono", Color(0xFFF2F2F2), Color(0xFF9AA0A6), Arte.ESPECTRO,
            Color(0xFF050505), Color(0xFF101010), Color(0xFFFFFFFF), Color(0xFF8A8A8A),
            esquina = 6.dp, fuente = FontFamily.SansSerif, etiqueta = "MONO",
            descripcion = "Minimalista: barras espejo con picos que caen")
    )
    var indice by mutableStateOf(0)
    val actual get() = estilos[indice.coerceIn(0, estilos.lastIndex)]
    val esquina: Dp get() = actual.esquina

    /** Segundos de animación ambiental; avanza mientras la app está a la vista. */
    var tiempo by mutableFloatStateOf(0f)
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

/** Fondo de pantalla con vida propia: brillo que respira y efecto según el tema. */
fun Modifier.fondoNeon(): Modifier = drawBehind {
    val t = Tema.tiempo
    val estilo = Tema.actual
    drawRect(estilo.fondo)
    val respiro = 0.14f + 0.05f * sin(t * 0.9f)
    drawRect(
        Brush.radialGradient(
            listOf(estilo.acento.copy(alpha = respiro), Color.Transparent),
            Offset(size.width / 2, size.height * 0.28f), size.width * 1.1f
        )
    )
    // líneas de pantalla antigua
    val paso = 4.dp.toPx()
    var y = 0f
    while (y < size.height) {
        drawLine(estilo.principal.copy(alpha = 0.04f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        y += paso
    }
    if (estilo.arte == Arte.CINTA) {
        // viñeta cálida y motas de polvo que parpadean
        drawRect(
            Brush.radialGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                Offset(size.width / 2, size.height / 2), maxOf(size.width, size.height) * 0.78f
            )
        )
        val salto = (t * 4).toInt()
        for (i in 0 until 16) {
            val a = ((i * 7919 + salto * 104729) % 1000) / 1000f
            val b = ((i * 3571 + salto * 6151) % 1000) / 1000f
            drawCircle(estilo.texto.copy(alpha = 0.10f), 1.2.dp.toPx(), Offset(a * size.width, b * size.height))
        }
    } else {
        // banda de refresco que baja despacio por la pantalla
        val alto = 150.dp.toPx()
        val centroY = (t * 70.dp.toPx()) % (size.height + alto * 2) - alto
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, estilo.principal.copy(alpha = 0.055f), Color.Transparent),
                centroY - alto / 2, centroY + alto / 2
            ),
            Offset(0f, centroY - alto / 2), Size(size.width, alto)
        )
    }
}

/** Toque con rebote: el elemento se encoge un poco al pulsarlo. */
fun Modifier.pulsar(alPulsar: () -> Unit): Modifier = composed {
    val fuente = remember { MutableInteractionSource() }
    val apretado by fuente.collectIsPressedAsState()
    val escala by animateFloatAsState(
        if (apretado) 0.93f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "escala"
    )
    this.graphicsLayer { scaleX = escala; scaleY = escala }
        .clickable(interactionSource = fuente, indication = null, onClick = alPulsar)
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
        Modifier.size(tamano).pulsar(alPulsar).neon(Acento, tamano / 2, 2.dp).clip(CircleShape)
            .background(Brush.radialGradient(listOf(lerp(Panel, Acento, 0.18f), Panel)))
            .semantics { contentDescription = icono.nombre },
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

// ---------------- Componentes comunes de la interfaz ----------------

/** Botón en forma de pastilla; el marcado se rellena con el color de acento. */
@Composable
fun Chip(texto: String, marcado: Boolean = false, modifier: Modifier = Modifier, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(Tema.esquina)
    Box(
        modifier.pulsar(alPulsar).clip(forma)
            .background(if (marcado) Acento.copy(alpha = 0.16f) else Color.Transparent)
            .border(1.dp, if (marcado) Acento else Principal.copy(alpha = 0.28f), forma)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(texto, color = if (marcado) Texto else Principal, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
fun BotonTexto(texto: String, marcado: Boolean = false, alPulsar: () -> Unit) =
    Chip(texto, marcado, Modifier.padding(horizontal = 3.dp, vertical = 2.dp), alPulsar)

/** Botón principal: relleno sólido con el color del tema. */
@Composable
fun BotonAccion(texto: String, modifier: Modifier = Modifier, activo: Boolean = true, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(Tema.esquina)
    Box(
        modifier.pulsar { if (activo) alPulsar() }.clip(forma)
            .background(if (activo) Principal else Gris.copy(alpha = 0.25f))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(texto, color = Negro, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** Tarjeta estándar: mismo fondo, borde y esquinas en todas las pantallas. */
@Composable
fun Tarjeta(modifier: Modifier = Modifier, resaltada: Boolean = false, contenido: @Composable ColumnScope.() -> Unit) {
    val forma = RoundedCornerShape(Tema.esquina)
    Column(
        modifier.fillMaxWidth().clip(forma)
            .background(Brush.verticalGradient(listOf(Panel, lerp(Panel, Negro, 0.4f))))
            .border(1.dp, if (resaltada) Acento else Principal.copy(alpha = 0.3f), forma)
            .padding(14.dp),
        content = contenido
    )
}

/** Etiqueta pequeña de color, por ejemplo la calidad de un archivo. */
@Composable
fun Insignia(texto: String, color: Color) {
    val forma = RoundedCornerShape(6.dp)
    Text(
        texto, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1,
        modifier = Modifier.clip(forma).background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.6f), forma).padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

/** Tres barritas que bailan junto a la canción que suena. */
@Composable
fun BarrasMini(sonando: Boolean, modifier: Modifier = Modifier.size(width = 18.dp, height = 16.dp)) {
    val t by rememberInfiniteTransition(label = "mini").animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "m"
    )
    Canvas(modifier) {
        val ancho = size.width / 5f
        for (i in 0 until 3) {
            val n = if (sonando) 0.3f + 0.7f * abs(sin(t + i * 1.7f)) else 0.2f
            val h = size.height * n
            drawRect(Acento, Offset(i * 2 * ancho, size.height - h), Size(ancho, h))
        }
    }
}
