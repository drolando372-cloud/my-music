package com.drolando.mymusic

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlin.math.*

private const val COLUMNAS = 24

/** Dibujo animado de cada tema, dentro de un marco metálico. Todo se dibuja con código. */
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
    // Respiración lenta que sigue aunque la música esté en pausa.
    val reposo by rememberInfiniteTransition(label = "reposo").animateFloat(
        0f, 6.2832f, infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Restart), label = "r"
    )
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
                        Arte.ANTENA_ROJA -> {
                            rejilla(); estrella(Offset(size.width * 0.82f, size.height * 0.18f), size.width * 0.09f, fuerza, tiempo, reposo)
                            antena(tiempo, fuerza); barras(niveles, 0.2f)
                            texto("SEÑAL ${(35 + fuerza * 64).toInt()}%", size.width * 0.04f, size.height * 0.08f, size.width * 0.045f, Principal)
                            barrido(tiempo, Principal)
                        }
                        Arte.ANTENA_AMBAR -> {
                            rejilla(); planeta(tiempo, fuerza, reposo); antena(tiempo, fuerza); barras(niveles, 0.2f)
                            texto("ALT ${400 + (fuerza * 14).toInt()} KM", size.width * 0.04f, size.height * 0.08f, size.width * 0.045f, Principal)
                            texto("VEL %.2f".format(7.5f + 0.25f * sin(tiempo)), size.width * 0.04f, size.height * 0.14f, size.width * 0.04f, Gris)
                            barrido(tiempo, Principal)
                        }
                        Arte.LLUVIA -> { lluvia(tiempo, fuerza); barras(niveles, 0.45f) }
                        Arte.SONAR -> sonar(tiempo, niveles, fuerza, reposo)
                        Arte.PAISAJE -> { paisaje(tiempo, niveles, fuerza); barrido(tiempo, Principal) }
                        Arte.CINTA -> cinta(tiempo, fuerza, reposo)
                        Arte.ONDAS -> ondas(tiempo, niveles, fuerza, reposo)
                        Arte.ATARDECER -> atardecer(tiempo, fuerza, reposo)
                        Arte.ESPECTRO -> espectro(niveles, reposo)
                        Arte.VINILO -> {}
                    }
                }
                // reflejo de cristal sobre el dibujo
                drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent),
                    Offset.Zero, Offset(size.width * 0.6f, size.height * 0.6f)))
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

private fun DrawScope.texto(t: String, x: Float, y: Float, tam: Float, color: Color) {
    val pincel = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = tam
        this.color = color.toArgb()
        typeface = android.graphics.Typeface.MONOSPACE
    }
    drawIntoCanvas { it.nativeCanvas.drawText(t, x, y, pincel) }
}

/** Línea de refresco que baja por la pantalla, como en un monitor antiguo. */
private fun DrawScope.barrido(tiempo: Float, color: Color) {
    val alto = size.height * 0.22f
    val y = ((tiempo * 0.35f) % 1.3f) * (size.height + alto) - alto
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.09f), Color.Transparent), y, y + alto),
        Offset(0f, y), Size(size.width, alto)
    )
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
        drawRect(Acento, Offset(i * ancho + 1f, size.height - h), Size(ancho - 3f, 2f))
    }
}

