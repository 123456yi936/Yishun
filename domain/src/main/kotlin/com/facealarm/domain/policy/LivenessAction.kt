package com.facealarm.domain.policy

import com.facealarm.domain.model.FailureReason

enum class LivenessAction {
    TURN_LEFT,
    TURN_RIGHT,
    BLINK,
    SMILE_OR_OPEN_MOUTH,
    HEAD_UP,
    ;

    fun label(): String = when (this) {
        TURN_LEFT -> "向左转头"
        TURN_RIGHT -> "向右转头"
        BLINK -> "眨眼"
        SMILE_OR_OPEN_MOUTH -> "张嘴或微笑"
        HEAD_UP -> "抬头"
    }
}

/**
 * 随机动作序列判定：要求每个动作在样本序列中发生，且满足时间先后顺序。
 * 预录视频无法响应随机顺序，从而被拦截。
 */
object ActionSequenceEvaluator {

    const val TURN_DEG = 8.0
    const val TILT_DEG = 8.0
    const val BLINK_CLOSED = 0.3
    const val SMILE_HIGH = 0.6

    fun evaluate(actions: List<LivenessAction>, samples: List<LivenessSample>): LivenessResult {
        if (samples.isEmpty()) return LivenessResult.Failed(FailureReason.LivenessTimeout)
        if (actions.isEmpty()) return LivenessResult.Passed
        val firstTimes = actions.map { firstSatisfiedAt(it, samples) }
        if (firstTimes.any { it == null }) return LivenessResult.Failed(FailureReason.ActionNotCompleted)
        for (i in 1 until firstTimes.size) {
            val prev = firstTimes[i - 1] ?: return LivenessResult.Failed(FailureReason.ActionNotCompleted)
            val cur = firstTimes[i] ?: return LivenessResult.Failed(FailureReason.ActionNotCompleted)
            if (cur <= prev) return LivenessResult.Failed(FailureReason.ActionNotCompleted)
        }
        return LivenessResult.Passed
    }

    private fun firstSatisfiedAt(action: LivenessAction, samples: List<LivenessSample>): Long? = when (action) {
        LivenessAction.TURN_LEFT -> samples.firstOrNull { it.eulerY <= -TURN_DEG }?.timestampMs
        LivenessAction.TURN_RIGHT -> samples.firstOrNull { it.eulerY >= TURN_DEG }?.timestampMs
        LivenessAction.BLINK -> samples.firstOrNull {
            (it.eyeOpenLeft + it.eyeOpenRight) / 2.0 < BLINK_CLOSED
        }?.timestampMs
        LivenessAction.SMILE_OR_OPEN_MOUTH -> samples.firstOrNull { it.smiling >= SMILE_HIGH }?.timestampMs
        LivenessAction.HEAD_UP -> samples.firstOrNull { it.eulerX >= TILT_DEG }?.timestampMs
    }
}