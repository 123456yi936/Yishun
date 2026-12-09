package com.facealarm.domain.policy

/**
 * 反欺骗图像特征（在降采样图上计算，成本低）。
 * - moireEnergy：高频/摩尔纹能量，屏幕翻拍通常偏高
 * - highlightRatio：高光像素占比，照片/屏幕反光偏高
 * - blueBias：蓝通道相对红通道偏高，屏幕偏色
 * - flatness：灰度梯度方差，平面照片/屏幕偏“平”
 */
data class SpoofFeatures(
    val moireEnergy: Double,
    val highlightRatio: Double,
    val blueBias: Double,
    val flatness: Double,
    val valid: Boolean = true,
)

object AntiSpoofPolicy {
    const val MAX_MOIRE = 0.35
    const val MAX_HIGHLIGHT = 0.62
    const val MAX_BLUE_BIAS = 0.15

    fun isSuspected(features: SpoofFeatures): Boolean {
        if (!features.valid) return false
        return features.moireEnergy > MAX_MOIRE ||
            features.highlightRatio > MAX_HIGHLIGHT ||
            features.blueBias > MAX_BLUE_BIAS
    }
}