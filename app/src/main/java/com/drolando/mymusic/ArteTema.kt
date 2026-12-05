package com.drolando.mymusic

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlin.math.*

private const val COLUMNAS = 24

/** Dibujo animado de cada tema retro, dentro de un marco metálico. Todo se dibuja con código. */
@Composable
fun ArteTema(sonando: Boolean, senal: Senal?, fase: Float, caratula: android.graphics.Bitmap?, alPulsar: () -> Unit) {
    // Segundos de animación; se detiene al pausar.
    var tiempo by remember { mutableStateOf(0f) }
    LaunchedEffect(sonando) {
        var antes = 0L
        while (sonando) withFrameNanos {
            if (antes != 0L) tiempo += (it - antes) / 1e9f
            antes = it
        }
    }
    val arte = Tema.actual.arte

    Box(
        Modifier.aspectRatio(1f).neon(Principal, Tema.esquina, 2.dp).background(Panel)
            .clickable(onClick = alPulsar).padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (caratula != null) {
            Image(caratula.asImageBitmap(), "Carátula", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val niveles = alturas(senal, COLUMNAS, sonando, fase)
                val fuerza = niveles.take(8).average().toFloat()
                drawRect(Negro)
                clipRect {
                    when (arte) {
                        Arte.ANTENA_ROJA -> { rejilla(); estrella(Offset(size.width * 0.82f, size.height * 0.18f), size.width * 0.09f); antena(tiempo, fuerza); barras(niveles, 0.2f) }
                        Arte.ANTENA_AMBAR -> { rejilla(); planeta(tiempo, fuerza); antena(tiempo, fuerza); barras(niveles, 0.2f) }
                        Arte.LLUVIA -> { lluvia(tiempo); barras(niveles, 0.45f) }
                        Arte.SONAR -> sonar(tiempo, niveles)
                        Arte.PAISAJE -> paisaje(tiempo, niveles)
                        Arte.CINTA -> cinta(tiempo, fuerza)
                        Arte.VINILO -> {}
                    }
                }
            }
        }
        // Tornillos del marco
        Canvas(Modifier.fillMaxSize()) {
            val d = 6.dp.toPx()
            listOf(Offset(-d, -d), Offset(size.width + d, -d), Offset(-d, size.height + d), Offset(size.width + d, size.height + d)).forEach {
                drawCircle(Color(0xFF77747A), 4.dp.toPx(), it)
                drawLine(Color(0xFF222226), it - Offset(3.dp.toPx(), 3.dp.toPx()), it + Offset(3.dp.toPx(), 3.dp.toPx()), 1.5.dp.toPx())
            }
        }
    }
}

private fun DrawScope.rejilla() {
    val color = Principal.copy(alpha = 0.10f)
    for (i in 1..9) {
        val p = i / 10f
        drawLine(color, Offset(size.width * p, 0f), Offset(size.width * p, size.height), 1f)
        drawLine(color, Offset(0f, size.height * p), Offset(size.width, size.height * p), 1f)
    }
}

private fun DrawScope.barras(niveles: FloatArray, alto: Float) {
    val ancho = size.width / niveles.size
    niveles.forEachIndexed { i, n ->
        val h = size.height * alto * n
        drawRect(Principal.copy(alpha = 0.75f), Offset(i * ancho + 1f, size.height - h), Size(ancho - 3f, h))
    }
}

private fun DrawScope.estrella(centro: Offset, radio: Float) {
    val camino = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radio else radio * 0.4f
        val a = i * PI.toFloat() / 5 - PI.toFloat() / 2
        val x = centro.x + cos(a) * r
        val y = centro.y + sin(a) * r
        if (i == 0) camino.moveTo(x, y) else camino.lineTo(x, y)
    }
    camino.close()
    drawPath(camino, Principal)
}

