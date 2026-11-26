package com.facealarm.domain.policy

/**
 * 不可绕过的核心门槛。UI、通知、数据库约束三层共同校验，任何层都不得提供运行时覆盖入口。
 */
object VerificationPolicy {
    const val STOP_SIMILARITY_THRESHOLD_PERCENT: Int = 80
    const val FORCE_CLOSE_AFTER_MS: Long = 300_000L
    const val VERIFY_LATENCY_BUDGET_MS: Long = 1_500L
    const val LIVENESS_TIMEOUT_MS: Long = 6_000L
    const val MISSED_TRIGGER_AFTER_MS: Long = 30 * 60 * 1000L
    const val RECORD_RETENTION_DAYS: Int = 90
    const val RING_WATCHDOG_INTERVAL_MS: Long = 60_000L
}