package com.facealarm.domain

import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult
import com.facealarm.domain.policy.VerificationThresholdPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class VerificationThresholdPolicyTest {

    @Test
    fun passAtExactThreshold() {
        assertTrue(VerificationThresholdPolicy.isPass(80.0, 80))
        assertTrue(VerificationThresholdPolicy.isPass(70.0, 70))
    }

    @Test
    fun failBelowThreshold() {
        assertFalse(VerificationThresholdPolicy.isPass(79.9, 80))
        assertFalse(VerificationThresholdPolicy.isPass(85.0, 90))
    }

    @Test
    fun rangeAcceptsSixtyToNinetyFive() {
        assertEquals(DomainResult.Ok(60), VerificationThresholdPolicy.requireInRange(60))
        assertEquals(DomainResult.Ok(95), VerificationThresholdPolicy.requireInRange(95))
        assertEquals(DomainResult.Ok(80), VerificationThresholdPolicy.requireInRange(80))
    }

    @Test
    fun rangeRejectsOutOfBounds() {
        assertIs<DomainResult.Err>(VerificationThresholdPolicy.requireInRange(59))
        assertIs<DomainResult.Err>(VerificationThresholdPolicy.requireInRange(96))
        val err = VerificationThresholdPolicy.requireInRange(59) as DomainResult.Err
        assertEquals(DomainError.InvalidThreshold, err.error)
    }

    @Test
    fun isInRangeMatchesBounds() {
        assertTrue(VerificationThresholdPolicy.isInRange(60))
        assertTrue(VerificationThresholdPolicy.isInRange(95))
        assertFalse(VerificationThresholdPolicy.isInRange(59))
        assertFalse(VerificationThresholdPolicy.isInRange(96))
    }
}