/** Estrella que gira despacio y late con los graves. */
private fun DrawScope.estrella(centro: Offset, radioBase: Float, fuerza: Float, tiempo: Float, reposo: Float) {
    val radio = radioBase * (1f + 0.18f * fuerza + 0.04f * sin(reposo * 3f))
    rotate(tiempo * 14f, centro) {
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
    drawCircle(Principal.copy(alpha = 0.12f + 0.2f * fuerza), radio * 1.7f, centro)
}

/** Antena parabólica que se balancea suave y emite señal al ritmo de la música. */
private fun DrawScope.antena(tiempo: Float, fuerza: Float) {
    val w = size.width
    val h = size.height
    val trazo = Stroke(w * 0.012f, cap = StrokeCap.Round)
    val eje = Offset(w * 0.38f, h * 0.46f)
    val radio = w * 0.2f
    val pie = h * 0.8f
    // torre
    drawLine(Principal, eje, Offset(w * 0.26f, pie), trazo.width)
    drawLine(Principal, eje, Offset(w * 0.5f, pie), trazo.width)
    for (i in 1..3) {
        val p = i / 4f
        val y = eje.y + (pie - eje.y) * p
        drawLine(Principal.copy(alpha = 0.7f), Offset(eje.x - w * 0.12f * p, y), Offset(eje.x + w * 0.12f * p, y), trazo.width / 2)
    }
    // plato, receptor y ondas, con balanceo
    rotate(7f * sin(tiempo * 0.7f), eje) {
        drawArc(Principal.copy(alpha = 0.18f), 45f, 180f, true, eje - Offset(radio, radio), Size(radio * 2, radio * 2))
        drawArc(Principal, 45f, 180f, false, eje - Offset(radio, radio), Size(radio * 2, radio * 2), style = trazo)
        drawLine(Principal, eje - Offset(radio * 0.7f, radio * 0.7f), eje + Offset(radio * 0.7f, radio * 0.7f), trazo.width)
        val foco = eje + Offset(radio * 0.75f, -radio * 0.75f)
        drawLine(Principal, eje, foco, trazo.width / 2)
        drawCircle(Acento.copy(alpha = 0.25f), w * 0.04f + w * 0.05f * fuerza, foco)
        drawCircle(Acento, w * 0.015f + w * 0.02f * fuerza, foco)
        for (i in 0..3) {
            val p = (tiempo * 0.8f + i / 4f) % 1f
            val r = w * (0.05f + 0.4f * p)
            drawArc(Acento.copy(alpha = (1f - p) * (0.4f + 0.6f * fuerza)), -80f, 70f, false,
                foco - Offset(r, r), Size(r * 2, r * 2), style = trazo)
        }
    }
}

/** Planeta con bandas, anillo y un satélite con estela. */
private fun DrawScope.planeta(tiempo: Float, fuerza: Float, reposo: Float) {
    val centro = Offset(size.width * 0.8f, size.height * 0.2f)
    val r = size.width * 0.1f
    drawCircle(Principal.copy(alpha = 0.10f + 0.06f * sin(reposo) + 0.15f * fuerza), r * 1.6f, centro)
    drawCircle(Principal.copy(alpha = 0.25f + 0.3f * fuerza), r, centro)
    drawCircle(Principal, r, centro, style = Stroke(2.dp.toPx()))
    for (i in -1..1) {
        val dy = i * r * 0.45f
        val medio = sqrt(max(0f, r * r - dy * dy))
        drawLine(Principal.copy(alpha = 0.35f), centro + Offset(-medio, dy), centro + Offset(medio, dy), 1.dp.toPx())
    }
    drawOval(Acento, centro - Offset(r * 1.8f, r * 0.45f), Size(r * 3.6f, r * 0.9f), style = Stroke(2.dp.toPx()))
    for (k in 0 until 8) {
        val a = tiempo * 1.2f - k * 0.12f
        drawCircle(Texto.copy(alpha = 1f - k / 8f), 3.dp.toPx() * (1f - k / 10f),
            centro + Offset(cos(a) * r * 1.8f, sin(a) * r * 0.45f))
    }
}

/** Lluvia de caracteres; con los graves fuertes las colas se alargan y una columna destella. */
private fun DrawScope.lluvia(tiempo: Float, fuerza: Float) {
    val letras = "01アイウエオカキクケコサシスセソ<>=+*"
    val columnas = 18
    val celda = size.width / columnas
    val filas = (size.height / celda).toInt() + 1
    val cola = 10 + (fuerza * 8).toInt()
    val pincel = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textSize = celda * 0.9f
        typeface = android.graphics.Typeface.MONOSPACE
    }
    drawIntoCanvas { lienzo ->
        for (columna in 0 until columnas) {
            val rapidez = 5f + (columna * 7 % 11)
            val cabeza = ((tiempo * rapidez + columna * 13) % (filas + cola)).toInt()
            for (c in 0 until cola) {
                val fila = cabeza - c
                if (fila < 0 || fila >= filas) continue
                val letra = letras[(columna * 31 + fila * 17 + (tiempo * 2).toInt()) % letras.length]
                val color = if (c == 0) Texto else Principal.copy(alpha = 1f - c.toFloat() / cola)
                pincel.color = color.toArgb()
                lienzo.nativeCanvas.drawText(letra.toString(), columna * celda, (fila + 1) * celda, pincel)
            }
        }
    }
    if (fuerza > 0.55f) {
        val destello = (tiempo * 6).toInt() % columnas
        drawRect(Principal.copy(alpha = 0.10f), Offset(destello * celda, 0f), Size(celda, size.height))
    }
}