/** Antena parabólica sobre una torre, emitiendo señal al ritmo de la música. */
private fun DrawScope.antena(tiempo: Float, fuerza: Float) {
    val w = size.width
    val h = size.height
    val trazo = Stroke(w * 0.012f, cap = StrokeCap.Round)
    val eje = Offset(w * 0.38f, h * 0.46f)
    val radio = w * 0.2f
    // torre
    val pie = h * 0.8f
    drawLine(Principal, eje, Offset(w * 0.26f, pie), trazo.width)
    drawLine(Principal, eje, Offset(w * 0.5f, pie), trazo.width)
    for (i in 1..3) {
        val p = i / 4f
        val y = eje.y + (pie - eje.y) * p
        drawLine(Principal.copy(alpha = 0.7f), Offset(eje.x - w * 0.12f * p, y), Offset(eje.x + w * 0.12f * p, y), trazo.width / 2)
    }
    // plato y receptor
    drawArc(Principal.copy(alpha = 0.18f), 45f, 180f, true, eje - Offset(radio, radio), Size(radio * 2, radio * 2))
    drawArc(Principal, 45f, 180f, false, eje - Offset(radio, radio), Size(radio * 2, radio * 2), style = trazo)
    drawLine(Principal, eje - Offset(radio * 0.7f, radio * 0.7f), eje + Offset(radio * 0.7f, radio * 0.7f), trazo.width)
    val foco = eje + Offset(radio * 0.75f, -radio * 0.75f)
    drawLine(Principal, eje, foco, trazo.width / 2)
    drawCircle(Acento, w * 0.015f + w * 0.02f * fuerza, foco)
    // ondas que salen
    for (i in 0..2) {
        val p = (tiempo * 0.8f + i / 3f) % 1f
        val r = w * (0.05f + 0.35f * p)
        drawArc(Acento.copy(alpha = (1f - p) * (0.4f + 0.6f * fuerza)), -80f, 70f, false,
            foco - Offset(r, r), Size(r * 2, r * 2), style = trazo)
    }
}

private fun DrawScope.planeta(tiempo: Float, fuerza: Float) {
    val centro = Offset(size.width * 0.8f, size.height * 0.2f)
    val r = size.width * 0.1f
    drawCircle(Principal.copy(alpha = 0.25f + 0.3f * fuerza), r, centro)
    drawCircle(Principal, r, centro, style = Stroke(2.dp.toPx()))
    drawOval(Acento, centro - Offset(r * 1.8f, r * 0.45f), Size(r * 3.6f, r * 0.9f), style = Stroke(2.dp.toPx()))
    val a = tiempo * 1.2f
    drawCircle(Texto, 3.dp.toPx(), centro + Offset(cos(a) * r * 1.8f, sin(a) * r * 0.45f))
}

/** Lluvia de caracteres. */
private fun DrawScope.lluvia(tiempo: Float) {
    val letras = "01アイウエオカキクケコサシスセソ<>=+*"
    val celda = size.width / 18
    val filas = (size.height / celda).toInt() + 1
    val pincel = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = celda * 0.9f
        typeface = android.graphics.Typeface.MONOSPACE
    }
    drawIntoCanvas { lienzo ->
        for (columna in 0 until 18) {
            val rapidez = 5f + (columna * 7 % 11)
            val cabeza = ((tiempo * rapidez + columna * 13) % (filas + 12)).toInt()
            for (cola in 0 until 12) {
                val fila = cabeza - cola
                if (fila < 0 || fila >= filas) continue
                val letra = letras[(columna * 31 + fila * 17 + (tiempo * 2).toInt()) % letras.length]
                val color = if (cola == 0) Texto else Principal.copy(alpha = 1f - cola / 12f)
                pincel.color = color.toArgb()
                lienzo.nativeCanvas.drawText(letra.toString(), columna * celda, (fila + 1) * celda, pincel)
            }
        }
    }
}

/** Radar con barrido; los puntos salen de las frecuencias que suenan. */
private fun DrawScope.sonar(tiempo: Float, niveles: FloatArray) {
    val r = size.minDimension * 0.46f
    val linea = Principal.copy(alpha = 0.4f)
    for (i in 1..4) drawCircle(linea, r * i / 4, style = Stroke(1.dp.toPx()))
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4
        drawLine(linea.copy(alpha = 0.2f), center, center + Offset(cos(a), sin(a)) * r, 1.dp.toPx())
    }
    val barrido = (tiempo * 110f) % 360f
    for (i in 0 until 40) {
        drawArc(Principal.copy(alpha = 0.012f * (40 - i)), barrido - (i + 1) * 2f, 2f, true,
            center - Offset(r, r), Size(r * 2, r * 2))
    }
    niveles.forEachIndexed { i, n ->
        val grados = i * 360f / niveles.size
        val a = grados * PI.toFloat() / 180
        val hace = (barrido - grados + 360f) % 360f
        val brillo = (1f - hace / 300f).coerceIn(0.1f, 1f)
        drawCircle(Acento.copy(alpha = brillo), 2.dp.toPx() + 4.dp.toPx() * n, center + Offset(cos(a), sin(a)) * (r * (0.2f + 0.75f * n)))
    }
    drawCircle(Texto, 3.dp.toPx())
}

