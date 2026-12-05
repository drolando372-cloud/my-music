package com.cuartel.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap

data class Pose(
    val head: Offset, val sh: Offset, val hip: Offset, val el: Offset, val hand: Offset,
    val kn: Offset, val ft: Offset, val kn2: Offset, val ft2: Offset
)

private fun o(x: Number, y: Number) = Offset(x.toFloat(), y.toFloat())
private fun pose(h: Offset, s: Offset, hp: Offset, e: Offset, w: Offset, k: Offset, f: Offset,
                 k2: Offset = k, f2: Offset = f) = Pose(h, s, hp, e, w, k, f, k2, f2)

class Anim(val a: Pose, val b: Pose, val props: List<List<Int>> = emptyList(), val weight: Boolean = false)

// Coordenadas: ancho 0..100, suelo en y=54. Figura de perfil. Pose A -> Pose B en bucle.
val ANIMS: Map<String, Anim> = mapOf(
    "Plancha" to Anim(
        pose(o(83, 23), o(76, 27), o(44, 29), o(73, 37), o(68, 49), o(22, 31), o(8, 31)),
        pose(o(83, 23), o(76, 27), o(44, 29), o(73, 37), o(68, 49), o(22, 31), o(8, 31))
    ),
    "Flexiones" to Anim(
        pose(o(75, 33), o(66, 36), o(38, 44.7), o(67, 45), o(68, 54), o(22, 49.7), o(8, 54)),
        pose(o(75, 46), o(66, 48), o(38, 51), o(59, 50.5), o(68, 54), o(22, 52.5), o(8, 54))
    ),
    "Fondos de tríceps" to Anim(
        pose(o(32, 19), o(31, 26), o(37, 42), o(30, 32), o(29, 38), o(51, 46), o(62, 54)),
        pose(o(34, 29), o(33, 36), o(39, 50), o(24, 33), o(29, 38), o(52, 48), o(62, 54)),
        listOf(listOf(6, 38, 30, 38), listOf(8, 38, 8, 54), listOf(28, 38, 28, 54))
    ),
    "Flexiones pike" to Anim(
        pose(o(38, 40), o(41, 36), o(58, 24), o(38, 45), o(36, 54), o(66, 39), o(74, 54)),
        pose(o(40, 50), o(45, 46), o(58, 26), o(46, 52), o(36, 54), o(66, 40), o(74, 54))
    ),
    "Flexiones declinadas" to Anim(
        pose(o(18, 33), o(26, 36), o(46, 39), o(25, 45), o(24, 54), o(56, 41), o(66, 43)),
        pose(o(18, 45), o(26, 47), o(46, 45), o(17, 49), o(24, 54), o(56, 44), o(66, 43)),
        listOf(listOf(58, 44, 86, 44), listOf(60, 44, 60, 54), listOf(84, 44, 84, 54))
    ),
    "Sentadilla búlgara" to Anim(
        pose(o(56, 10), o(55, 17), o(54, 30), o(55, 24), o(56, 31), o(58, 42), o(58, 54), o(44, 38), o(36, 43)),
        pose(o(55, 20), o(54, 27), o(54, 40), o(55, 33), o(56, 39), o(64, 43), o(58, 54), o(44, 48), o(36, 43)),
        listOf(listOf(28, 44, 44, 44), listOf(30, 44, 30, 54), listOf(42, 44, 42, 54))
    ),
    "Goblet squat" to Anim(
        pose(o(50, 10), o(50, 17), o(50, 30), o(54, 25), o(55, 19), o(50, 42), o(50, 54)),
        pose(o(50, 22), o(48, 29), o(44, 43), o(54, 36), o(56, 30), o(56, 43), o(54, 54)),
        weight = true
    ),
    "Peso muerto rumano" to Anim(
        pose(o(50, 10), o(50, 17), o(50, 30), o(50, 24), o(51, 32), o(50, 42), o(50, 54)),
        pose(o(55, 25), o(48, 26), o(36, 32), o(49, 34), o(49, 44), o(44, 42), o(46, 54)),
        weight = true
    ),
    "Step-ups" to Anim(
        pose(o(46, 10), o(46, 17), o(46, 30), o(46, 24), o(47, 31), o(56, 37), o(60, 46), o(45, 42), o(44, 54)),
        pose(o(60, 4), o(60, 11), o(60, 24), o(61, 18), o(61, 26), o(60, 35), o(60, 46), o(68, 29), o(64, 38)),
        listOf(listOf(50, 46, 78, 46), listOf(52, 46, 52, 54), listOf(76, 46, 76, 54))
    ),
    "Remo unilateral" to Anim(
        pose(o(38, 25), o(45, 28), o(58, 30), o(46, 38), o(46, 47), o(60, 42), o(62, 54)),
        pose(o(38, 25), o(45, 28), o(58, 30), o(55, 31), o(52, 38), o(60, 42), o(62, 54)),
        listOf(listOf(14, 38, 34, 38), listOf(16, 38, 16, 54), listOf(32, 38, 32, 54), listOf(45, 28, 31, 38)),
        weight = true
    ),
    "Remo invertido" to Anim(
        pose(o(64, 48), o(57, 49.5), o(44, 51), o(60, 41), o(62, 34), o(33, 52.5), o(22, 54)),
        pose(o(65, 39), o(58, 40), o(44, 47), o(55, 38), o(62, 34), o(33, 51), o(22, 54)),
        listOf(listOf(58, 32, 98, 32), listOf(58, 33, 98, 33), listOf(58, 34, 98, 34),
            listOf(60, 34, 60, 54), listOf(96, 34, 96, 54))
    ),
    "Curl de bíceps" to Anim(
        pose(o(50, 10), o(50, 17), o(50, 30), o(50, 25), o(50, 34), o(50, 42), o(50, 54)),
        pose(o(50, 10), o(50, 17), o(50, 30), o(50, 25), o(57, 19), o(50, 42), o(50, 54)),
        weight = true
    ),
    "Press militar" to Anim(
        pose(o(50, 10), o(50, 17), o(50, 30), o(57, 22), o(55, 13), o(50, 42), o(50, 54)),
        pose(o(50, 10), o(50, 17), o(50, 30), o(55, 7), o(54, -3), o(50, 42), o(50, 54)),
        weight = true
    )
)