/** Radar con barrido luminoso, ecos que se apagan y ondas de sonar que salen del centro. */
private fun DrawScope.sonar(tiempo: Float, niveles: FloatArray, fuerza: Float, reposo: Float) {
    val r = size.minDimension * 0.46f
    val linea = Principal.copy(alpha = 0.4f)
    for (i in 1..4) {
        drawCircle(linea, r * i / 4, style = Stroke(1.dp.toPx()))
        texto("${i * 5}", center.x + r * i / 4 + 2.dp.toPx(), center.y - 2.dp.toPx(), 9.dp.toPx(), Gris)
    }
    for (i in 0 until 8) {
        val a = i * PI.toFloat() / 4
        drawLine(linea.copy(alpha = 0.2f), center, center + Offset(cos(a), sin(a)) * r, 1.dp.toPx())
    }
    // ondas de sonar
    for (i in 0..2) {
        val p = (tiempo * 0.5f + i / 3f + reposo / 40f) % 1f
        drawCircle(Principal.copy(alpha = (1f - p) * (0.15f + 0.3f * fuerza)), r * p, style = Stroke(1.5.dp.toPx()))
    }
    val barrido = (tiempo * 110f) % 360f
    for (i in 0 until 40) {
        drawArc(Principal.copy(alpha = 0.012f * (40 - i)), barrido - (i + 1) * 2f, 2f, true,
            center - Offset(r, r), Size(r * 2, r * 2))
    }
    val rad = barrido * PI.toFloat() / 180
    drawLine(Principal, center, center + Offset(cos(rad), sin(rad)) * r, 2.dp.toPx())
    niveles.forEachIndexed { i, n ->
        val grados = i * 360f / niveles.size
        val a = grados * PI.toFloat() / 180
        val hace = (barrido - grados + 360f) % 360f
        val brillo = (1f - hace / 300f).coerceIn(0.1f, 1f)
        val punto = center + Offset(cos(a), sin(a)) * (r * (0.2f + 0.75f * n))
        drawCircle(Acento.copy(alpha = brillo * 0.3f), 5.dp.toPx() + 6.dp.toPx() * n, punto)
        drawCircle(Acento.copy(alpha = brillo), 2.dp.toPx() + 4.dp.toPx() * n, punto)
    }
    drawCircle(Texto, 3.dp.toPx())
}

