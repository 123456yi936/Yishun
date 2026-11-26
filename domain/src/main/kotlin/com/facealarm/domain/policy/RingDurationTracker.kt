package com.facealarm.domain.policy

/**
 * 双时钟累计：elapsed = 已结算累计 + (当前单调时钟 - 本段起点)。
 * 暂停/恢复不清零，进程重启后用持久化值兜底，取 max 防止倒退。
 */
class RingDurationTracker(
    private var accumulatedMs: Long = 0L,
    private var segmentStartMonoMs: Long? = null,
) {

    fun start(nowMonoMs: Long) {
        if (segmentStartMonoMs == null) segmentStartMonoMs = nowMonoMs
    }

    fun resume(nowMonoMs: Long) {
        if (segmentStartMonoMs == null) segmentStartMonoMs = nowMonoMs
    }

    fun pause(nowMonoMs: Long): Long {
        val start = segmentStartMonoMs ?: return accumulatedMs
        val delta = (nowMonoMs - start).coerceAtLeast(0L)
        accumulatedMs += delta
        segmentStartMonoMs = null
        return accumulatedMs
    }

    fun elapsedMs(nowMonoMs: Long): Long {
        val seg = segmentStartMonoMs?.let { (nowMonoMs - it).coerceAtLeast(0L) } ?: 0L
        return accumulatedMs + seg
    }

    fun accumulatedMs(): Long = accumulatedMs

    fun segmentStart(): Long? = segmentStartMonoMs

    fun isForceCloseUnlocked(nowMonoMs: Long): Boolean =
        elapsedMs(nowMonoMs) >= VerificationPolicy.FORCE_CLOSE_AFTER_MS

    fun restoreFromPersisted(persistedMs: Long, nowMonoMs: Long) {
        accumulatedMs = maxOf(accumulatedMs, persistedMs.coerceAtLeast(0L))
        segmentStartMonoMs = nowMonoMs
    }

    fun snapshot(nowMonoMs: Long): RingDurationSnapshot =
        RingDurationSnapshot(
            accumulatedMs = pause(nowMonoMs),
            segmentStartMonoMs = null,
            capturedAtEpochMs = nowMonoMs,
        )
}

data class RingDurationSnapshot(
    val accumulatedMs: Long,
    val segmentStartMonoMs: Long?,
    val capturedAtEpochMs: Long,
) {
    fun isForceCloseUnlocked(): Boolean =
        accumulatedMs >= VerificationPolicy.FORCE_CLOSE_AFTER_MS
}