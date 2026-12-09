package com.facealarm.domain.policy

/**
 * 相似度标定档：把「余弦 → 展示百分比」的映射参数外置，便于真机实测后校准，
 * 而不改动判定入口。默认档与内置 CalibrationTable 一致。
 */
data class CalibrationProfile(
    val cosStar: Double,
    val slopeBelowStar: Double,
    val slopeAboveStar: Double,
    val referencePercent: Double,
) {
    companion object {
        fun default(): CalibrationProfile = CalibrationTable.defaultProfile()
    }
}