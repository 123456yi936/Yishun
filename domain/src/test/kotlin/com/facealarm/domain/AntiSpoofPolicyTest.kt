package com.facealarm.domain

import com.facealarm.domain.policy.AntiSpoofPolicy
import com.facealarm.domain.policy.SpoofFeatures
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AntiSpoofPolicyTest {

    @Test
    fun normalFaceNotSuspected() {
        assertFalse(AntiSpoofPolicy.isSuspected(SpoofFeatures(0.10, 0.10, 0.02, 0.05)))
    }

    @Test
    fun highMoireSuspected() {
        assertTrue(AntiSpoofPolicy.isSuspected(SpoofFeatures(0.50, 0.10, 0.02, 0.05)))
    }

    @Test
    fun highHighlightSuspected() {
        assertTrue(AntiSpoofPolicy.isSuspected(SpoofFeatures(0.10, 0.80, 0.02, 0.05)))
    }

    @Test
    fun blueBiasSuspected() {
        assertTrue(AntiSpoofPolicy.isSuspected(SpoofFeatures(0.10, 0.10, 0.30, 0.05)))
    }

    @Test
    fun invalidFeaturesNotSuspected() {
        assertFalse(AntiSpoofPolicy.isSuspected(SpoofFeatures(0.9, 0.9, 0.9, 0.9, valid = false)))
    }
}