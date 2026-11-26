package com.facealarm.domain

import com.facealarm.domain.policy.VerificationPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PolicyConstantsTest {

    @Test
    fun stopThresholdIsEighty() {
        assertEquals(80, VerificationPolicy.STOP_SIMILARITY_THRESHOLD_PERCENT)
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
    fun retentionIsNinetyDays() {
        assertEquals(90, VerificationPolicy.RECORD_RETENTION_DAYS)
    }
}