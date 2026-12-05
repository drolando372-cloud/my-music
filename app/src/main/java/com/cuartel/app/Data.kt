package com.cuartel.app

import android.content.Context
import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

val BG = Color(0xFF181A17)
val CARD = Color(0xFF262A24)
val OLIVE = Color(0xFF6B8E23)
val ORANGE = Color(0xFFFF8C00)
val TRACK = Color(0xFF3A3F37)

val LEVELS = listOf("Base operativa", "En desarrollo", "Consolidado")
val GOALS = listOf("Perder grasa", "Ganar masa", "Recomposición")
val GOAL_HELP = listOf(
    "Perder grasa: bajar barriga y peso",
    "Ganar masa: más músculo y fuerza",
    "Recomposición: mismo peso, más músculo"
)

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("cuartel", Context.MODE_PRIVATE)
    fun get(k: String, d: String = ""): String = sp.getString(k, d) ?: d
    fun put(k: String, v: String) { sp.edit().putString(k, v).apply() }
    fun getSet(k: String): Set<String> = sp.getStringSet(k, emptySet())?.toSet() ?: emptySet()
    fun putSet(k: String, v: Set<String>) { sp.edit().putStringSet(k, v).apply() }
}

fun fmtDate(c: Calendar): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

// ---------- Perfil y metas ----------
data class Profile(
    val alias: String, val male: Boolean, val age: Int,
    val w: Double, val h: Double, val goal: Int, val level: Int
)

fun loadProfile(s: Store) = Profile(
    s.get("alias").ifBlank { "Recluta" }, s.get("male", "1") == "1",
    s.get("age", "30").toIntOrNull() ?: 30, s.get("w", "70").toDoubleOrNull() ?: 70.0,
    s.get("h", "170").toDoubleOrNull() ?: 170.0, s.get("goal", "2").toIntOrNull() ?: 2,
    s.get("level", "0").toIntOrNull() ?: 0
)

data class Targets(val kcal: Int, val prot: Int, val carb: Int, val fat: Int)

fun targets(p: Profile): Targets {
    val bmr = 10 * p.w + 6.25 * p.h - 5 * p.age + (if (p.male) 5 else -161)
    val tdee = bmr * listOf(1.4, 1.55, 1.725)[p.level]
    val kcal = (tdee + listOf(-400.0, 350.0, 0.0)[p.goal]).roundToInt()
    val prot = (2 * p.w).roundToInt()
    val fat = (kcal * 0.25 / 9).roundToInt()
    val carb = ((kcal - prot * 4 - fat * 9) / 4).coerceAtLeast(0)
    return Targets(kcal, prot, carb, fat)
}

/** Plan semanal según nivel. null = día de descanso. */
fun routineFor(level: Int, dow: Int): String? {
    val plan = when (level) {
        0 -> mapOf(Calendar.MONDAY to "A", Calendar.WEDNESDAY to "B", Calendar.FRIDAY to "C")
        1 -> mapOf(Calendar.MONDAY to "A", Calendar.TUESDAY to "B", Calendar.THURSDAY to "C", Calendar.SATURDAY to "A")
        else -> mapOf(Calendar.MONDAY to "A", Calendar.TUESDAY to "B", Calendar.WEDNESDAY to "C",
            Calendar.FRIDAY to "A", Calendar.SATURDAY to "B")
    }
    return plan[dow]
}

// ---------- Motor de progresión ----------
data class Prog(
    val reps: Int = 8, val sets: Int = 3, val rest: Int = 90,
    val tempo: Int = 0, val level: Int = 0
) {
    fun enc() = "$reps,$sets,$rest,$tempo,$level"
    companion object {
        fun dec(s: String): Prog {
            val p = s.split(",").mapNotNull { it.toIntOrNull() }
            return if (p.size == 5) Prog(p[0], p[1], p[2], p[3], p[4]) else Prog()
        }
    }
}

fun progOf(s: Store, name: String, lvl: Int): Prog {
    val v = s.get("p_$name")
    return if (v.isEmpty()) Prog(level = lvl) else Prog.dec(v)
}

fun progress(p: Prog): Pair<Prog, String> = when {
    p.reps < 12 -> p.copy(reps = minOf(12, p.reps + 2)) to "más repeticiones"
    p.sets < 4 -> p.copy(sets = 4, reps = 8) to "ahora 4 series"
    p.tempo < 1 -> p.copy(tempo = 1) to "tempo 3-1-1 (baja 3 s, sube 1 s)"
    p.rest > 60 -> p.copy(rest = maxOf(60, p.rest - 15)) to "menos descanso"
    p.level < 2 -> Prog(level = p.level + 1) to "¡sube a nivel ${LEVELS[p.level + 1]}!"
    else -> p to "nivel máximo alcanzado"
}

