package com.facealarm.domain.policy

import kotlin.math.abs
import kotlin.math.roundToInt

object CalibrationTable {
    const val COS_STAR: Double = 0.42
    const val SLOPE_BELOW_STAR: Double = 35.0
    const val SLOPE_ABOVE_STAR: Double = 120.0
    const val MIN_PERCENT: Double = 0.0
    const val MAX_PERCENT: Double = 100.0
    const val EXPECTED_DIM: Int = 192
}

class ModelContractViolation(message: String) : IllegalArgumentException(message)

object SimilarityScorer {

    fun scorePercent(cosine: Double): Double {
        val clampedCos = cosine.coerceIn(-1.0, 1.0)
        val raw = if (clampedCos <= CalibrationTable.COS_STAR) {
            VerificationPolicy.STOP_SIMILARITY_THRESHOLD_PERCENT -
                (CalibrationTable.COS_STAR - clampedCos) * CalibrationTable.SLOPE_BELOW_STAR
        } else {
            VerificationPolicy.STOP_SIMILARITY_THRESHOLD_PERCENT +
                (clampedCos - CalibrationTable.COS_STAR) * CalibrationTable.SLOPE_ABOVE_STAR
        }
        return raw.coerceIn(CalibrationTable.MIN_PERCENT, CalibrationTable.MAX_PERCENT)
    }

    fun isPass(cosine: Double): Boolean =
        scorePercent(cosine) >= VerificationPolicy.STOP_SIMILARITY_THRESHOLD_PERCENT &&
            cosine >= CalibrationTable.COS_STAR

    fun cosine(a: FloatArray, b: FloatArray): Double {
        if (a.size != b.size) throw ModelContractViolation("特征维度不一致：${a.size} vs ${b.size}")
        if (a.size != CalibrationTable.EXPECTED_DIM) {
            throw ModelContractViolation("特征维度必须为 192，实际 ${a.size}")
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