@Composable
fun ExAnim(name: String, modifier: Modifier = Modifier) {
    val an = ANIMS[name] ?: return
    val t by rememberInfiniteTransition(label = "t").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a"
    )
    Canvas(modifier.aspectRatio(100f / 66f)) {
        val s = size.width / 100f
        fun m(p: Offset) = Offset(p.x * s, (p.y + 8f) * s)
        fun mix(x: Offset, y: Offset) = Offset(x.x + (y.x - x.x) * t, x.y + (y.y - x.y) * t)
        fun ln(p: Offset, q: Offset, c: Color, w: Float) =
            drawLine(c, m(p), m(q), strokeWidth = w * s, cap = StrokeCap.Round)

        val gray = Color(0xFF777777)
        ln(Offset(0f, 54f), Offset(100f, 54f), Color(0xFF555555), 1f)
        an.props.forEach { ln(Offset(it[0].toFloat(), it[1].toFloat()), Offset(it[2].toFloat(), it[3].toFloat()), gray, 1.6f) }

        val a = an.a; val b = an.b
        val head = mix(a.head, b.head); val sh = mix(a.sh, b.sh); val hip = mix(a.hip, b.hip)
        val el = mix(a.el, b.el); val hand = mix(a.hand, b.hand)
        val kn = mix(a.kn, b.kn); val ft = mix(a.ft, b.ft)
        val kn2 = mix(a.kn2, b.kn2); val ft2 = mix(a.ft2, b.ft2)

        val far = Color(0xFFAAAAAA)
        ln(hip, kn2, far, 2.4f); ln(kn2, ft2, far, 2.4f)
        ln(hip, kn, Color.White, 2.6f); ln(kn, ft, Color.White, 2.6f)
        ln(sh, hip, Color.White, 3.2f)
        ln(sh, el, ORANGE, 2.4f); ln(el, hand, ORANGE, 2.4f)
        drawCircle(Color.White, 4.2f * s, m(head))
        if (an.weight) drawCircle(ORANGE, 2.8f * s, m(hand))
    }
}
