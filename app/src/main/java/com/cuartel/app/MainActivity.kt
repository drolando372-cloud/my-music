package com.cuartel.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import com.cuartel.app.domain.AssessmentEngine
import com.cuartel.app.domain.MovementAssessment
import com.cuartel.app.domain.MovementPattern
import com.cuartel.app.domain.Quality
import com.cuartel.app.domain.StopReason
import com.cuartel.app.domain.SessionEngine
import com.cuartel.app.domain.SessionDecision
import com.cuartel.app.domain.SetPerformance
import com.cuartel.app.domain.SetQuality
import java.util.Calendar
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = ORANGE, onPrimary = Color.Black, secondary = OLIVE,
                    background = BG, surface = BG, onSurface = Color(0xFFEEEEEE),
                    onBackground = Color(0xFFEEEEEE)
                )
            ) { Surface(Modifier.fillMaxSize(), color = BG) { App() } }
        }
    }
}

// ---------- Piezas reutilizables ----------
@Composable
fun Title(t: String) = Text(
    t, fontSize = 22.sp, fontWeight = FontWeight.Black, color = ORANGE,
    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp)
)

@Composable
fun Box2(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CARD),
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), content = content
)

@Composable
fun Opt(label: String, sel: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (sel) Button(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(label) }
    else OutlinedButton(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(label) }
}

@Composable
fun Field(label: String, value: String, number: Boolean = true, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    )
}

@Composable
fun Bar(label: String, value: Int, target: Int, unit: String) {
    Text("$label: $value / $target $unit", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
    LinearProgressIndicator(
        progress = if (target > 0) (value.toFloat() / target).coerceIn(0f, 1f) else 0f,
        modifier = Modifier.fillMaxWidth().height(10.dp).padding(top = 3.dp),
        color = if (value > target * 1.1) Color(0xFFD9534F) else ORANGE, trackColor = TRACK
    )
}

// ---------- Flujo principal ----------
@Composable
fun App() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var stage by remember { mutableStateOf(store.get("stage", "intro")) }
    fun go(s: String) { stage = s; store.put("stage", s) }
    when (stage) {
        "intro" -> Intro { go("ficha") }
        "ficha" -> Ficha(store) { go(if (store.get("onboarded") == "1") "done" else "pruebas") }
        "pruebas" -> Pruebas(store) { go("resultado") }
        "resultado" -> Resultado(store) { store.put("onboarded", "1"); go("done") }
        else -> Main(store) { go(it) }
    }
}