/** Noche de píxeles: luna que respira, estrellas, estrella fugaz y montañas que avanzan. */
private fun DrawScope.paisaje(tiempo: Float, niveles: FloatArray, fuerza: Float) {
    val p = size.width / 48
    for (i in 0 until 40) {
        val brillo = 0.3f + 0.7f * abs(sin(tiempo * 1.5f + i))
        drawRect(Texto.copy(alpha = brillo), Offset((i * 37 % 48) * p, (i * 23 % 26) * p), Size(p * 0.4f, p * 0.4f))
    }
    // estrella fugaz cada pocos segundos
    val ciclo = tiempo % 7f
    if (ciclo < 0.9f) {
        val q = ciclo / 0.9f
        val x = size.width * (0.05f + 0.5f * q)
        val y = size.height * (0.04f + 0.3f * q)
        drawLine(Texto.copy(alpha = 1f - q), Offset(x, y), Offset(x - p * 6, y - p * 3), 2.dp.toPx(), StrokeCap.Round)
    }
    drawCircle(Principal.copy(alpha = 0.06f + 0.12f * fuerza), p * 12f, Offset(34 * p, 11 * p))
    for (x in -7..7) for (y in -7..7) {
        if (x * x + y * y <= 49) {
            val crater = (x - 2) * (x - 2) + (y + 2) * (y + 2) <= 4 || (x + 3) * (x + 3) + (y - 3) * (y - 3) <= 3
            drawRect(if (crater) Principal.copy(alpha = 0.5f) else Principal, Offset((34 + x) * p, (11 + y) * p), Size(p, p))
        }
    }
    fun monte(base: Float, velocidad: Float, fase: Float, frec: Float, relieve: Float, atras: Boolean, color: Color) {
        val corrimiento = tiempo * velocidad
        for (c in 0 until 48) {
            val bajo = niveles[(if (atras) 47 - c else c) / 2]
            val alto = relieve * abs(sin((c + corrimiento) * frec + fase)) + 0.12f * bajo
            val top = ((size.height * (base - alto)) / p).toInt() * p
            drawRect(color, Offset(c * p, top), Size(p + 1f, size.height - top))
            drawRect(Acento, Offset(c * p, top), Size(p + 1f, p * 0.5f))
        }
    }
    monte(0.74f, 1.2f, 0f, 0.17f, 0.16f, false, Principal.copy(alpha = 0.3f))
    monte(0.9f, 2.6f, 2f, 0.29f, 0.10f, true, Panel)
}

/** Grabadora de cinta: carretes, cinta con holgura, contador, luz REC y dos vúmetros. */
private fun DrawScope.cinta(tiempo: Float, fuerza: Float, reposo: Float) {
    val w = size.width
    val h = size.height
    val r = w * 0.2f
    val centros = listOf(Offset(w * 0.27f, h * 0.3f), Offset(w * 0.73f, h * 0.3f))
    // cinta con una pequeña holgura que se mueve
    val y0 = h * 0.3f + r
    val pasos = 14
    var anterior = Offset(centros[0].x, y0)
    for (i in 1..pasos) {
        val p = i / pasos.toFloat()
        val x = centros[0].x + (centros[1].x - centros[0].x) * p
        val y = y0 + sin(p * PI.toFloat()) * h * 0.03f * (1f + 0.5f * sin(tiempo * 3f))
        val punto = Offset(x, y)
        drawLine(Color(0xFF5A4630), anterior, punto, 3.dp.toPx())
        anterior = punto
    }
    centros.forEach { c ->
        drawCircle(Color(0xFF3A2D1E), r, c)
        drawCircle(Principal, r, c, style = Stroke(3.dp.toPx()))
        for (i in 0 until 3) {
            val a = tiempo * 2f + i * 2f * PI.toFloat() / 3
            drawCircle(Negro, r * 0.24f, c + Offset(cos(a), sin(a)) * (r * 0.55f))
        }
        drawCircle(Principal, r * 0.16f, c)
    }
    // contador de cinta y luz REC
    val cuenta = (tiempo * 3).toInt() % 1000
    texto("%03d".format(cuenta), w * 0.42f, h * 0.57f, w * 0.07f, Texto)
    val encendida = tiempo % 1.2f < 0.7f
    drawCircle(Color(0xFFFF3B30).copy(alpha = if (encendida) 1f else 0.25f + 0.1f * sin(reposo)), w * 0.018f, Offset(w * 0.5f, h * 0.52f))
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

/** Cintas de luz que ondulan, más rápidas y altas con la música. */
private fun DrawScope.ondas(tiempo: Float, niveles: FloatArray, fuerza: Float, reposo: Float) {
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Principal.copy(alpha = 0.10f)), 0f, size.height))
    for (i in 0 until 30) {
        val b = 0.35f + 0.65f * abs(sin(tiempo * 0.8f + i * 1.7f + reposo))
        drawCircle(Texto.copy(alpha = b * 0.6f), size.width * 0.004f,
            Offset((i * 37 % 100) / 100f * size.width, (i * 53 % 55) / 100f * size.height))
    }
    for (c in 0 until 4) {
        val camino = Path()
        val base = size.height * (0.38f + c * 0.11f)
        val pasos = 48
        for (p in 0..pasos) {
            val x = size.width * p / pasos
            val nivel = niveles[(p * (niveles.size - 1)) / pasos]
            val y = base + sin(p * 0.22f + tiempo * (0.9f + c * 0.25f) + c) * size.height * (0.035f + 0.06f * fuerza) -
                nivel * size.height * 0.10f
            if (p == 0) camino.moveTo(x, y) else camino.lineTo(x, y)
        }
        val color = if (c % 2 == 0) Principal else Acento
        drawPath(camino, color.copy(alpha = 0.18f), style = Stroke(size.width * 0.05f, cap = StrokeCap.Round))
        drawPath(camino, color.copy(alpha = 0.9f), style = Stroke(size.width * 0.012f, cap = StrokeCap.Round))
    }
}