/** Noche de píxeles: luna, estrellas y montañas que se mueven con la música. */
private fun DrawScope.paisaje(tiempo: Float, niveles: FloatArray) {
    val p = size.width / 48
    for (i in 0 until 40) {
        val brillo = 0.3f + 0.7f * abs(sin(tiempo * 1.5f + i))
        drawRect(Texto.copy(alpha = brillo), Offset((i * 37 % 48) * p, (i * 23 % 26) * p), Size(p * 0.4f, p * 0.4f))
    }
    for (x in -7..7) for (y in -7..7) {
        if (x * x + y * y <= 49) {
            val crater = (x - 2) * (x - 2) + (y + 2) * (y + 2) <= 4 || (x + 3) * (x + 3) + (y - 3) * (y - 3) <= 3
            drawRect(if (crater) Principal.copy(alpha = 0.5f) else Principal, Offset((34 + x) * p, (11 + y) * p), Size(p, p))
        }
    }
    fun monte(base: Float, alto: (Int) -> Float, color: Color) {
        for (c in 0 until 48) {
            val top = ((size.height * (base - alto(c))) / p).toInt() * p
            drawRect(color, Offset(c * p, top), Size(p + 1f, size.height - top))
            drawRect(Acento, Offset(c * p, top), Size(p + 1f, p * 0.5f))
        }
    }
    monte(0.74f, { 0.16f * abs(sin(it * 0.17f)) + 0.12f * niveles[it / 2] }, Principal.copy(alpha = 0.3f))
    monte(0.9f, { 0.1f * abs(sin(it * 0.29f + 2f)) + 0.2f * niveles[(47 - it) / 2] }, Panel)
}

/** Grabadora de cinta con dos carretes y dos vúmetros. */
private fun DrawScope.cinta(tiempo: Float, fuerza: Float) {
    val w = size.width
    val h = size.height
    val r = w * 0.2f
    val centros = listOf(Offset(w * 0.27f, h * 0.3f), Offset(w * 0.73f, h * 0.3f))
    drawLine(Color(0xFF5A4630), Offset(centros[0].x, h * 0.3f + r), Offset(centros[1].x, h * 0.3f + r), 3.dp.toPx())
    centros.forEach { c ->
        drawCircle(Color(0xFF3A2D1E), r, c)
        drawCircle(Principal, r, c, style = Stroke(3.dp.toPx()))
        for (i in 0 until 3) {
            val a = tiempo * 2f + i * 2f * PI.toFloat() / 3
            drawCircle(Negro, r * 0.24f, c + Offset(cos(a), sin(a)) * (r * 0.55f))
        }
        drawCircle(Principal, r * 0.16f, c)
    }
    listOf(w * 0.05f, w * 0.53f).forEachIndexed { n, x ->
        val caja = Size(w * 0.42f, h * 0.3f)
        val y = h * 0.62f
        drawRect(Color(0xFFEFE0B6), Offset(x, y), caja)
        drawRect(Principal, Offset(x, y), caja, style = Stroke(3.dp.toPx()))
        val eje = Offset(x + caja.width / 2, y + caja.height * 0.9f)
        val largo = caja.height * 0.7f
        for (i in 0..8) {
            val a = (-140f + i * 12.5f) * PI.toFloat() / 180
            val d = Offset(cos(a), sin(a))
            drawLine(if (i > 6) Color(0xFFB3261E) else Color(0xFF4A3B28), eje + d * largo, eje + d * (largo * 1.12f), 2.dp.toPx())
        }
        val vaiven = if (n == 0) sin(tiempo * 9f) else sin(tiempo * 11f + 1f)
        val nivel = (fuerza * (0.9f + 0.1f * vaiven)).coerceIn(0f, 1f)
        val a = (-140f + 100f * nivel) * PI.toFloat() / 180
        drawLine(Color(0xFF1A1208), eje, eje + Offset(cos(a), sin(a)) * largo, 2.dp.toPx())
        drawCircle(Color(0xFF1A1208), 4.dp.toPx(), eje)
    }
}