@Composable
fun Intro(onDone: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    val slides = listOf(
        Triple("🪖", "BIENVENIDO AL CUARTEL", "No necesitas gimnasio, ni suplementos, ni mucha plata. Necesitas una silla, una pared, algo pesado y ganas."),
        Triple("🎯", "TU MISIÓN", "Entrenar en casa con lo que tengas y comer bien con lo que hay en el mercado. Todo funciona sin internet."),
        Triple("📋", "PRIMERO, TE EVALUAMOS", "Harás cinco pruebas guiadas, una por patrón de movimiento. No recibirás una etiqueta global: estableceremos un punto de partida para cada movimiento y ajustaremos el entrenamiento con tus sesiones reales.")
    )
    val (em, t, d) = slides[i]
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(em, fontSize = 80.sp)
        Spacer(Modifier.height(16.dp))
        Text(t, fontSize = 28.sp, fontWeight = FontWeight.Black, color = ORANGE, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Text(d, fontSize = 18.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(32.dp))
        Row {
            slides.indices.forEach {
                Box(Modifier.padding(4.dp).size(10.dp).background(if (it == i) ORANGE else Color.DarkGray, CircleShape))
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { if (i < slides.size - 1) i++ else onDone() },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text(if (i < slides.size - 1) "SIGUIENTE" else "COMENZAR", fontWeight = FontWeight.Black) }
    }
}

@Composable
fun Ficha(store: Store, onDone: () -> Unit) {
    var alias by remember { mutableStateOf(store.get("alias")) }
    var age by remember { mutableStateOf(store.get("age")) }
    var w by remember { mutableStateOf(store.get("w")) }
    var h by remember { mutableStateOf(store.get("h")) }
    var male by remember { mutableStateOf(store.get("male", "1") == "1") }
    var goal by remember { mutableIntStateOf(store.get("goal", "2").toIntOrNull() ?: 2) }
    val ok = alias.isNotBlank() && age.toIntOrNull() != null && w.toDoubleOrNull() != null && h.toDoubleOrNull() != null
    Page {
        Title("FICHA DE RECLUTAMIENTO")
        Text("Con esto calculamos tus metas de comida.", color = Color.Gray)
        Field("¿Cómo te llamamos?", alias, false) { alias = it }
        Field("Edad", age) { age = it.filter { c -> c.isDigit() } }
        Field("Peso (kg)", w) { w = it.filter { c -> c.isDigit() || c == '.' } }
        Field("Altura (cm)", h) { h = it.filter { c -> c.isDigit() || c == '.' } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            Opt("Hombre", male, Modifier.weight(1f)) { male = true }
            Opt("Mujer", !male, Modifier.weight(1f)) { male = false }
        }
        Text("¿Cuál es tu objetivo?", fontWeight = FontWeight.Bold)
        GOAL_HELP.forEachIndexed { i, l -> Opt(l, goal == i, Modifier.fillMaxWidth()) { goal = i } }
        Spacer(Modifier.height(16.dp))
        Button(
            enabled = ok, modifier = Modifier.fillMaxWidth().height(56.dp),
            onClick = {
                store.put("alias", alias.trim()); store.put("age", age); store.put("w", w); store.put("h", h)
                store.put("male", if (male) "1" else "0"); store.put("goal", goal.toString())
                onDone()
            }
        ) { Text("CONTINUAR", fontWeight = FontWeight.Black) }
    }
}

private data class AssessmentStep(
    val title: String,
    val pattern: MovementPattern,
    val animation: String?,
    val instructions: List<String>,
    val error: String,
    val isTimed: Boolean = false
)

private val ASSESSMENT_STEPS = listOf(
    AssessmentStep("EMPUJE", MovementPattern.HORIZONTAL_PUSH, "Flexiones", listOf(
        "Usa una variante que puedas controlar: pared, apoyo alto o suelo.",
        "Manos algo más abiertas que los hombros; cabeza, tronco y cadera alineados.",
        "Baja en unos 2 segundos y empuja sin perder la línea corporal.",
        "Haz hasta 12 repeticiones limpias. Detente dejando 2–3 repeticiones posibles; no llegues al fallo."
    ), "No hundas la cadera ni acortes el recorrido para sumar repeticiones."),
    AssessmentStep("SENTADILLA", MovementPattern.SQUAT, "Goblet squat", listOf(
        "Pies aproximadamente al ancho de hombros y apoyo completo del pie.",
        "Lleva la cadera abajo y atrás hasta el rango que controles sin dolor.",
        "Rodillas acompañan la dirección de los pies; sube sin rebotar.",
        "Haz hasta 12 repeticiones limpias y deja 2–3 en reserva; no llegues al fallo."
    ), "No colapses las rodillas hacia dentro ni fuerces profundidad."),
    AssessmentStep("ESTABILIDAD DEL TRONCO", MovementPattern.TRUNK_STABILITY, "Plancha", listOf(
        "Apoya antebrazos y puntas de los pies; separa los codos al ancho de hombros.",
        "Aprieta suavemente abdomen y glúteos; mantén cabeza, espalda y cadera alineadas.",
        "Inicia el cronómetro y mantén solo mientras conserves la postura.",
        "Límite de prueba: 30 segundos. No es una competición de aguante."
    ), "Detente si cae la cadera, se arquea la espalda o aparece dolor.", isTimed = true),
    AssessmentStep("BISAGRA DE CADERA", MovementPattern.HIP_HINGE, "Peso muerto rumano", listOf(
        "Practica primero sin peso, con manos sobre los muslos.",
        "Flexiona ligeramente las rodillas y lleva la cadera hacia atrás.",
        "Mantén la espalda neutra; vuelve llevando la cadera al frente.",
        "Haz hasta 12 repeticiones lentas y cómodas; no llegues al fallo."
    ), "No redondees la espalda ni busques bajar más allá de tu movilidad."),
    AssessmentStep("TRACCIÓN", MovementPattern.HORIZONTAL_PULL, "Remo unilateral", listOf(
        "Usa una botella o mochila ligera y apoya la mano libre en una silla firme.",
        "Inclina el torso desde la cadera y mantén la espalda estable.",
        "Lleva el codo hacia la cadera; baja el peso con control.",
        "Haz hasta 12 por lado y registra el número del lado más débil; no llegues al fallo."
    ), "No gires el torso ni tires con impulso. Si no tienes carga segura, omite esta prueba."),
)

private fun assessmentVariations(pattern: MovementPattern): List<Pair<String, String>> = when (pattern) {
    MovementPattern.HORIZONTAL_PUSH -> listOf("pared" to "Pared", "inclinada" to "Apoyo alto", "suelo" to "Suelo", "declinada" to "Pies elevados")
    MovementPattern.SQUAT -> listOf("asistida" to "Asistida", "libre" to "Libre", "pausa" to "Con pausa", "cargada" to "Con carga")
    MovementPattern.HIP_HINGE -> listOf("bisagra_pared" to "A pared", "bisagra_libre" to "Sin peso", "rumano_ligero" to "Carga ligera", "rumano_cargado" to "Carga moderada")
    MovementPattern.HORIZONTAL_PULL -> listOf("remo_sin_carga" to "Sin carga", "remo_botella" to "Botella", "remo_mochila" to "Mochila", "remo_mancuerna" to "Mancuerna")
    MovementPattern.TRUNK_STABILITY -> listOf("plancha_inclinada" to "Inclinada", "plancha_rodillas" to "Rodillas", "plancha_estandar" to "Estándar", "plancha_larga" to "Palanca larga")
    else -> listOf("base" to "Base", "medio" to "Media", "alto" to "Alta", "avanzado" to "Avanzada")
}

@Composable
fun Pruebas(store: Store, onDone: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var selectedVariation by remember(index) {
        val currentStep = ASSESSMENT_STEPS[index]
        val catalog = assessmentVariations(currentStep.pattern).map { it.first }
        val saved = store.get("assessment_${currentStep.pattern.name}").split("|")
        val priorDecision = saved.getOrNull(0)
        val priorTested = saved.getOrNull(1)
        val isCurrentSchema = saved.size >= 10
        val priorRecommended = if (isCurrentSchema) saved.getOrNull(2) else saved.getOrNull(1)
        val requiresReview = if (isCurrentSchema) saved.getOrNull(8) == "true" else saved.getOrNull(3) == "true"
        val candidate = if (!requiresReview && priorDecision != null && priorDecision != "REVIEW") priorRecommended
            else if (requiresReview) null else priorTested
        mutableIntStateOf(catalog.indexOf(candidate).takeIf { it >= 0 } ?: 0)
    }
    var reps by remember { mutableStateOf("") }
    var quality by remember { mutableIntStateOf(-1) }
    var painReported by remember { mutableStateOf(false) }
    var symptom by remember { mutableStateOf<StopReason?>(null) }
    var rir by remember { mutableIntStateOf(-1) }
    var timerRunning by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    var completedSeconds by remember { mutableIntStateOf(0) }
    val step = ASSESSMENT_STEPS[index]

    LaunchedEffect(timerRunning) {
        while (timerRunning && seconds < 30) {
            delay(1000)
            seconds++
            if (seconds >= 30) timerRunning = false
        }
    }

    fun saveCurrent() {
        val count = if (step.isTimed) completedSeconds.coerceAtLeast(seconds) else (reps.toIntOrNull() ?: 0)
        val q = when (quality) { 0 -> Quality.CLEAN; 1 -> Quality.COMPENSATION; else -> Quality.INVALID }
        val rirValue = if (step.isTimed || rir < 0) null else rir
        val stop = when {
            painReported -> StopReason.PAIN
            symptom != null -> symptom!!
            quality == 2 -> StopReason.FORM_BREAKDOWN
            else -> StopReason.TARGET_REACHED
        }
        val variations = assessmentVariations(step.pattern).map { it.first }
        val testedVariation = variations[selectedVariation.coerceIn(variations.indices)]
        val result = AssessmentEngine.evaluate(
            MovementAssessment(
                step.pattern, testedVariation, selectedVariation, count,
                if (step.isTimed) com.cuartel.app.domain.AssessmentMetric.SECONDS else com.cuartel.app.domain.AssessmentMetric.REPETITIONS,
                q, rirValue, stop, painReported, System.currentTimeMillis()
            ),
            variations, if (step.isTimed) listOf(10, 20, 30) else listOf(5, 8, 12)
        )
        // v2 schema: decision|tested|recommended|score|metric|quality|rir|stop|requiresReview|date
        val record = listOf(
            result.decision.name, testedVariation, result.recommendedVariationId, count.toString(),
            if (step.isTimed) "SECONDS" else "REPETITIONS", q.name, rirValue?.toString() ?: "", stop.name,
            result.requiresReview.toString(), today()
        ).joinToString("|")
        store.put("assessment_${step.pattern.name}", record)
        store.put("assessment_date", today())
    }

    Page {
        Text("EVALUACIÓN POR MOVIMIENTO · ${index + 1}/${ASSESSMENT_STEPS.size}", color = Color.Gray)
        LinearProgressIndicator(
            progress = (index + 1).toFloat() / ASSESSMENT_STEPS.size,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = ORANGE, trackColor = TRACK
        )
        Title(step.title)
        Text("Una prueba a la vez. Calidad primero; no buscamos récords.", color = Color.Gray)
        Text("VARIANTE QUE VAS A EVALUAR", color = ORANGE, fontWeight = FontWeight.Black)
        val previousRecord = store.get("assessment_${step.pattern.name}").split("|")
        val previousReview = if (previousRecord.size >= 10) previousRecord.getOrNull(8) == "true" else previousRecord.getOrNull(3) == "true"
        if (previousReview) Text("ATENCIÓN: la evaluación anterior pidió revisión por dolor o síntomas. No repitas esta prueba hasta aclarar esa situación.", color = ORANGE, fontWeight = FontWeight.Bold)
        else Text("La recomendación anterior se propone como punto de partida. Puedes cambiarla si no tienes el equipo o no te sientes seguro.", color = Color.Gray)
        val options = assessmentVariations(step.pattern)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { i, option -> Opt(option.second, selectedVariation == i) { selectedVariation = i } }
        }
        Box2 {
            if (step.animation != null) ExAnim(step.animation, Modifier.fillMaxWidth())
            else {
                Text("POSICIÓN DE PLANCHA", color = ORANGE, fontWeight = FontWeight.Black)
                Text("Cabeza ─ hombros ─ cadera ─ talones en una línea. Codos debajo de hombros.")
            }
            step.instructions.forEachIndexed { i, line ->
                Text("${i + 1}. $line", modifier = Modifier.padding(top = 5.dp))
            }
            Text("⚠ ${step.error}", color = ORANGE, modifier = Modifier.padding(top = 8.dp))
        }
        if (step.isTimed) {
            Box2 {
                Text("CRONÓMETRO INTEGRADO", color = ORANGE, fontWeight = FontWeight.Black)
                Text("$seconds / 30 s", fontSize = 34.sp, fontWeight = FontWeight.Black)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { if (timerRunning) { timerRunning = false; completedSeconds = seconds } else { seconds = 0; completedSeconds = 0; timerRunning = true } }, enabled = !timerRunning && seconds < 30) {
                        Text("INICIAR")
                    }
                    OutlinedButton(onClick = { timerRunning = false; completedSeconds = seconds }) { Text("DETENER") }
                    OutlinedButton(onClick = { timerRunning = false; seconds = 0; completedSeconds = 0 }) { Text("REINICIAR") }
                }
                if (completedSeconds > 0 || seconds == 30) Text("Tiempo registrado: ${completedSeconds.coerceAtLeast(seconds)} s")
            }
        } else {
            Field("Repeticiones limpias (0–12)", reps) { reps = it.filter(Char::isDigit).take(2).let { v -> if ((v.toIntOrNull() ?: 0) > 12) "12" else v } }
            Text("¿Cuántas repeticiones más crees que podías hacer?", fontWeight = FontWeight.Bold)
            Text("Si no puedes estimarlo, déjalo sin seleccionar.", color = Color.Gray)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2, 3).forEach { n -> Opt(if (n == 3) "3+" else "$n", rir == n) { rir = n } }
            }
        }
        Text("CONTROL DE SEGURIDAD", color = ORANGE, fontWeight = FontWeight.Black)
        Text("¿Cómo se mantuvo la técnica?", fontWeight = FontWeight.Bold)
        Text("Si no estás seguro, no marques técnica limpia por defecto.", color = Color.Gray)
        Opt("Limpia y controlada", quality == 0, Modifier.fillMaxWidth()) { quality = 0 }
        Opt("Hubo compensaciones", quality == 1, Modifier.fillMaxWidth()) { quality = 1 }
        Opt("Perdí la postura", quality == 2, Modifier.fillMaxWidth()) { quality = 2 }
        Opt("Sentí dolor", painReported, Modifier.fillMaxWidth()) { painReported = !painReported; if (painReported) symptom = null }
        Text("¿Apareció algún síntoma inusual?", fontWeight = FontWeight.Bold)
        Opt("No", symptom == null, Modifier.fillMaxWidth()) { symptom = null }
        Opt("Mareo", symptom == StopReason.DIZZINESS, Modifier.fillMaxWidth()) { symptom = StopReason.DIZZINESS; painReported = false }
        Opt("Falta de aire inusual", symptom == StopReason.BREATHLESSNESS, Modifier.fillMaxWidth()) { symptom = StopReason.BREATHLESSNESS; painReported = false }
        Opt("Detuve la prueba por decisión propia", symptom == StopReason.USER_STOP, Modifier.fillMaxWidth()) { symptom = StopReason.USER_STOP; painReported = false }
        if (step.pattern == MovementPattern.HORIZONTAL_PULL) {
            Opt("No tengo equipo seguro; omitir esta prueba", symptom == StopReason.NOT_AVAILABLE, Modifier.fillMaxWidth()) { symptom = StopReason.NOT_AVAILABLE; painReported = false }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = {
                saveCurrent()
                if (painReported || symptom == StopReason.DIZZINESS || symptom == StopReason.BREATHLESSNESS || index == ASSESSMENT_STEPS.lastIndex) {
                    store.put("level", "0") // frecuencia inicial conservadora; dificultad se ajustará por patrón en M2/M3
                    onDone()
                } else {
                    index++; selectedVariation = 0; reps = ""; quality = -1; painReported = false; symptom = null; rir = -1
                    timerRunning = false; seconds = 0; completedSeconds = 0
                }
            },
            enabled = painReported || symptom == StopReason.DIZZINESS || symptom == StopReason.BREATHLESSNESS || symptom == StopReason.USER_STOP || symptom == StopReason.NOT_AVAILABLE ||
                (if (step.isTimed) completedSeconds > 0 || seconds == 30 else reps.toIntOrNull() != null),
            modifier = Modifier.fillMaxWidth().height(58.dp)
        ) { Text(if (painReported || symptom == StopReason.DIZZINESS || symptom == StopReason.BREATHLESSNESS || index == ASSESSMENT_STEPS.lastIndex) "FINALIZAR EVALUACIÓN" else "GUARDAR Y CONTINUAR", fontWeight = FontWeight.Black) }
        Text("Si aparece dolor, mareo o falta de aire inusual, detén la prueba. Si solo decides parar, registraremos la prueba como incompleta sin penalizarte.", color = Color.Gray)
    }
}

