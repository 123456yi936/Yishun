package com.facealarm.domain.model

sealed class DomainError(val message: String) {
    data object TemplateMissing : DomainError("请先录入本人人脸模板")
    data object TemplateUnreadable : DomainError("人脸模板已损坏，请重新录入")
    data object ConflictSameMinute : DomainError("同一时刻已存在启用的闹钟")
    data object ExpiredOneShot : DomainError("单次闹钟的时间已过期")
    data object LabelBlank : DomainError("标签不能全部为空白")
    data object LabelTooLong : DomainError("标签最多 20 个字")
    data object InvalidTime : DomainError("请选择有效的时间")
    data object ForceCloseNotAllowed : DomainError("响铃未满 5 分钟，无法放弃本次唤醒")
    data object TemplateChanged : DomainError("本人模板已更换，请重新验证")
    data object TemplateQualityFailed : DomainError("人脸采集质量不达标，请重新采集")
    data object ModelUnavailable : DomainError("设备不支持人脸比对（模型缺失）")
    data object CameraUnavailable : DomainError("相机不可用，请检查权限")
    data object ScheduleFailed : DomainError("闹钟排期失败，请重试")
    data object InvalidThreshold : DomainError("停铃阈值需在 60–95 之间")
    data object ThresholdChangeUnconfirmed : DomainError("修改停铃阈值需要二次确认")
    data class VerificationFailed(val reason: FailureReason, val similarityPercent: Double?) :
        DomainError(reason.message())
}

sealed interface DomainResult<out T> {
    data class Ok<T>(val value: T) : DomainResult<T>
    data class Err(val error: DomainError) : DomainResult<Nothing>
}

fun <T> DomainResult<T>.getOrNull(): T? = when (this) {
    is DomainResult.Ok<*> -> {
        @Suppress("UNCHECKED_CAST")
        val typed = value as T
        typed
    }
    is DomainResult.Err -> null
}

fun <T> DomainResult<T>.errorOrNull(): DomainError? = (this as? DomainResult.Err)?.error