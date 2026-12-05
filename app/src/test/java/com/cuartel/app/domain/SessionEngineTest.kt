package com.cuartel.app.domain

import org.junit.Assert.*
import org.junit.Test

class SessionEngineTest {
    private fun set(reps: Int = 8, quality: SetQuality = SetQuality.CLEAN, rir: Int? = 3, pain: Boolean = false) =
        SetPerformance(8, reps, quality, rir, pain)

    @Test fun allCleanTargetSetsWithThreeRirAllowProgressionSuggestion() {
        val result = SessionEngine.evaluate(listOf(set(), set(), set()))
        assertEquals(SessionDecision.READY_TO_PROGRESS, result.decision)
        assertEquals(3, result.completedSets)
        assertEquals(24, result.totalReps)
    }

    @Test fun missingRirNeverTriggersProgression() {
        assertEquals(SessionDecision.HOLD, SessionEngine.evaluate(listOf(set(rir = null))).decision)
    }

    @Test fun compensationHoldsProgression() {
        assertEquals(SessionDecision.HOLD, SessionEngine.evaluate(listOf(set(quality = SetQuality.COMPENSATION))).decision)
    }

    @Test fun incompleteSetHoldsProgression() {
        assertEquals(SessionDecision.HOLD, SessionEngine.evaluate(listOf(set(reps = 5))).decision)
    }

    @Test fun painRequiresReview() {
        assertEquals(SessionDecision.REVIEW, SessionEngine.evaluate(listOf(set(pain = true))).decision)
    }

    @Test fun invalidRepCountIsRejected() {
        try {
            SessionEngine.evaluate(listOf(SetPerformance(8, 9, SetQuality.CLEAN, 3)))
            fail("Expected invalid rep count rejection")
        } catch (_: IllegalArgumentException) { }
    }
}
