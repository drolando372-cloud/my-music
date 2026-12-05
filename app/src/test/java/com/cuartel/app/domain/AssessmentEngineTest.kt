package com.cuartel.app.domain

import org.junit.Assert.*
import org.junit.Test

class AssessmentEngineTest {
    private val variants = listOf("wall", "incline", "floor", "decline")
    private fun assessment(score: Int, index: Int = 1, quality: Quality = Quality.CLEAN, rir: Int? = 3,
                           stop: StopReason = StopReason.TARGET_REACHED, pain: Boolean = false) =
        MovementAssessment(MovementPattern.HORIZONTAL_PUSH, variants[index], index, score,
            AssessmentMetric.REPETITIONS, quality, rir, stop, pain, 1L)

    @Test fun painAlwaysRequestsReviewAndRegressesOneStep() {
        val result = AssessmentEngine.evaluate(assessment(12, index = 2, pain = true), variants)
        assertEquals(AssessmentDecision.REVIEW, result.decision)
        assertTrue(result.requiresReview)
        assertEquals("incline", result.recommendedVariationId)
    }

    @Test fun dizzinessRequestsReview() {
        val result = AssessmentEngine.evaluate(assessment(8, stop = StopReason.DIZZINESS), variants)
        assertEquals(AssessmentDecision.REVIEW, result.decision)
    }

    @Test fun unusualBreathlessnessRequestsReview() {
        val result = AssessmentEngine.evaluate(assessment(6, stop = StopReason.BREATHLESSNESS), variants)
        assertEquals(AssessmentDecision.REVIEW, result.decision)
        assertTrue(result.requiresReview)
    }

    @Test fun voluntaryStopHoldsWithoutPunishingUser() {
        val result = AssessmentEngine.evaluate(assessment(3, stop = StopReason.USER_STOP), variants)
        assertEquals(AssessmentDecision.HOLD, result.decision)
        assertFalse(result.requiresReview)
        assertEquals("incline", result.recommendedVariationId)
    }


    @Test fun unavailableEquipmentDoesNotInferAbilityOrProgress() {
        val result = AssessmentEngine.evaluate(assessment(0, stop = StopReason.NOT_AVAILABLE), variants)
        assertEquals(AssessmentDecision.NOT_ASSESSED, result.decision)
        assertFalse(result.requiresReview)
        assertEquals("incline", result.recommendedVariationId)
    }

    @Test fun poorQualityCannotEarnProgression() {
        val result = AssessmentEngine.evaluate(assessment(12, quality = Quality.COMPENSATION), variants)
        assertEquals(AssessmentDecision.REGRESS, result.decision)
        assertFalse(result.requiresReview)
        assertEquals("wall", result.recommendedVariationId)
    }

    @Test fun lowReserveRequestsRegression() {
        val result = AssessmentEngine.evaluate(assessment(12, rir = 0), variants)
        assertEquals(AssessmentDecision.REGRESS, result.decision)
    }

    @Test fun formBreakdownDoesNotBecomeMedicalReview() {
        val result = AssessmentEngine.evaluate(assessment(12, quality = Quality.INVALID), variants)
        assertEquals(AssessmentDecision.REGRESS, result.decision)
        assertFalse(result.requiresReview)
    }

    @Test fun twelveCleanRepsMaySuggestOnlyOneStepUp() {
        val result = AssessmentEngine.evaluate(assessment(12, index = 1), variants)
        assertEquals(AssessmentDecision.PROGRESS, result.decision)
        assertEquals("floor", result.recommendedVariationId)
    }

    @Test fun middleRangeKeepsCurrentVariation() {
        val result = AssessmentEngine.evaluate(assessment(8, index = 1), variants)
        assertEquals(AssessmentDecision.HOLD, result.decision)
        assertEquals("incline", result.recommendedVariationId)
    }

    @Test fun timedHoldUsesSecondsThresholds() {
        val timed = MovementAssessment(MovementPattern.TRUNK_STABILITY, "standard", 2, 30,
            AssessmentMetric.SECONDS, Quality.CLEAN, null, StopReason.TARGET_REACHED, false, 1L)
        val result = AssessmentEngine.evaluate(timed, listOf("incline", "knees", "standard", "long"), listOf(10, 20, 30))
        assertEquals(AssessmentDecision.PROGRESS, result.decision)
        assertEquals("long", result.recommendedVariationId)
    }

    @Test fun timedTestCannotCarryRir() {
        val invalid = MovementAssessment(MovementPattern.TRUNK_STABILITY, "standard", 2, 30,
            AssessmentMetric.SECONDS, Quality.CLEAN, 2, StopReason.TARGET_REACHED, false, 1L)
        assertThrows(IllegalArgumentException::class.java) {
            AssessmentEngine.evaluate(invalid, listOf("incline", "knees", "standard", "long"), listOf(10, 20, 30))
        }
    }

    @Test fun repetitionsAreNotAcceptedForTrunkStability() {
        val invalid = MovementAssessment(MovementPattern.TRUNK_STABILITY, "standard", 2, 10,
            AssessmentMetric.REPETITIONS, Quality.CLEAN, 2, StopReason.TARGET_REACHED, false, 1L)
        assertThrows(IllegalArgumentException::class.java) {
            AssessmentEngine.evaluate(invalid, listOf("incline", "knees", "standard", "long"))
        }
    }

    @Test fun mismatchedVariationIndexIsRejected() {
        val mismatched = MovementAssessment(MovementPattern.HORIZONTAL_PUSH, "incline", 2, 12,
            AssessmentMetric.REPETITIONS, Quality.CLEAN, 3, StopReason.TARGET_REACHED, false, 1L)
        assertThrows(IllegalArgumentException::class.java) { AssessmentEngine.evaluate(mismatched, variants) }
    }
}
