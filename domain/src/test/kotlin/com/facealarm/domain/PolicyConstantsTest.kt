package com.facealarm.domain

import com.facealarm.domain.policy.VerificationPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PolicyConstantsTest {

    @Test
    fun defaultThresholdIsEighty() {
        assertEquals(80, VerificationPolicy.DEFAULT_STOP_THRESHOLD_PERCENT)
    }

    @Test
    fun thresholdRangeIsSixtyToNinetyFive() {
        assertEquals(60, VerificationPolicy.MIN_STOP_THRESHOLD_PERCENT)
        assertEquals(95, VerificationPolicy.MAX_STOP_THRESHOLD_PERCENT)
    }

    @Test
    fun forceCloseGateIsFiveMinutes() {
        assertEquals(300_000L, VerificationPolicy.FORCE_CLOSE_AFTER_MS)
    }

    @Test
    fun verifyBudgetWithinRequirement() {
        assertTrue(VerificationPolicy.VERIFY_LATENCY_BUDGET_MS <= 1_500L)
    }

    @Test
    fun captureWindowIsFiveSecondsAndBelowLivenessTimeout() {
        assertEquals(5_000L, VerificationPolicy.CAPTURE_WINDOW_MS)
        assertTrue(VerificationPolicy.CAPTURE_WINDOW_MS < VerificationPolicy.LIVENESS_TIMEOUT_MS)
    }

    @Test
    fun retentionIsNinetyDays() {
        assertEquals(90, VerificationPolicy.RECORD_RETENTION_DAYS)
    }
}