@Composable
fun Resultado(store: Store, onDone: () -> Unit) {
    val patternLabels = listOf(
        MovementPattern.HORIZONTAL_PUSH to "Empuje",
        MovementPattern.SQUAT to "Sentadilla",
        MovementPattern.TRUNK_STABILITY to "Estabilidad del tronco",
        MovementPattern.HIP_HINGE to "Bisagra de cadera",
        MovementPattern.HORIZONTAL_PULL to "Tracción"
    )
    val assessmentSummaries = patternLabels.map { (pattern, label) ->
        val parts = store.get("assessment_${pattern.name}").split("|")
        val decision = when (parts.getOrNull(0)) {
            "REGRESS" -> "Reducir dificultad"
            "HOLD" -> "Mantener punto de partida"
            "PROGRESS" -> "Probar un escalón superior en sesión"
            "REVIEW" -> "Revisión antes de progresar"
            "NOT_ASSESSED" -> "Sin evaluar"
            else -> "Pendiente"
        }
        val currentSchema = parts.size >= 10
        val tested = if (currentSchema) parts.getOrNull(1)?.replace('_', ' ') else "registro anterior"
        val recommended = (if (currentSchema) parts.getOrNull(2) else parts.getOrNull(1))
            ?.takeIf { it.isNotBlank() }?.replace('_', ' ') ?: "sin recomendación"
        val score = if (currentSchema) parts.getOrNull(3) ?: "—" else "—"
        val metric = if (currentSchema && parts.getOrNull(4) == "SECONDS") "s" else "reps"
        val review = if (currentSchema) parts.getOrNull(8) == "true" else parts.getOrNull(3) == "true"
        val detail = when {
            parts.getOrNull(0) == "NOT_ASSESSED" -> "No se asigna dificultad; completar cuando haya equipo seguro"
            review -> "No progresar; revisar seguridad"
            else -> "Siguiente referencia: $recommended"
        }
        if (currentSchema) "$label: $decision · $score $metric · evaluada: $tested. $detail"
        else "$label: $decision · $detail (formato anterior; repetir para completar datos)"
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("PUNTO DE PARTIDA", color = Color.Gray)
        Text("BASE OPERATIVA", fontSize = 34.sp, fontWeight = FontWeight.Black, color = ORANGE)
        Spacer(Modifier.height(12.dp))
        Text("La evaluación registra capacidades por movimiento, no una categoría global. Estas recomendaciones orientan la siguiente sesión; no sustituyen la comprobación de técnica y recuperación.", textAlign = TextAlign.Center, fontSize = 16.sp)
        Spacer(Modifier.height(16.dp))
        Box2 {
            Text("PLAN INICIAL", color = ORANGE, fontWeight = FontWeight.Black)
            Text("Hasta 3 días semanales como punto de partida conservador. La frecuencia y la carga se ajustarán con el rendimiento y la recuperación.")
            Text("RESULTADOS POR PATRÓN", color = ORANGE, fontWeight = FontWeight.Black)
            assessmentSummaries.forEach { Text("• $it", modifier = Modifier.padding(vertical = 4.dp)) }
            Text("Las recomendaciones no cambian automáticamente la rutina heredada. Esa conexión se implementará en los módulos de sesión y progresión.", color = Color.Gray)
            Text("Las metas nutricionales heredadas de V2 siguen en revisión y no deben interpretarse como prescripción definitiva.", color = Color.Gray)
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(60.dp)) {
            Text("ENTRAR AL CUARTEL", fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
fun Main(store: Store, go: (String) -> Unit) {
    val prof = remember { loadProfile(store) }
    val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    val planned = routineFor(prof.level, dow)
    var tab by remember { mutableIntStateOf(0) }
    var screen by remember { mutableStateOf("home") }
    var rk by remember { mutableStateOf(planned ?: "A") }
    var total by remember { mutableIntStateOf(0) }
    var msgs by remember { mutableStateOf(listOf<String>()) }

    Scaffold(
        containerColor = BG,
        bottomBar = {
            if (screen != "exec") NavigationBar(containerColor = Color(0xFF111311)) {
                listOf("🎯" to "Misión", "🍽" to "Hoy", "📖" to "Guía", "👤" to "Perfil")
                    .forEachIndexed { i, (em, l) ->
                        NavigationBarItem(
                            selected = tab == i, onClick = { tab = i },
                            icon = { Text(em, fontSize = 20.sp) }, label = { Text(l) }
                        )
                    }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> when (screen) {
                    "home" -> Home(store, prof, rk, planned, { rk = it }) { screen = "brief" }
                    "brief" -> Brief(rk, store, prof, { screen = "home" }) { screen = "exec" }
                    "exec" -> Exec(ROUTINES.getValue(rk).second, store, prof) { t, m ->
                        total = t; msgs = m; screen = "debrief"
                    }
                    else -> Debrief(total, msgs) { feel ->
                        store.putSet("days", store.getSet("days") + today())
                        store.put("feel_" + today(), feel.toString())
                        screen = "home"
                    }
                }
                1 -> Hoy(store, prof, planned != null)
                2 -> Guia(prof)
                else -> Perfil(prof, go)
            }
        }
    }
}

@Composable
fun Home(store: Store, prof: Profile, rk: String, planned: String?, onPick: (String) -> Unit, onStart: () -> Unit) {
    val days = store.getSet("days")
    val doneToday = today() in days
    val week = remember {
        (6 downTo 0).map { i ->
            val c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -i)
            fmtDate(c) to "DLMMJVS"[c.get(Calendar.DAY_OF_WEEK) - 1].toString()
        }
    }
    Page {
        Text("Buenas, ${prof.alias}", fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text("ESTADO · ${LEVELS[prof.level].uppercase()}", color = ORANGE, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(14.dp))
        Box2 {
            Text(
                when {
                    doneToday -> "✅ Misión de hoy cumplida. ¡Buen trabajo!"
                    planned != null -> "💪 Hoy es día de entrenamiento: ${ROUTINES.getValue(planned).first}"
                    else -> "😴 Hoy toca descanso. Tu cuerpo crece mientras descansas."
                },
                fontSize = 17.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onStart, modifier = Modifier.fillMaxWidth().height(110.dp),
            shape = MaterialTheme.shapes.large
        ) {
            Text(
                (if (planned == null) "ENTRENAR IGUAL\n" else "INICIAR MISIÓN\n") + ROUTINES.getValue(rk).first,
                fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center
            )
        }
        Row(
            Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Rutina:")
            ROUTINES.forEach { (k, v) -> Opt(v.first, rk == k) { onPick(k) } }
        }
        Title("ESTA SEMANA")
        Row(
            Modifier.fillMaxWidth().height(80.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom
        ) {
            week.forEach { (d, l) ->
                val on = d in days
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.width(26.dp).height(if (on) 50.dp else 8.dp).background(if (on) ORANGE else TRACK))
                    Text(l, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("Misiones cumplidas: ${days.size}", fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Brief(rk: String, store: Store, prof: Profile, onBack: () -> Unit, onGo: () -> Unit) {
    val (title, names) = ROUTINES.getValue(rk)
    val exs = names.map { n -> EXS.first { it.name == n } }
    Page {
        Title("BRIEFING: $title")
        exs.forEach { ex ->
            val p = progOf(store, ex.name, prof.level)
            Box2 {
                Text(ex.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("${p.sets} series x ${p.reps} reps · descanso ${p.rest} s · ${LEVELS[p.level]}", color = ORANGE)
                Text(ex.levels[p.level])
            }
        }
        Text("Necesitas: " + exs.map { it.equip }.distinct().joinToString(", "), fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onGo, modifier = Modifier.fillMaxWidth().height(60.dp)) {
            Text("¡A COMBATE!", fontSize = 20.sp, fontWeight = FontWeight.Black)
        }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Volver") }
    }
}

@Composable
fun Exec(names: List<String>, store: Store, prof: Profile, onFinish: (Int, List<String>) -> Unit) {
    val maxSessionSeconds = 75 * 60
    val phases = listOf("BAJA" to 2, "PAUSA" to 1, "SUBE" to 2)
    var ei by remember { mutableIntStateOf(0) }
    var si by remember { mutableIntStateOf(1) }
    var stage by remember { mutableStateOf("ready") }
    var phaseIndex by remember { mutableIntStateOf(0) }
    var phaseRemaining by remember { mutableIntStateOf(2) }
    var repCount by remember { mutableIntStateOf(0) }
    var restRemaining by remember { mutableIntStateOf(0) }
    var sessionSeconds by remember { mutableIntStateOf(0) }
    var quality by remember { mutableStateOf<SetQuality?>(null) }
    var rir by remember { mutableStateOf<Int?>(null) }
    var painReported by remember { mutableStateOf(false) }
    var total by remember { mutableIntStateOf(0) }
    val msgs = remember { mutableStateListOf<String>() }
    val sessionSets = remember(ei) { mutableStateListOf<SetPerformance>() }

    val ex = EXS.first { it.name == names[ei] }
    val prog = progOf(store, ex.name, prof.level)

    LaunchedEffect(sessionSeconds, stage) {
        if (stage != "timeout" && sessionSeconds < maxSessionSeconds) {
            delay(1000)
            sessionSeconds++
            if (sessionSeconds >= maxSessionSeconds) stage = "timeout"
        }
    }

    LaunchedEffect(stage, phaseIndex) {
        if (stage == "working") {
            val duration = phases[phaseIndex].second
            for (remaining in duration downTo 1) {
                phaseRemaining = remaining
                delay(1000)
            }
            if (stage == "working") {
                if (phaseIndex < phases.lastIndex) phaseIndex++ else stage = "confirm"
            }
        }
    }

    LaunchedEffect(stage) {
        if (stage == "rest") {
            while (restRemaining > 0 && stage == "rest") {
                delay(1000)
                restRemaining--
            }
            if (stage == "rest") stage = "ready"
        }
    }

    fun finishMission() = onFinish(total, msgs.toList())

    fun saveSet() {
        val recordedQuality = quality ?: SetQuality.INVALID
        val set = SetPerformance(prog.reps, repCount, recordedQuality, rir, painReported)
        sessionSets.add(set)
        total += repCount
        store.put(
            "session_${today()}_${ex.name}",
            sessionSets.joinToString(";") { item ->
                "${item.plannedReps},${item.completedReps},${item.quality.name},${item.rir ?: ""},${item.painReported}"
            }
        )

        if (painReported) {
            val result = SessionEngine.evaluate(sessionSets)
            store.put("session_decision_${today()}_${ex.name}", result.decision.name)
            msgs.add("${ex.name}: revisión necesaria por dolor. Se detuvo la sesión.")
            stage = "timeout"
            return
        }

        if (si < prog.sets) {
            si++
            repCount = 0
            quality = null
            rir = null
            painReported = false
            phaseIndex = 0
            restRemaining = prog.rest
            stage = if (restRemaining > 0) "rest" else "ready"
            return
        }

        val result = SessionEngine.evaluate(sessionSets)
        store.put("session_decision_${today()}_${ex.name}", result.decision.name)
        if (result.decision == SessionDecision.READY_TO_PROGRESS) {
            store.put("pending_progression_${ex.name}", today())
            msgs.add("${ex.name}: objetivo completado con técnica y margen suficientes; candidato a progresión gradual.")
        } else {
            msgs.add("${ex.name}: ${result.explanation}")
        }

        if (ei + 1 >= names.size) {
            finishMission()
        } else {
            ei++
            si = 1
            repCount = 0
            quality = null
            rir = null
            painReported = false
            phaseIndex = 0
            phaseRemaining = phases[0].second
            restRemaining = prog.rest
            stage = if (restRemaining > 0) "rest" else "ready"
        }
    }

    Page {
        Text("SESIÓN · ${ei + 1}/${names.size} EJERCICIOS · ${sessionSeconds / 60} min", color = Color.Gray)
        LinearProgressIndicator(
            progress = (sessionSeconds.toFloat() / maxSessionSeconds).coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), color = ORANGE, trackColor = TRACK
        )
        Text(ex.name.uppercase(), fontSize = 26.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text("${LEVELS[prog.level]} · ${ex.levels[prog.level]}", color = ORANGE, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Box2 {
            ExAnim(ex.name, Modifier.fillMaxWidth(0.85f).align(Alignment.CenterHorizontally))
            ex.steps.forEachIndexed { i, line -> Text("${i + 1}. $line", modifier = Modifier.padding(top = 4.dp)) }
            Text("⚠ ${ex.mistake}", color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
            Text("Tempo guiado 2-1-2. La app marca el tiempo; no detecta ni verifica tu movimiento.", color = Color.Gray, fontSize = 13.sp)
        }
        when (stage) {
            "ready" -> Box2 {
                Text("SERIE $si/${prog.sets}", color = ORANGE, fontWeight = FontWeight.Black)
                Text("Objetivo: ${prog.reps} repeticiones · descanso ${prog.rest} s")
                Text("¿Estás listo para comenzar? Inicia solo cuando tengas espacio, apoyo y respiración controlados.")
                Button(onClick = { repCount = 0; phaseIndex = 0; phaseRemaining = phases[0].second; stage = "working" }, modifier = Modifier.fillMaxWidth().height(58.dp)) {
                    Text("ESTOY LISTO · INICIAR SERIE", fontWeight = FontWeight.Black)
                }
            }
            "working" -> Box2 {
                Text("SERIE $si/${prog.sets} · REPETICIÓN ${repCount + 1}/${prog.reps}", color = ORANGE, fontWeight = FontWeight.Black)
                Text(phases[phaseIndex].first, fontSize = 34.sp, fontWeight = FontWeight.Black)
                Text("${phaseRemaining} s", fontSize = 48.sp, fontWeight = FontWeight.Black)
                Text("Mantén el control. No aceleres para alcanzar el número.")
                OutlinedButton(onClick = { stage = "review" }, modifier = Modifier.fillMaxWidth()) { Text("TERMINAR SERIE AQUÍ") }
            }
            "confirm" -> Box2 {
                Text("¿Completaste esta repetición con el recorrido y el tempo indicados?", fontWeight = FontWeight.Bold)
                Button(onClick = {
                    repCount++
                    if (repCount >= prog.reps) stage = "review" else { phaseIndex = 0; phaseRemaining = phases[0].second; stage = "working" }
                }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("CONFIRMAR REPETICIÓN") }
                OutlinedButton(onClick = { phaseIndex = 0; phaseRemaining = phases[0].second; stage = "working" }, modifier = Modifier.fillMaxWidth()) { Text("REPETIR CICLO") }
                OutlinedButton(onClick = { stage = "review" }, modifier = Modifier.fillMaxWidth()) { Text("TERMINAR SERIE AQUÍ") }
            }
            "review" -> Box2 {
                Text("REGISTRO DE SERIE $si", color = ORANGE, fontWeight = FontWeight.Black)
                Text("Repeticiones confirmadas: $repCount / ${prog.reps}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("¿Cómo estuvo la técnica?")
                Opt("Limpia y controlada", quality == SetQuality.CLEAN, Modifier.fillMaxWidth()) { quality = SetQuality.CLEAN }
                Opt("Hubo compensaciones", quality == SetQuality.COMPENSATION, Modifier.fillMaxWidth()) { quality = SetQuality.COMPENSATION }
                Opt("Perdí la postura", quality == SetQuality.INVALID, Modifier.fillMaxWidth()) { quality = SetQuality.INVALID }
                Text("¿Cuántas repeticiones más te quedaban?", modifier = Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0, 1, 2, 3).forEach { value -> Opt(if (value == 3) "3+" else "$value", rir == value) { rir = value } }
                }
                Opt("Sentí dolor", painReported, Modifier.fillMaxWidth()) { painReported = !painReported }
                if (painReported) Text("Detén el ejercicio. No continúes con dolor.", color = ORANGE, fontWeight = FontWeight.Bold)
                Button(onClick = { saveSet() }, enabled = quality != null || painReported, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(if (painReported) "GUARDAR Y DETENER SESIÓN" else "GUARDAR SERIE", fontWeight = FontWeight.Black)
                }
            }
            "rest" -> Box2 {
                Text("RECUPERACIÓN", color = ORANGE, fontWeight = FontWeight.Black)
                Text("$restRemaining s", fontSize = 48.sp, fontWeight = FontWeight.Black)
                Text("Respira y espera a recuperar el control. El descanso no es tiempo perdido.")
                OutlinedButton(onClick = { restRemaining = 0; stage = "ready" }, modifier = Modifier.fillMaxWidth()) { Text("YA ESTOY RECUPERADO") }
            }
            "timeout" -> Box2 {
                Text("SESIÓN DETENIDA", color = ORANGE, fontWeight = FontWeight.Black)
                Text("Se alcanzó el límite de 75 minutos o la sesión se detuvo por seguridad.")
                Button(onClick = { finishMission() }, modifier = Modifier.fillMaxWidth()) { Text("FINALIZAR Y GUARDAR RESUMEN") }
            }
        }
    }
}

@Composable
fun Debrief(total: Int, msgs: List<String>, onDone: (Int) -> Unit) {
    var feel by remember { mutableIntStateOf(0) }
    Page {
        Title("DEBRIEFING")
        Text("Hoy confirmaste $total repeticiones con el tempo guiado.", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (msgs.any { it.contains("candidato a progresión") }) Text("🏅 Hay un ejercicio candidato a progresión; el ajuste se revisará en el módulo de planificación.", fontSize = 16.sp, color = ORANGE)
        Spacer(Modifier.height(8.dp))
        msgs.forEach { Text("• $it") }
        Spacer(Modifier.height(16.dp))
        Text("¿Cómo te sentiste hoy?", fontSize = 18.sp)
        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
            listOf("😫", "😕", "😐", "🙂", "💪").forEachIndexed { i, em ->
                TextButton(onClick = { feel = i + 1 }) { Text(em, fontSize = if (feel == i + 1) 40.sp else 28.sp) }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { onDone(feel) }, modifier = Modifier.fillMaxWidth().height(60.dp)) {
            Text("FINALIZAR MISIÓN", fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
    }
}

// ---------- Comida: diario guiado ----------
fun parseLog(s: String): Map<String, Int> =
    s.split(";").mapNotNull {
        val p = it.split("=")
        if (p.size == 2) p[0] to (p[1].toIntOrNull() ?: 0) else null
    }.toMap()

fun encLog(m: Map<String, Int>) = m.filter { it.value > 0 }.entries.joinToString(";") { "${it.key}=${it.value}" }

@Composable
fun Hoy(store: Store, prof: Profile, training: Boolean) {
    val base = targets(prof)
    val t = if (training) base else base.copy(kcal = (base.kcal * 0.92).roundToInt())
    var log by remember { mutableStateOf(parseLog(store.get("log:" + today()))) }
    var eaten by remember { mutableStateOf(store.getSet("meals:" + today())) }
    var shift by remember { mutableIntStateOf(0) }
    var emergency by remember { mutableStateOf(false) }
    var cat by remember { mutableIntStateOf(0) }

    fun bump(name: String, d: Int) {
        val n = ((log[name] ?: 0) + d).coerceAtLeast(0)
        log = log + (name to n)
        store.put("log:" + today(), encLog(log))
    }

    val doy = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
    val menu = when {
        emergency -> MENU_EMERG
        training -> MENUS_TRAIN[(doy + shift) % MENUS_TRAIN.size]
        else -> MENUS_REST[(doy + shift) % MENUS_REST.size]
    }
    val kcal = FOODS.sumOf { (log[it.name] ?: 0) * it.kcal }
    val prot = FOODS.sumOf { (log[it.name] ?: 0) * it.prot }
    val water = log["Agua"] ?: 0

    Page {
        Text(
            if (training) "HOY ES DÍA DE ENTRENAMIENTO 💪" else "HOY ES DÍA DE DESCANSO 😴",
            fontSize = 22.sp, fontWeight = FontWeight.Black, color = ORANGE
        )
        Text(
            if (training) "Come bien para rendir y recuperarte. Tu meta es la de siempre."
            else "Mismo nivel de proteína, un poco menos de energía.",
            color = Color.Gray
        )
        Box2 {
            Text("LO QUE LLEVAS HOY", fontWeight = FontWeight.Black)
            Bar("Energía", kcal, t.kcal, "kcal")
            Bar("Proteína", prot, t.prot, "g")
            Bar("Agua", water, 8, "vasos")
        }

        Title("MENÚ SUGERIDO: ${menu.title}")
        menu.meals.forEach { ml ->
            val key = menu.title + ":" + ml.name
            val on = key in eaten
            Box2 {
                Text(ml.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                ml.items.forEach { (n, q) ->
                    val f = foodOf(n)
                    Text("• $q × ${f.name} (${f.unit})", color = if (on) Color.Gray else Color.White)
                }
                Spacer(Modifier.height(6.dp))
                if (on) OutlinedButton(onClick = {
                    ml.items.forEach { (n, q) -> bump(n, -q) }
                    eaten = eaten - key; store.putSet("meals:" + today(), eaten)
                }) { Text("✔ Lo comí (deshacer)") }
                else Button(onClick = {
                    ml.items.forEach { (n, q) -> bump(n, q) }
                    eaten = eaten + key; store.putSet("meals:" + today(), eaten)
                }) { Text("Lo comí") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { shift++ }) { Text("Otro menú") }
            Opt("Sin presupuesto", emergency) { emergency = !emergency }
        }

        Title("¿COMISTE OTRA COSA?")
        Text("Toca + por cada porción. Los $ indican el costo.", color = Color.Gray)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CATS.forEachIndexed { i, c -> Opt(c, cat == i) { cat = i } }
        }
        FOODS.filter { it.cat == cat }.forEach { f ->
            val q = log[f.name] ?: 0
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.name + "  " + cost(f.cost), fontWeight = FontWeight.Bold)
                    Text("${f.unit} · ${f.kcal} kcal · ${f.prot} g prot", fontSize = 12.sp, color = Color.Gray)
                }
                OutlinedButton(
                    onClick = { bump(f.name, -1) }, enabled = q > 0,
                    contentPadding = PaddingValues(0.dp), modifier = Modifier.size(42.dp)
                ) { Text("−", fontSize = 20.sp) }
                Text("$q", fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                Button(
                    onClick = { bump(f.name, 1) },
                    contentPadding = PaddingValues(0.dp), modifier = Modifier.size(42.dp)
                ) { Text("+", fontSize = 20.sp) }
            }
        }
    }
}

// ---------- Guía de raciones ----------
@Composable
fun Guia(prof: Profile) {
    val t = targets(prof)
    val palmas = (t.prot / 25.0).roundToInt()
    val punos = (t.carb / 40.0).roundToInt()
    val pulgares = (t.fat / 14.0).roundToInt()
    Page {
        Title("TU RACIÓN DIARIA")
        Box2 {
            Text("${t.kcal} kcal al día", fontSize = 28.sp, fontWeight = FontWeight.Black, color = ORANGE)
            Text(
                "Es la energía que necesitas hoy con tu peso, tu nivel (${LEVELS[prof.level]}) y tu objetivo (${GOALS[prof.goal].lowercase()}). " +
                    "Aquí no pesas nada: usas tu mano y tazas."
            )
        }
        Title("LAS TRES MEDIDAS")
        Box2 {
            Text("🖐 PROTEÍNA: $palmas palmas al día (${t.prot} g)", fontWeight = FontWeight.Black)
            Text("1 palma ≈ 3 huevos, o 1 presa de pollo, o 1 filete del tamaño de tu mano, o 1 lata de atún.")
            Text("Sirve para construir y reparar músculo.", color = Color.Gray)
        }
        Box2 {
            Text("✊ CARBOHIDRATOS: $punos puños al día (${t.carb} g)", fontWeight = FontWeight.Black)
            Text("1 puño ≈ 1 taza de arroz o pasta cocida, o 1 papa mediana, o 2 tortillas.")
            Text("Son tu gasolina: te dan fuerza para entrenar.", color = Color.Gray)
        }
        Box2 {
            Text("👍 GRASAS: $pulgares pulgares al día (${t.fat} g)", fontWeight = FontWeight.Black)
            Text("1 pulgar ≈ 1 cucharada de aceite, o 1 puñado de maní, o ½ aguacate.")
            Text("Ayudan a tus hormonas y te dejan satisfecho.", color = Color.Gray)
        }
        Title("CÓMO REPARTIRLO")
        Box2 {
            Text("Si comes 4 veces al día, cada comida lleva más o menos:")
            Text(
                "${(palmas / 4.0).roundToInt().coerceAtLeast(1)} palmas · ${(punos / 4.0).roundToInt().coerceAtLeast(1)} puños · " +
                    "${(pulgares / 4.0).roundToInt().coerceAtLeast(1)} pulgar(es)",
                fontWeight = FontWeight.Bold
            )
            Text("Más verduras y fruta, las que quieras.", color = Color.Gray)
        }
        Title("EL TRUEQUE (PARA AHORRAR)")
        Box2 {
            listOf(
                "Pechuga → muslo o cadera de pollo: más barato y con más sabor.",
                "150 g de pollo → 3 huevos, o 1 lata pequeña de atún.",
                "Carne → lentejas o frijoles con arroz: proteína barata y completa.",
                "Arroz → papa, yuca o plátano cocido.",
                "Gaseosa o jugo con azúcar → agua o café negro.",
                "Mancuernas → botellas con arena en una bolsa bien amarrada."
            ).forEach { Text("• $it", modifier = Modifier.padding(vertical = 3.dp)) }
        }
        Title("BEBIDAS")
        Box2 {
            Text("Toma 8 vasos de agua al día. El café negro y el agua son gratis en calorías.")
            Text("La gaseosa y el jugo con azúcar suman 100 a 120 kcal por vaso sin darte proteína: mejor evitarlos.", color = Color.Gray)
        }
    }
}

@Composable
fun Perfil(prof: Profile, go: (String) -> Unit) {
    Page {
        Title("PERFIL")
        Box2 {
            Text(prof.alias, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text("Estado: ${LEVELS[prof.level]}", color = ORANGE, fontWeight = FontWeight.Bold)
            Text("${prof.age} años · ${prof.w} kg · ${prof.h} cm · ${if (prof.male) "hombre" else "mujer"}")
            Text("Objetivo: ${GOALS[prof.goal].lowercase()}")
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { go("ficha") }, modifier = Modifier.fillMaxWidth()) { Text("Actualizar mis datos") }
        OutlinedButton(onClick = { go("pruebas") }, modifier = Modifier.fillMaxWidth()) { Text("Repetir evaluación física") }
        Text(
            "Todo se guarda en tu teléfono. La app no usa internet.",
            color = Color.Gray, modifier = Modifier.padding(top = 16.dp)
        )
    }
}
