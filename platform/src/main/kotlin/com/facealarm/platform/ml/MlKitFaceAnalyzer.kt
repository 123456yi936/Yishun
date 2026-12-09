package com.facealarm.platform.ml

import android.graphics.Bitmap
import android.graphics.PointF
import android.graphics.RectF
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark

/**
 * bundled 版 ML Kit：模型随 APK 打包，不依赖 Google Play 服务。
 */
class MlKitFaceAnalyzer {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.12f)
            .build(),
    )

    fun detect(bitmap: Bitmap): List<DetectedFace> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val faces = Tasks.await(detector.process(image))
        return faces.map { it.toDetected() }
    }

    fun close() {
        runCatching { detector.close() }
    }

    private fun Face.toDetected(): DetectedFace {
        val left = getLandmark(FaceLandmark.LEFT_EYE)?.position
        val right = getLandmark(FaceLandmark.RIGHT_EYE)?.position
        return DetectedFace(
            box = RectF(boundingBox),
            leftEye = left,
            rightEye = right,
            nose = getLandmark(FaceLandmark.NOSE_BASE)?.position,
            mouthLeft = getLandmark(FaceLandmark.MOUTH_LEFT)?.position,
            mouthRight = getLandmark(FaceLandmark.MOUTH_RIGHT)?.position,
            eyeOpenLeft = leftEyeOpenProbability?.toDouble() ?: 1.0,
            eyeOpenRight = rightEyeOpenProbability?.toDouble() ?: 1.0,
            eulerX = headEulerAngleX.toDouble(),
            eulerY = headEulerAngleY.toDouble(),
            eulerZ = headEulerAngleZ.toDouble(),
            trackingId = trackingId,
            smiling = smilingProbability?.toDouble() ?: 0.0,
        )
    }
}

internal fun Float.unwrap(): Double = toDouble()

internal fun RectF.expand(ratio: Float): RectF {
    val dx = width() * ratio
    val dy = height() * ratio
    return RectF(left - dx, top - dy, right + dx, bottom + dy)
}

internal fun PointF.toArray(): FloatArray = floatArrayOf(x, y)