// ---------- Ejercicios ----------
data class Ex(val name: String, val equip: String, val levels: List<String>, val steps: List<String>, val mistake: String)

private fun e(n: String, eq: String, a: String, b: String, c: String, err: String, vararg s: String) =
    Ex(n, eq, listOf(a, b, c), s.toList(), err)

val EXS = listOf(
    e("Flexiones", "Tabla de flexiones", "Inclinadas: manos en la pared o la cama", "Normales en el suelo", "Pies elevados y bajada lenta",
        "No dejes caer la cadera.",
        "Manos al ancho de los hombros, cuerpo recto como una tabla.",
        "Baja doblando los codos hasta casi tocar el suelo con el pecho.",
        "Empuja el suelo y sube sin arquear la espalda."),
    e("Fondos de tríceps", "Silla", "Pies en el suelo", "Pies sobre otra silla", "Una pierna levantada",
        "No abras los codos ni te encojas de hombros.",
        "Siéntate en el borde de la silla y apoya las manos a los lados de la cadera.",
        "Saca la cadera hacia delante y baja doblando los codos hacia atrás.",
        "Sube estirando los brazos."),
    e("Flexiones pike", "Pared", "Cadera alta, pies en el suelo", "Pies sobre la silla", "Pies en la pared (casi vertical)",
        "No apoyes la cabeza en el suelo.",
        "Forma una V invertida: cadera arriba, brazos y piernas rectos.",
        "Baja la cabeza entre las manos doblando los codos.",
        "Empuja y vuelve a la V."),
    e("Flexiones declinadas", "Silla", "Pies sobre la cama", "Pies sobre la silla", "Pies en la silla y bajada de 3 s",
        "No arquees la espalda baja.",
        "Pies sobre la silla, manos en el suelo al ancho de los hombros.",
        "Baja el pecho hacia el suelo con el cuerpo recto.",
        "Empuja hasta estirar los brazos."),
    e("Sentadilla búlgara", "Silla", "Sin peso", "Con una mancuerna", "Mancuerna pesada y bajada lenta",
        "No dejes que la rodilla se vaya hacia adentro.",
        "Apoya el empeine del pie de atrás sobre la silla.",
        "Baja doblando la pierna de adelante, torso recto.",
        "Sube empujando con el talón de adelante. Luego cambia de pierna."),
    e("Goblet squat", "Mancuernas", "Sin peso, brazos al frente", "Mancuerna al pecho", "Mancuerna pesada y pausa abajo",
        "No levantes los talones.",
        "Sostén la mancuerna pegada al pecho, pies al ancho de los hombros.",
        "Baja como si te sentaras, con la espalda recta.",
        "Sube empujando el suelo con todo el pie."),
    e("Peso muerto rumano", "Mancuernas", "Sin peso", "Dos mancuernas ligeras", "Dos mancuernas pesadas, bajada 3 s",
        "No encorves la espalda.",
        "De pie, rodillas apenas dobladas, mancuernas frente a los muslos.",
        "Lleva la cadera hacia atrás y baja las mancuernas pegadas a las piernas.",
        "Siente el estiramiento atrás del muslo y sube apretando los glúteos."),
    e("Step-ups", "Silla", "Silla baja, sin peso", "Con mancuerna", "Con mancuerna y sin impulso",
        "No te impulses con la pierna de abajo.",
        "Pon un pie completo sobre la silla.",
        "Sube empujando solo con esa pierna.",
        "Baja despacio y repite. Luego cambia de pierna."),
    e("Remo unilateral", "Mancuernas", "Mancuerna ligera o botella", "Mancuerna media", "Mancuerna pesada y pausa arriba",
        "No encorves la espalda ni gires el torso.",
        "Apoya una mano en la silla y inclina el torso, espalda recta.",
        "Jala la mancuerna hacia la cadera llevando el codo atrás.",
        "Baja lento. Termina las repeticiones y cambia de lado."),
    e("Remo invertido", "Cama", "Rodillas flexionadas", "Piernas estiradas", "Pies elevados",
        "No dobles la cadera.",
        "Acuéstate bajo el borde firme de la cama y agárrate de él.",
        "Cuerpo recto, jala el pecho hacia el borde.",
        "Baja controlado hasta estirar los brazos."),
    e("Curl de bíceps", "Mancuernas", "Botellas ligeras", "Mancuernas medias", "Mancuernas pesadas, bajada 3 s",
        "No uses impulso de la espalda.",
        "De pie, codos pegados al cuerpo.",
        "Sube las mancuernas doblando solo los codos.",
        "Baja despacio sin balancearte."),
    e("Press militar", "Mancuernas", "Botellas ligeras", "Mancuernas medias", "Mancuernas pesadas, una a la vez",
        "No arquees la espalda baja.",
        "De pie, mancuernas a la altura de los hombros.",
        "Empuja hacia arriba hasta estirar los brazos.",
        "Baja controlado a los hombros. Abdomen apretado."),
    e("Pájaros inclinados", "Botellas o mancuernas", "Sin peso, recorrido corto", "Botellas ligeras", "Mancuernas ligeras con pausa arriba",
        "No impulses el tronco ni eleves los hombros hacia las orejas.",
        "Inclina el torso desde la cadera y mantén la espalda estable.",
        "Con codos ligeramente flexionados, abre los brazos hacia los lados.",
        "Baja con control y evita girar el tronco.")
)

