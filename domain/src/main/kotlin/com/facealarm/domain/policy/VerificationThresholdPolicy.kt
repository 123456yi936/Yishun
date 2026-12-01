package com.facealarm.domain.policy

import com.facealarm.domain.model.DomainError
import com.facealarm.domain.model.DomainResult

/**
 * 停铃判定的唯一入口：所有“相似度 vs 阈值”的比较都必须经由此处，禁止散落比较。
 * 阈值由领域服务从配置源读取后传入，UI 不得直接指定。
 */
object VerificationThresholdPolicy {

    fun isPass(similarityPercent: Double, thresholdPercent: Int): Boolean =
        similarityPercent >= thresholdPercent

    fun requireInRange(value: Int): DomainResult<Int> =
        if (value in VerificationPolicy.MIN_STOP_THRESHOLD_PERCENT..VerificationPolicy.MAX_STOP_THRESHOLD_PERCENT) {
            DomainResult.Ok(value)
        } else {
            DomainResult.Err(DomainError.InvalidThreshold)
        }

    fun isInRange(value: Int): Boolean =
        value in VerificationPolicy.MIN_STOP_THRESHOLD_PERCENT..VerificationPolicy.MAX_STOP_THRESHOLD_PERCENT
}