/** Sol retro con franjas y un suelo de rejilla que avanza hacia ti. */
private fun DrawScope.atardecer(tiempo: Float, fuerza: Float, reposo: Float) {
    val horizonte = size.height * 0.58f
    val r = size.width * (0.22f + 0.02f * fuerza + 0.005f * sin(reposo))
    val centro = Offset(size.width / 2, horizonte - r * 0.55f)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Acento.copy(alpha = 0.12f)), 0f, horizonte))
    drawCircle(Brush.verticalGradient(listOf(Acento, Principal), centro.y - r, centro.y + r), r, centro)
    // franjas que "cortan" el sol, cada vez más gruesas hacia abajo
    for (i in 0 until 6) {
        val y = centro.y + r * (0.05f + i * 0.17f)
        drawRect(Negro, Offset(centro.x - r, y), Size(r * 2, r * (0.02f + 0.022f * i)))
    }
    drawRect(Negro, Offset(0f, horizonte), Size(size.width, size.height - horizonte))
    drawLine(Principal, Offset(0f, horizonte), Offset(size.width, horizonte), size.width * 0.006f)
    // rejilla en perspectiva
    for (i in -8..8) {
        drawLine(Principal.copy(alpha = 0.55f), Offset(size.width / 2 + i * size.width * 0.03f, horizonte),
            Offset(size.width / 2 + i * size.width * 0.2f, size.height), size.width * 0.003f)
    }
    for (k in 0 until 7) {
        val t = ((k + (tiempo * (0.5f + fuerza)) % 1f) / 7f)
        val y = horizonte + (size.height - horizonte) * t * t
        drawLine(Principal.copy(alpha = 0.15f + 0.5f * t), Offset(0f, y), Offset(size.width, y), size.width * 0.003f)
    }
}

/** Barras espejo en blanco y gris, con un pico que cae despacio. */
private fun DrawScope.espectro(niveles: FloatArray, reposo: Float) {
    val medio = size.height * 0.5f
    val ancho = size.width / niveles.size
    drawLine(Gris.copy(alpha = 0.4f), Offset(0f, medio), Offset(size.width, medio), 1f)
    niveles.forEachIndexed { i, n ->
        val h = size.height * 0.4f * n
        val x = i * ancho + ancho * 0.15f
        val color = if (i % 3 == 0) Acento else Principal
        drawRoundRect(color, Offset(x, medio - h), Size(ancho * 0.7f, h), androidx.compose.ui.geometry.CornerRadius(ancho * 0.3f))
        drawRoundRect(color.copy(alpha = 0.3f), Offset(x, medio), Size(ancho * 0.7f, h * 0.6f), androidx.compose.ui.geometry.CornerRadius(ancho * 0.3f))
        drawRect(Texto.copy(alpha = 0.8f), Offset(x, medio - h - size.height * 0.02f - 2f * abs(sin(reposo + i))), Size(ancho * 0.7f, size.height * 0.006f))
    }
}