val ROUTINES: Map<String, Pair<String, List<String>>> = mapOf(
    "A" to ("Empuje" to listOf("Flexiones", "Fondos de tríceps", "Flexiones pike", "Press militar")),
    "B" to ("Piernas" to listOf("Sentadilla búlgara", "Goblet squat", "Peso muerto rumano", "Step-ups")),
    "C" to ("Tirón" to listOf("Remo unilateral", "Remo invertido", "Curl de bíceps", "Pájaros inclinados"))
)

val TIPS = listOf(
    "Respira profundo: inhala 2 s, exhala 2 s.",
    "¡No aflojes, guerrillero!",
    "Controla la bajada: ahí se construye el músculo.",
    "Aprieta el abdomen en cada repetición.",
    "Toma un poco de agua.",
    "La constancia le gana al talento."
)

// ---------- Alimentos (porciones caseras, presupuesto bajo) ----------
data class Food(
    val name: String, val unit: String, val kcal: Int, val prot: Int,
    val carb: Int, val fat: Int, val cat: Int, val cost: Int
)

val CATS = listOf("Proteínas", "Carbos", "Grasas", "Verduras y frutas", "Bebidas")

val FOODS = listOf(
    Food("Huevo", "1 unidad", 70, 6, 1, 5, 0, 1),
    Food("Pollo muslo", "1 presa cocida", 210, 22, 0, 13, 0, 2),
    Food("Pechuga de pollo", "1 filete (una palma)", 165, 31, 0, 4, 0, 3),
    Food("Atún en lata", "1 lata pequeña", 110, 24, 0, 1, 0, 3),
    Food("Sardina en lata", "1 lata", 190, 22, 0, 11, 0, 2),
    Food("Carne molida guisada", "½ taza", 230, 20, 3, 15, 0, 3),
    Food("Hígado de res", "1 filete (una palma)", 140, 20, 4, 4, 0, 1),
    Food("Pescado frito", "1 mojarra pequeña", 250, 22, 5, 15, 0, 2),
    Food("Frijoles", "1 taza cocidos", 230, 15, 40, 1, 0, 1),
    Food("Lentejas", "1 taza cocidas", 230, 18, 40, 1, 0, 1),
    Food("Garbanzos", "1 taza cocidos", 270, 14, 45, 4, 0, 1),
    Food("Queso fresco", "1 rebanada gruesa", 100, 7, 1, 8, 0, 2),
    Food("Soya texturizada", "½ taza hidratada", 80, 10, 6, 1, 0, 1),
    Food("Arroz", "½ taza cocido", 100, 2, 22, 0, 1, 1),
    Food("Pasta", "½ taza cocida", 110, 4, 22, 1, 1, 1),
    Food("Papa", "1 mediana cocida", 160, 4, 37, 0, 1, 1),
    Food("Yuca", "½ taza cocida", 165, 1, 39, 0, 1, 1),
    Food("Plátano", "1 unidad", 150, 1, 38, 0, 1, 1),
    Food("Tortilla de maíz", "1 unidad", 60, 2, 12, 1, 1, 1),
    Food("Arepa", "1 mediana", 170, 4, 30, 3, 1, 1),
    Food("Pan", "1 rebanada", 80, 3, 14, 1, 1, 1),
    Food("Avena", "1 taza cocida", 160, 6, 28, 3, 1, 1),
    Food("Maní", "1 puñado", 170, 7, 5, 14, 2, 1),
    Food("Aceite", "1 cucharada", 120, 0, 0, 14, 2, 1),
    Food("Aguacate", "½ unidad", 160, 2, 9, 15, 2, 2),
    Food("Ensalada", "1 plato (repollo, tomate, zanahoria)", 35, 1, 7, 0, 3, 1),
    Food("Fruta", "1 unidad o taza (papaya, naranja, sandía)", 70, 1, 18, 0, 3, 1),
    Food("Agua", "1 vaso", 0, 0, 0, 0, 4, 1),
    Food("Café negro", "1 taza", 5, 0, 1, 0, 4, 1),
    Food("Leche", "1 vaso", 120, 8, 12, 5, 4, 2),
    Food("Avena líquida", "1 vaso (con leche)", 150, 6, 25, 3, 4, 1),
    Food("Aguapanela", "1 vaso", 110, 0, 28, 0, 4, 1),
    Food("Jugo con azúcar", "1 vaso", 120, 0, 30, 0, 4, 1),
    Food("Gaseosa", "1 vaso (mejor evitarla)", 100, 0, 26, 0, 4, 1)
)

