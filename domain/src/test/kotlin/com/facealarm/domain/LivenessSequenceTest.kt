package com.facealarm.domain

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.policy.LivenessAction
import com.facealarm.domain.policy.LivenessPolicy
import com.facealarm.domain.policy.LivenessResult
import com.facealarm.domain.policy.LivenessSample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class LivenessSequenceTest {

    private fun sample(
        ts: Long,
        eulerY: Double = 0.0,
        open: Double = 1.0,
        spoof: Boolean = false,
        parallaxValid: Boolean = true,
    ): LivenessSample = LivenessSample(
        timestampMs = ts,
        eyeOpenLeft = open,
        eyeOpenRight = open,
        eulerY = eulerY,
        parallaxPx = 2.0,
        highlightRatio = 0.0,
        moireHighFreqEnergy = 0.05,
        spoofSuspected = spoof,
        parallaxValid = parallaxValid,
    )

    @Test
    fun sequenceRejectsSuspectedSpoof() {
        val samples = listOf(
            sample(0, spoof = true),
            sample(200, spoof = true),
        )
        val result = LivenessPolicy.evaluateSequence(
            listOf(LivenessAction.TURN_LEFT, LivenessAction.BLINK),
            samples,
        )
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.SuspectedSpoof, result.reason)
    }

    @Test
    fun sequencePassesWithActionsAndParallax() {
        val samples = listOf(
            sample(0),
            sample(200, eulerY = -12.0),
            sample(400, eulerY = -12.0),
        )
        val result = LivenessPolicy.evaluateSequence(listOf(LivenessAction.TURN_LEFT), samples)
        assertIs<LivenessResult.Passed>(result)
    }

    @Test
    fun sequenceRejectsWhenNoValidParallax() {
        val samples = listOf(
            sample(0, parallaxValid = false),
            sample(200, eulerY = -12.0, parallaxValid = false),
        )
        val result = LivenessPolicy.evaluateSequence(listOf(LivenessAction.TURN_LEFT), samples)
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.SuspectedSpoof, result.reason)
    }
}