package com.facealarm.platform.ml

import android.graphics.PointF
import android.graphics.RectF
import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.policy.LivenessSample
import com.facealarm.domain.policy.QualityVerdict

data class DetectedFace(
    val box: RectF,
    val leftEye: PointF?,
    val rightEye: PointF?,
    val nose: PointF?,
    val mouthLeft: PointF?,
    val mouthRight: PointF?,
    val eyeOpenLeft: Double,
    val eyeOpenRight: Double,
    val eulerX: Double,
    val eulerY: Double,
    val eulerZ: Double,
    val trackingId: Int?,
    val smiling: Double = 0.0,
) {
    val landmarkPointCount: Int
        get() = listOfNotNull(leftEye, rightEye, nose, mouthLeft, mouthRight).size
}

data class ProcessedFrame(
    val atMs: Long,
    val faceCount: Int,
    val quality: QualityVerdict,
    val qualityInput: com.facealarm.domain.policy.FaceQualityInput,
    val embedding: FloatArray?,
    val liveness: LivenessSample?,
    val faceAreaRatio: Double,
)

interface FaceEmbedder {
    val displayName: String
    val isDeepModel: Boolean
    val embeddingDim: Int
    fun embed(bitmap: android.graphics.Bitmap, face: DetectedFace): FloatArray?
    fun close()
}

class FaceProcessingUnavailable(val reason: FailureReason) : Exception(reason.message())