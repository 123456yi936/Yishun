package com.facealarm.domain.policy

/**
 * 核心门槛常量。
 *
 * 注意：停铃相似度阈值自 v1.1.0 起改为“用户可配置”，运行时值从 ThresholdConfigRepository 读取；
 * 此处 STOP_SIMILARITY_THRESHOLD_PERCENT 仅作默认值语义保留，不再用于运行时判定。
 * 其余门槛（5 分钟强关、比对预算、活体超时、采集窗口、留存）保持不可配置。
 */
object VerificationPolicy {
    const val DEFAULT_STOP_THRESHOLD_PERCENT: Int = 80
    const val MIN_STOP_THRESHOLD_PERCENT: Int = 60
    const val MAX_STOP_THRESHOLD_PERCENT: Int = 95

    @Deprecated("运行时阈值请使用 ThresholdConfigRepository.current()")
    const val STOP_SIMILARITY_THRESHOLD_PERCENT: Int = 80

    const val FORCE_CLOSE_AFTER_MS: Long = 300_000L
    const val VERIFY_LATENCY_BUDGET_MS: Long = 1_500L
    const val LIVENESS_TIMEOUT_MS: Long = 6_000L

    /** v1.2：人脸采集窗口（录入与响铃验证均适用），必须小于活体超时上限。 */
    const val CAPTURE_WINDOW_MS: Long = 5_000L

    const val MISSED_TRIGGER_AFTER_MS: Long = 30 * 60 * 1000L
    const val RECORD_RETENTION_DAYS: Int = 90
    const val RING_WATCHDOG_INTERVAL_MS: Long = 60_000L
}