package com.facealarm.domain.policy

import com.facealarm.domain.model.FailureReason
import kotlin.math.abs

sealed interface LivenessChallenge {
    data object Blink : LivenessChallenge
    data object TurnHead : LivenessChallenge
}

data class LivenessSample(
    val timestampMs: Long,
    val eyeOpenLeft: Double,
    val eyeOpenRight: Double,
    val eulerY: Double,
    val parallaxPx: Double,
    val highlightRatio: Double,
    val moireHighFreqEnergy: Double,
    val backgroundShiftPx: Double = 0.0,
)

sealed interface LivenessResult {
    data object Passed : LivenessResult
    data class Failed(val reason: FailureReason) : LivenessResult
}

object LivenessPolicy {

    const val BLINK_OPEN_HIGH = 0.7
    const val BLINK_CLOSED_LOW = 0.3
    const val BLINK_REOPEN = 0.6
    const val BLINK_WINDOW_MS = 1_200L
    const val TURN_HEAD_MIN_DEGREES = 15.0
    const val MIN_PARALLAX_PX = 1.8
    const val MAX_HIGHLIGHT_RATIO = 0.62
    const val MAX_MOIRE_ENERGY = 0.35
    const val MIN_SAMPLES_FOR_PARALLAX = 3

    fun evaluate(challenge: LivenessChallenge, samples: List<LivenessSample>): LivenessResult {
        if (samples.isEmpty()) return LivenessResult.Failed(FailureReason.LivenessTimeout)

        val span = samples.last().timestampMs - samples.first().timestampMs
        if (span > VerificationPolicy.LIVENESS_TIMEOUT_MS) {
            return LivenessResult.Failed(FailureReason.LivenessTimeout)
        }

        strongVeto(samples)?.let { return LivenessResult.Failed(it) }

        val passed = when (challenge) {
            LivenessChallenge.Blink -> detectBlink(samples)
            LivenessChallenge.TurnHead -> detectTurnHead(samples)
        }

        if (!passed) {
            return if (span >= VerificationPolicy.LIVENESS_TIMEOUT_MS) {
                LivenessResult.Failed(FailureReason.LivenessTimeout)
            } else {
                LivenessResult.Failed(FailureReason.LivenessFailed)
            }
        }

        if (!parallaxOk(samples)) return LivenessResult.Failed(FailureReason.LivenessFailed)
        return LivenessResult.Passed
    }

    private fun strongVeto(samples: List<LivenessSample>): FailureReason? {
        val avgHighlight = samples.map { it.highlightRatio }.average()
        if (avgHighlight > MAX_HIGHLIGHT_RATIO) return FailureReason.LivenessFailed
        val avgMoire = samples.map { it.moireHighFreqEnergy }.average()
        if (avgMoire > MAX_MOIRE_ENERGY) return FailureReason.LivenessFailed
        return null
    }

    private fun parallaxOk(samples: List<LivenessSample>): Boolean {
        if (samples.size < MIN_SAMPLES_FOR_PARALLAX) return false
        return samples.maxOf { it.parallaxPx } >= MIN_PARALLAX_PX
    }

    private fun detectBlink(samples: List<LivenessSample>): Boolean {
        var lowest = Double.MAX_VALUE
        var lowestAt = -1L
        var openedThenClosed = false

        for (sample in samples) {
            val openness = (sample.eyeOpenLeft + sample.eyeOpenRight) / 2.0
            if (!openedThenClosed && openness > BLINK_OPEN_HIGH) {
                openedThenClosed = true
                lowest = openness
            } else if (openedThenClosed && openness < lowest) {
                lowest = openness
                lowestAt = sample.timestampMs
            }
        }
        if (!openedThenClosed || lowest > BLINK_CLOSED_LOW) return false

        val reopenWindowEnd = lowestAt + BLINK_WINDOW_MS
        return samples.any { sample ->
            sample.timestampMs in (lowestAt + 1)..reopenWindowEnd &&
                (sample.eyeOpenLeft + sample.eyeOpenRight) / 2.0 > BLINK_REOPEN
        }
    }

    private fun detectTurnHead(samples: List<LivenessSample>): Boolean {
        val ys = samples.map { it.eulerY }
        val spread = (ys.maxOrNull() ?: 0.0) - (ys.minOrNull() ?: 0.0)
        return abs(spread) >= TURN_HEAD_MIN_DEGREES
    }
}