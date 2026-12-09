package com.facealarm.domain.policy

import com.facealarm.domain.model.FailureReason

data class FaceQualityInput(
    val faceCount: Int,
    val brightness: Double,
    val blurLaplacianVariance: Double,
    val faceAreaRatio: Double,
    val landmarkConfidence: Double,
)

sealed interface QualityVerdict {
    data object Ok : QualityVerdict
    data class Rejected(val reason: FailureReason) : QualityVerdict
}

object QualityGate {

    // v1.3：进一步放宽真人误拒（保留无人/多脸硬拒与亮度上限）
    const val MIN_BRIGHTNESS = 0.08
    const val MAX_BRIGHTNESS = 0.95
    const val MIN_BLUR_VARIANCE = 12.0
    const val MIN_FACE_AREA_RATIO = 0.05
    const val MIN_LANDMARK_CONFIDENCE = 0.40

    fun check(input: FaceQualityInput): QualityVerdict {
        if (input.faceCount == 0) return QualityVerdict.Rejected(FailureReason.FaceNotDetected)
        if (input.faceCount > 1) return QualityVerdict.Rejected(FailureReason.MultipleFaces)
        if (input.brightness < MIN_BRIGHTNESS || input.brightness > MAX_BRIGHTNESS) {
            return QualityVerdict.Rejected(FailureReason.LowLight)
        }
        if (input.blurLaplacianVariance < MIN_BLUR_VARIANCE) {
            return QualityVerdict.Rejected(FailureReason.Blurred)
        }
        if (input.faceAreaRatio < MIN_FACE_AREA_RATIO) {
            return QualityVerdict.Rejected(FailureReason.TooFar)
        }
        if (input.landmarkConfidence < MIN_LANDMARK_CONFIDENCE) {
            return QualityVerdict.Rejected(FailureReason.Occluded)
        }
        return QualityVerdict.Ok
    }
}