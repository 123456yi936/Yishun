package com.facealarm.domain

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.policy.LivenessChallenge
import com.facealarm.domain.policy.LivenessPolicy
import com.facealarm.domain.policy.LivenessResult
import com.facealarm.domain.policy.LivenessSample
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class LivenessPolicyTest {

    private fun sample(ts: Long, openness: Double = 0.9): LivenessSample =
        LivenessSample(ts, openness, openness, 0.0, 2.0, 0.0, 0.05)

    @Test
    fun emptySamplesTimeout() {
        val result = LivenessPolicy.evaluate(LivenessChallenge.Blink, emptyList())
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.LivenessTimeout, result.reason)
    }

    @Test
    fun notPassedAt5999msIsLivenessFailed() {
        val result = LivenessPolicy.evaluate(
            LivenessChallenge.Blink,
            listOf(sample(0), sample(5_999)),
        )
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.LivenessFailed, result.reason)
    }

    @Test
    fun notPassedAt6000msIsTimeout() {
        val result = LivenessPolicy.evaluate(
            LivenessChallenge.Blink,
            listOf(sample(0), sample(6_000)),
        )
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.LivenessTimeout, result.reason)
    }

    @Test
    fun blinkPassesWithCloseAndReopen() {
        val result = LivenessPolicy.evaluate(
            LivenessChallenge.Blink,
            listOf(sample(0, 0.9), sample(500, 0.2), sample(1_200, 0.9)),
        )
        assertIs<LivenessResult.Passed>(result)
    }

    @Test
    fun turnHeadPassesAtTenDegreesAndFailsBelow() {
        fun turn(ts: Long, yaw: Double): LivenessSample =
            LivenessSample(ts, 0.9, 0.9, yaw, 2.0, 0.0, 0.05)
        assertIs<LivenessResult.Passed>(
            LivenessPolicy.evaluate(LivenessChallenge.TurnHead, listOf(turn(0, 0.0), turn(500, 10.0))),
        )
        assertIs<LivenessResult.Failed>(
            LivenessPolicy.evaluate(LivenessChallenge.TurnHead, listOf(turn(0, 0.0), turn(500, 9.0))),
        )
    }

    @Test
    fun turnHeadPassesWithEnoughYaw() {
        fun turn(ts: Long, yaw: Double): LivenessSample =
            LivenessSample(ts, 0.9, 0.9, yaw, 2.0, 0.0, 0.05)
        val result = LivenessPolicy.evaluate(
            LivenessChallenge.TurnHead,
            listOf(turn(0, -10.0), turn(500, 10.0)),
        )
        assertIs<LivenessResult.Passed>(result)
    }

    @Test
    fun photoVetoFailsOnHighHighlight() {
        fun bright(ts: Long): LivenessSample =
            LivenessSample(ts, 0.9, 0.9, 0.0, 2.0, 0.9, 0.05)
        val result = LivenessPolicy.evaluate(
            LivenessChallenge.TurnHead,
            listOf(bright(0), bright(500)),
        )
        assertIs<LivenessResult.Failed>(result)
        assertEquals(FailureReason.LivenessFailed, result.reason)
    }
}