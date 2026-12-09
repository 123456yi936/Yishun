package com.facealarm.domain

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.policy.ActionSequenceEvaluator
import com.facealarm.domain.policy.LivenessAction
import com.facealarm.domain.policy.LivenessResult
import com.facealarm.domain.policy.LivenessSample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ActionSequenceEvaluatorTest {

    private fun sample(
        ts: Long,
        eulerY: Double = 0.0,
        eulerX: Double = 0.0,
        open: Double = 1.0,
        smile: Double = 0.0,
    ): LivenessSample = LivenessSample(
        timestampMs = ts,
        eyeOpenLeft = open,
        eyeOpenRight = open,
        eulerY = eulerY,
        parallaxPx = 2.0,
        highlightRatio = 0.0,
        moireHighFreqEnergy = 0.05,
        eulerX = eulerX,
        smiling = smile,
    )

    @Test
    fun passesWhenActionsInOrder() {
        val samples = listOf(
            sample(0),
            sample(200, eulerY = -12.0),
            sample(400, eulerY = -12.0),
            sample(600, open = 0.1),
        )
        val result = ActionSequenceEvaluator.evaluate(
            listOf(LivenessAction.TURN_LEFT, LivenessAction.BLINK),
            samples,
        )
        assertIs<LivenessResult.Passed>(result)
    }

    @Test
    fun failsWhenActionsWrongOrder() {
        val samples = listOf(
            sample(0, open = 0.1),
            sample(300, eulerY = -12.0),
        )
        val result = ActionSequenceEvaluator.evaluate(
            listOf(LivenessAction.TURN_LEFT, LivenessAction.BLINK),
            samples,
        )
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.ActionNotCompleted, result.reason)
    }

    @Test
    fun failsWhenActionMissing() {
        val samples = listOf(sample(0), sample(200, eulerY = -12.0))
        val result = ActionSequenceEvaluator.evaluate(
            listOf(LivenessAction.TURN_LEFT, LivenessAction.BLINK),
            samples,
        )
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.ActionNotCompleted, result.reason)
    }

    @Test
    fun smileCountsForMouthAction() {
        val samples = listOf(sample(0), sample(300, smile = 0.8))
        assertIs<LivenessResult.Passed>(
            ActionSequenceEvaluator.evaluate(listOf(LivenessAction.SMILE_OR_OPEN_MOUTH), samples),
        )
    }
}