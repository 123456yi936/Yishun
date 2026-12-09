package com.facealarm.domain.model

data class Alarm(
    val id: AlarmId,
    val hour: Int,
    val minute: Int,
    val label: String,
    val repeat: RepeatRule,
    val enabled: Boolean,
    val nextTriggerAtEpochMs: Long?,
    val lastResult: LastResult = LastResult.NONE,
    val templateVersion: Int = 0,
    val soundUri: String? = null,
) {
    val timeOfDayMinutes: Int get() = hour * 60 + minute
    val displayTime: String get() = "%02d:%02d".format(hour, minute)
    val displayLabel: String get() = label.ifBlank { displayTime }
}

enum class LastResult { NONE, PASSED, REJECTED, FORCED_CLOSE, MISSED }

data class AlarmDraft(
    val id: AlarmId? = null,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val repeat: RepeatRule = RepeatRule.Daily,
    val soundUri: String? = null,
)

data class FaceTemplate(
    val id: TemplateId,
    val version: Int,
    val createdAtEpochMs: Long,
    val qualityPassed: Boolean,
    val embeddingDim: Int,
    val blobName: String,
    val featureSchemaVersion: Int = 1,
)

sealed interface TemplateState {
    data class Available(val template: FaceTemplate, val embedding: FloatArray) : TemplateState
    data object Missing : TemplateState
    data class Unreadable(val reason: String) : TemplateState
}

enum class SessionState {
    TRIGGERED,
    RINGING_LOCKED,
    RINGING_UNLOCKED,
    VERIFIED,
    FORCE_CLOSED,
    CANCELLED,
}

data class RingingSession(
    val id: SessionId,
    val alarmId: AlarmId,
    val state: SessionState,
    val templateVersionAtStart: Int,
    val accumulatedRingMs: Long,
    val segmentStartMonoMs: Long?,
    val startedWallMs: Long,
    val lastResumeWallMs: Long,
)

enum class Conclusion { PASSED, REJECTED, FORCED_CLOSE, MISSED }

enum class FailureReason {
    FaceNotDetected,
    MultipleFaces,
    LowLight,
    Blurred,
    TooFar,
    Occluded,
    LivenessFailed,
    LivenessTimeout,
    SuspectedSpoof,
    ActionNotCompleted,
    SimilarityBelowThreshold,
    TemplateChanged,
    CameraUnavailable,
    ModelUnavailable,
    ;

    fun message(): String = when (this) {
        FaceNotDetected -> "未检测到人脸，请正对镜头"
        MultipleFaces -> "画面中出现多张人脸，请独自入镜"
        LowLight -> "光线不足或过曝，请调整光线"
        Blurred -> "画面模糊，请保持稳定"
        TooFar -> "人脸太小，请靠近镜头"
        Occluded -> "面部被遮挡或角度过大，请正对镜头"
        LivenessFailed -> "未通过活体检测，请用本人面部验证"
        LivenessTimeout -> "活体检测超时，请重新验证"
        SuspectedSpoof -> "疑似照片或屏幕翻拍，请用本人面部真实拍摄"
        ActionNotCompleted -> "未按提示完成动作，请按屏幕提示依次完成"
        SimilarityBelowThreshold -> "相似度未达停铃阈值，请本人验证"
        TemplateChanged -> "本人模板已更换，请重新验证"
        CameraUnavailable -> "相机不可用，请检查权限"
        ModelUnavailable -> "设备不支持人脸比对"
    }
}

data class VerificationRecord(
    val id: RecordId,
    val alarmId: AlarmId,
    val sessionId: SessionId,
    val occurredAtEpochMs: Long,
    val conclusion: Conclusion,
    val similarityPercent: Double?,
    val failureReason: FailureReason?,
    val ringElapsedMs: Long,
    val stoppedAtEpochMs: Long?,
    val thresholdPercent: Int = 80,
)

enum class AlarmEventType {
    ALARM_CREATED,
    ALARM_UPDATED,
    ALARM_DELETED,
    TEMPLATE_SAVED,
    TEMPLATE_CLEARED,
    RINGING_STARTED,
    VERIFICATION_PASSED,
    VERIFICATION_REJECTED,
    FORCED_CLOSED,
    SCHEDULE_REPAIRED,
    EXACT_ALARM_UNAVAILABLE,
    MISSED_TRIGGER,
    CLOCK_ANOMALY,
    LOG_REDACTION_HIT,
    RETENTION_PURGED,
    THRESHOLD_CHANGED,
    SPOOF_REJECTED,
    ACTION_NOT_COMPLETED,
}

data class AlarmEvent(
    val type: AlarmEventType,
    val atEpochMs: Long,
    val alarmId: Long? = null,
    val sessionId: Long? = null,
    val numericValue: Long? = null,
    val detail: String? = null,
)