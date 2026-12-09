package com.facealarm.domain.policy

import kotlin.math.abs
import kotlin.math.roundToInt

object CalibrationTable {
    const val COS_STAR: Double = 0.42
    const val SLOPE_BELOW_STAR: Double = 200.0
    const val SLOPE_ABOVE_STAR: Double = 120.0
    const val REFERENCE_PERCENT: Double = 80.0
    const val MIN_PERCENT: Double = 0.0
    const val MAX_PERCENT: Double = 100.0
    const val EXPECTED_DIM: Int = 192

    fun defaultProfile(): CalibrationProfile = CalibrationProfile(
        cosStar = COS_STAR,
        slopeBelowStar = SLOPE_BELOW_STAR,
        slopeAboveStar = SLOPE_ABOVE_STAR,
        referencePercent = REFERENCE_PERCENT,
    )
}

class ModelContractViolation(message: String) : IllegalArgumentException(message)

object SimilarityScorer {

    /**
     * 余弦 → 展示分（0–100）。锚点固定：cosStar 恒映射到 referencePercent，不随运行时阈值漂移，
     * 从而同一余弦在任何阈值下展示分一致、历史记录可比。参数由 CalibrationProfile 提供，便于实测校准。
     */
    fun scorePercent(cosine: Double, profile: CalibrationProfile = CalibrationProfile.default()): Double {
        val clampedCos = cosine.coerceIn(-1.0, 1.0)
        val raw = if (clampedCos <= profile.cosStar) {
            profile.referencePercent - (profile.cosStar - clampedCos) * profile.slopeBelowStar
        } else {
            profile.referencePercent + (clampedCos - profile.cosStar) * profile.slopeAboveStar
        }
        return raw.coerceIn(CalibrationTable.MIN_PERCENT, CalibrationTable.MAX_PERCENT)
    }

    fun isPass(
        cosine: Double,
        thresholdPercent: Int,
        profile: CalibrationProfile = CalibrationProfile.default(),
    ): Boolean = VerificationThresholdPolicy.isPass(scorePercent(cosine, profile), thresholdPercent)

    fun cosine(a: FloatArray, b: FloatArray): Double {
        if (a.size != b.size) throw ModelContractViolation("特征维度不一致：${a.size} vs ${b.size}")
        if (a.size < 64) {
            throw ModelContractViolation("特征维度过小：${a.size}")
        }
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            val x = a[i].toDouble()
            val y = b[i].toDouble()
            dot += x * y
            na += x * x
            nb += y * y
        }
        if (na <= 0.0 || nb <= 0.0) throw ModelContractViolation("特征向量未归一化或全零")
        val cos = dot / (kotlin.math.sqrt(na) * kotlin.math.sqrt(nb))
        return cos.coerceIn(-1.0, 1.0)
    }

    fun percentToDisplay(percent: Double?): String =
        percent?.let { "${it.roundToInt()}%" } ?: "—"

    fun approximatelyEqual(a: Double, b: Double, epsilon: Double = 1e-6): Boolean = abs(a - b) < epsilon
}