fun foodOf(n: String): Food = FOODS.first { it.name == n }
fun cost(n: Int) = "$".repeat(n)

data class Meal(val name: String, val items: List<Pair<String, Int>>)
data class Menu(val title: String, val meals: List<Meal>)
private fun meal(n: String, vararg i: Pair<String, Int>) = Meal(n, i.toList())

val MENUS_TRAIN = listOf(
    Menu("Huevo y arroz", listOf(
        meal("Desayuno", "Huevo" to 3, "Avena" to 1, "Plátano" to 1, "Café negro" to 1),
        meal("Almuerzo", "Arroz" to 3, "Lentejas" to 1, "Pollo muslo" to 1, "Ensalada" to 1, "Agua" to 1),
        meal("Antes de entrenar", "Pan" to 2, "Maní" to 1),
        meal("Cena", "Tortilla de maíz" to 3, "Atún en lata" to 1, "Ensalada" to 1, "Leche" to 1)
    )),
    Menu("Frijol y pescado", listOf(
        meal("Desayuno", "Arepa" to 2, "Huevo" to 2, "Queso fresco" to 1, "Leche" to 1),
        meal("Almuerzo", "Arroz" to 3, "Frijoles" to 1, "Pescado frito" to 1, "Ensalada" to 1),
        meal("Antes de entrenar", "Plátano" to 1, "Maní" to 1),
        meal("Cena", "Papa" to 2, "Huevo" to 3, "Ensalada" to 1)
    )),
    Menu("Carne y pasta", listOf(
        meal("Desayuno", "Avena líquida" to 1, "Pan" to 2, "Huevo" to 3),
        meal("Almuerzo", "Pasta" to 3, "Carne molida guisada" to 1, "Ensalada" to 1, "Fruta" to 1),
        meal("Antes de entrenar", "Pan" to 1, "Fruta" to 1),
        meal("Cena", "Arroz" to 2, "Garbanzos" to 1, "Sardina en lata" to 1, "Ensalada" to 1)
    ))
)

val MENUS_REST = listOf(
    Menu("Descanso ligero", listOf(
        meal("Desayuno", "Huevo" to 2, "Avena" to 1, "Café negro" to 1),
        meal("Almuerzo", "Lentejas" to 1, "Arroz" to 2, "Pollo muslo" to 1, "Ensalada" to 1),
        meal("Cena", "Ensalada" to 1, "Atún en lata" to 1, "Huevo" to 2)
    )),
    Menu("Descanso criollo", listOf(
        meal("Desayuno", "Huevo" to 2, "Tortilla de maíz" to 2, "Queso fresco" to 1),
        meal("Almuerzo", "Frijoles" to 1, "Yuca" to 2, "Hígado de res" to 1, "Ensalada" to 1),
        meal("Cena", "Soya texturizada" to 2, "Arroz" to 2, "Ensalada" to 1)
    ))
)

val MENU_EMERG = Menu("Sin presupuesto (menos de 2 USD)", listOf(
    meal("Desayuno", "Plátano" to 1, "Huevo" to 2),
    meal("Almuerzo", "Arroz" to 3, "Frijoles" to 1),
    meal("Cena", "Papa" to 2, "Huevo" to 2)
))
