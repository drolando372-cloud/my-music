package com.cuartel.app.domain

/** Evaluación funcional por patrón; no produce una etiqueta global de prestigio. */
enum class MovementPattern { HORIZONTAL_PUSH, VERTICAL_PUSH, SQUAT, HIP_HINGE, HORIZONTAL_PULL, VERTICAL_PULL, TRUNK_STABILITY }
enum class Quality { CLEAN, COMPENSATION, INVALID }
enum class AssessmentMetric { REPETITIONS, SECONDS }
enum class StopReason { TARGET_REACHED, FORM_BREAKDOWN, PAIN, DIZZINESS, BREATHLESSNESS, USER_STOP, NOT_AVAILABLE }
enum class AssessmentDecision { REGRESS, HOLD, PROGRESS, REVIEW, NOT_ASSESSED }

data class MovementAssessment(
    val pattern: MovementPattern,
    val variationId: String,
    val testedVariationIndex: Int,
    val score: Int,
    val metric: AssessmentMetric = AssessmentMetric.REPETITIONS,
    val quality: Quality,
    val rirEstimate: Int?,
    val stopReason: StopReason,
    val painReported: Boolean = false,
    val completedAtEpochMs: Long
)

data class AssessmentResult(
    val pattern: MovementPattern,
    val decision: AssessmentDecision,
    val recommendedVariationId: String,
    val confidence: Float,
    val requiresReview: Boolean,
    val explanation: String
)

/**
 * Recommends one step relative to the exact variation tested. A high score on an easy
 * variation cannot magically classify the user as advanced across unrelated patterns.
 */
object AssessmentEngine {
    fun evaluate(
        assessment: MovementAssessment,
        orderedVariationIds: List<String>,
        thresholds: List<Int> = listOf(5, 8, 12)
    ): AssessmentResult {
        require(orderedVariationIds.isNotEmpty()) { "Se requiere al menos una variante" }
        require(thresholds.size == 3 && thresholds.first() > 0 && thresholds.zipWithNext().all { it.first < it.second }) {
            "Los umbrales deben ser tres valores crecientes"
        }
        require(assessment.testedVariationIndex in orderedVariationIds.indices) { "Variante evaluada fuera del catálogo" }
        require(assessment.variationId == orderedVariationIds[assessment.testedVariationIndex]) { "La variante registrada no coincide" }
        require(assessment.score >= 0) { "La puntuación no puede ser negativa" }
        require(assessment.rirEstimate == null || assessment.rirEstimate in 0..5) { "RIR debe estar entre 0 y 5" }
        require(assessment.metric != AssessmentMetric.SECONDS || assessment.rirEstimate == null) {
            "Una prueba cronometrada no debe registrar RIR"
        }
        require(assessment.metric != AssessmentMetric.SECONDS || assessment.pattern == MovementPattern.TRUNK_STABILITY) {
            "La métrica de segundos solo está habilitada para estabilidad del tronco"
        }
        require(assessment.metric != AssessmentMetric.REPETITIONS || assessment.pattern != MovementPattern.TRUNK_STABILITY) {
            "La estabilidad del tronco debe evaluarse en segundos"
        }

        val unsafe = assessment.painReported || assessment.stopReason == StopReason.PAIN ||
            assessment.stopReason == StopReason.DIZZINESS || assessment.stopReason == StopReason.BREATHLESSNESS
        val qualityBreakdown = assessment.quality != Quality.CLEAN || assessment.stopReason == StopReason.FORM_BREAKDOWN
        val lowReserve = assessment.rirEstimate != null && assessment.rirEstimate < 2
        val nextIndex: Int
        val decision: AssessmentDecision
        val explanation: String

        when {
            assessment.stopReason == StopReason.NOT_AVAILABLE -> {
                decision = AssessmentDecision.NOT_ASSESSED
                nextIndex = assessment.testedVariationIndex
                explanation = "No se realizó la prueba por falta de equipo seguro. No se infiere capacidad ni se modifica la dificultad."
            }
            assessment.stopReason == StopReason.USER_STOP -> {
                decision = AssessmentDecision.HOLD
                nextIndex = assessment.testedVariationIndex
                explanation = "Prueba detenida voluntariamente. No se interpreta como falta de capacidad ni se aumenta la dificultad."
            }
            unsafe -> {
                decision = AssessmentDecision.REVIEW
                nextIndex = (assessment.testedVariationIndex - 1).coerceAtLeast(0)
                explanation = "Detener la progresión y revisar dolor o síntomas. No repetir esta prueba hasta aclararlo."
            }
            qualityBreakdown || lowReserve || assessment.score < thresholds[0] -> {
                decision = if (assessment.testedVariationIndex > 0) AssessmentDecision.REGRESS else AssessmentDecision.HOLD
                nextIndex = (assessment.testedVariationIndex - 1).coerceAtLeast(0)
                explanation = "Reducir dificultad o practicar la variante actual con más control y margen."
            }
            assessment.score >= thresholds[2] && (assessment.rirEstimate == null || assessment.rirEstimate >= 2) -> {
                decision = if (assessment.testedVariationIndex < orderedVariationIds.lastIndex) AssessmentDecision.PROGRESS else AssessmentDecision.HOLD
                nextIndex = (assessment.testedVariationIndex + 1).coerceAtMost(orderedVariationIds.lastIndex)
                explanation = "La prueba permite probar el siguiente escalón en una sesión normal; no se consolida hasta repetirlo con buena técnica."
            }
            else -> {
                decision = AssessmentDecision.HOLD
                nextIndex = assessment.testedVariationIndex
                explanation = "Mantener esta variante y consolidar repeticiones limpias antes de subir dificultad."
            }
        }

        val confidence = when {
            assessment.stopReason == StopReason.NOT_AVAILABLE -> 0f
            unsafe -> 0.25f
            assessment.quality == Quality.CLEAN && assessment.rirEstimate != null -> 0.8f
            assessment.quality == Quality.CLEAN -> 0.65f
            else -> 0.4f
        }
        return AssessmentResult(
            assessment.pattern, decision, orderedVariationIds[nextIndex], confidence,
            unsafe, explanation
        )
    }
}
