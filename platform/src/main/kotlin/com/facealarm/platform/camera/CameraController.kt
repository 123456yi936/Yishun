package com.facealarm.platform.camera

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.policy.AntiSpoofPolicy
import com.facealarm.domain.policy.BackgroundMotionEstimator
import com.facealarm.domain.policy.FaceQualityInput
import com.facealarm.domain.policy.LivenessSample
import com.facealarm.domain.policy.ParallaxEstimator
import com.facealarm.domain.policy.QualityGate
import com.facealarm.domain.policy.QualityVerdict
import com.facealarm.domain.policy.SpoofFeatures
import com.facealarm.platform.ml.DetectedFace
import com.facealarm.platform.ml.FaceEmbedder
import com.facealarm.platform.ml.MlKitFaceAnalyzer
import com.facealarm.platform.ml.ProcessedFrame
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.abs

class CameraController(
    private val context: Context,
    private val embedder: FaceEmbedder,
) {

    private val analyzer = MlKitFaceAnalyzer()
    private val executor = Executors.newSingleThreadExecutor()
    private val processing = AtomicBoolean(false)
    private val frames = ArrayDeque<ProcessedFrame>()
    private val lock = Any()
    private var provider: ProcessCameraProvider? = null
    private var bound = false

    // CV-08：真实视差所需的上一帧背景灰度与上一帧人脸中心（降采样坐标）
    private var lastGray: IntArray? = null
    private var lastFaceCenter: Pair<Double, Double>? = null

    val embedderName: String get() = embedder.displayName
    val isDeepModel: Boolean get() = embedder.isDeepModel
    val embeddingDim: Int get() = embedder.embeddingDim

    fun start(owner: LifecycleOwner, previewView: PreviewView) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val cameraProvider = future.get()
                provider = cameraProvider
                val preview = androidx.camera.core.Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(640, 480))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { proxy -> analyze(proxy) }
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
                bound = true
            }.onFailure { Log.w(TAG, "camera bind failed", it) }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun analyze(proxy: ImageProxy) {
        if (!processing.compareAndSet(false, true)) {
            proxy.close()
            return
        }
        try {
            val bitmap = proxy.toBitmap()
            val at = System.currentTimeMillis()
            val faces = analyzer.detect(bitmap)
            val width = bitmap.width
            val height = bitmap.height
            val frameArea = (width.toDouble() * height).coerceAtLeast(1.0)

            if (faces.isEmpty()) {
                push(
                    ProcessedFrame(
                        atMs = at,
                        faceCount = 0,
                        quality = QualityVerdict.Rejected(FailureReason.FaceNotDetected),
                        qualityInput = FaceQualityInput(0, 0.0, 0.0, 0.0, 0.0),
                        embedding = null,
                        liveness = null,
                        faceAreaRatio = 0.0,
                    ),
                )
                lastFaceCenter = null
            } else {
                val face = faces.first()
                val areaRatio = (face.box.width().toDouble() * face.box.height()) / frameArea
                val brightness = brightnessOf(bitmap, face)
                val sharpness = sharpnessOf(bitmap)
                val input = FaceQualityInput(
                    faceCount = faces.size,
                    brightness = brightness,
                    blurLaplacianVariance = sharpness,
                    faceAreaRatio = areaRatio,
                    landmarkConfidence = if (face.landmarkPointCount >= 4) 1.0 else 0.2,
                )
                val verdict = QualityGate.check(input)
                val embedding = if (verdict == QualityVerdict.Ok && faces.size == 1) {
                    embedder.embed(bitmap, face)
                } else {
                    null
                }

                // CV-08 A1：真实反欺骗图像特征
                val spoof = computeSpoof(bitmap, face)
                val spoofSuspected = AntiSpoofPolicy.isSuspected(spoof)

                // CV-08 A2：真实深度视差（人脸关键点位移 vs 背景块匹配位移）
                val gray = downscaleGray(bitmap, PARALLAX_W, PARALLAX_H)
                val centerScaled = faceCenterScaled(face, width, height)
                var parallaxPx = 0.0
                var parallaxValid = false
                val prevGray = lastGray
                val prevCenter = lastFaceCenter
                if (prevGray != null && prevCenter != null) {
                    val shift = BackgroundMotionEstimator.estimateShift(prevGray, gray, PARALLAX_W, PARALLAX_H)
                    if (shift != null) {
                        parallaxPx = ParallaxEstimator.relativeParallaxPx(
                            centerScaled.first - prevCenter.first,
                            centerScaled.second - prevCenter.second,
                            shift.first.toDouble(),
                            shift.second.toDouble(),
                        )
                        parallaxValid = true
                    }
                }
                lastGray = gray
                lastFaceCenter = centerScaled

                push(
                    ProcessedFrame(
                        atMs = at,
                        faceCount = faces.size,
                        quality = verdict,
                        qualityInput = input,
                        embedding = embedding,
                        liveness = LivenessSample(
                            timestampMs = at,
                            eyeOpenLeft = face.eyeOpenLeft,
                            eyeOpenRight = face.eyeOpenRight,
                            eulerY = face.eulerY,
                            parallaxPx = parallaxPx,
                            highlightRatio = spoof.highlightRatio,
                            moireHighFreqEnergy = spoof.moireEnergy,
                            eulerX = face.eulerX,
                            smiling = face.smiling,
                            spoofSuspected = spoofSuspected,
                            parallaxValid = parallaxValid,
                        ),
                        faceAreaRatio = areaRatio,
                    ),
                )
            }
            bitmap.recycle()
        } catch (t: Throwable) {
            Log.w(TAG, "frame analyze failed", t)
        } finally {
            processing.set(false)
            proxy.close()
        }
    }

    private fun push(frame: ProcessedFrame) {
        synchronized(lock) {
            frames.addLast(frame)
            while (frames.size > MAX_FRAMES) frames.removeFirst()
        }
    }

    fun snapshotAndClear(): List<ProcessedFrame> = synchronized(lock) {
        val copy = frames.toList()
        frames.clear()
        copy
    }

    fun clear() = synchronized(lock) { frames.clear() }

    fun peekLatestQuality(): FaceQualityInput? = synchronized(lock) {
        frames.lastOrNull()?.qualityInput
    }

    suspend fun warmUp() = suspendCancellableCoroutine<Unit> { continuation ->
        if (bound) {
            continuation.resume(Unit)
            return@suspendCancellableCoroutine
        }
        val deadline = System.currentTimeMillis() + 2_500L
        val thread = Thread {
            while (System.currentTimeMillis() < deadline) {
                if (bound) {
                    continuation.resume(Unit)
                    return@Thread
                }
                Thread.sleep(60)
            }
            if (continuation.isActive) continuation.resume(Unit)
        }
        thread.isDaemon = true
        thread.start()
        continuation.invokeOnCancellation { thread.interrupt() }
    }

    fun stop() {
        runCatching { provider?.unbindAll() }
        bound = false
        clear()
        executor.shutdown()
        analyzer.close()
        embedder.close()
    }

    private fun faceCenterScaled(face: DetectedFace, width: Int, height: Int): Pair<Double, Double> {
        val cx = face.box.centerX().toDouble() * PARALLAX_W / width.coerceAtLeast(1)
        val cy = face.box.centerY().toDouble() * PARALLAX_H / height.coerceAtLeast(1)
        return cx to cy
    }

    private fun downscaleGray(bitmap: Bitmap, w: Int, h: Int): IntArray {
        val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        if (small !== bitmap) small.recycle()
        return IntArray(w * h) { i ->
            val c = pixels[i]
            ((0.299 * android.graphics.Color.red(c) +
                0.587 * android.graphics.Color.green(c) +
                0.114 * android.graphics.Color.blue(c))).toInt().coerceIn(0, 255)
        }
    }

    /** A1：在 64×64 人脸小图上计算摩尔纹/高光/色偏/平面度。 */
    private fun computeSpoof(bitmap: Bitmap, face: DetectedFace): SpoofFeatures {
        return runCatching {
            val size = 64
            val left = face.box.left.toInt().coerceIn(0, bitmap.width - 2)
            val top = face.box.top.toInt().coerceIn(0, bitmap.height - 2)
            val right = face.box.right.toInt().coerceIn(left + 2, bitmap.width)
            val bottom = face.box.bottom.toInt().coerceIn(top + 2, bitmap.height)
            val raw = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
            val small = Bitmap.createScaledBitmap(raw, size, size, true)
            if (small !== raw) raw.recycle()
            val px = IntArray(size * size)
            small.getPixels(px, 0, size, 0, 0, size, size)
            small.recycle()

            val gray = DoubleArray(px.size) { i ->
                (0.299 * android.graphics.Color.red(px[i]) +
                    0.587 * android.graphics.Color.green(px[i]) +
                    0.114 * android.graphics.Color.blue(px[i])) / 255.0
            }
            var highSum = 0.0
            var count = 0
            for (y in 1 until size - 1) {
                for (x in 1 until size - 1) {
                    val c = gray[y * size + x]
                    val lap = 4 * c -
                        gray[(y - 1) * size + x] -
                        gray[(y + 1) * size + x] -
                        gray[y * size + x - 1] -
                        gray[y * size + x + 1]
                    highSum += abs(lap)
                    count++
                }
            }
            val moire = (highSum / count.coerceAtLeast(1)).coerceIn(0.0, 1.0)

            var bright = 0
            var blueSum = 0.0
            var redSum = 0.0
            for (p in px) {
                val g = (0.299 * android.graphics.Color.red(p) +
                    0.587 * android.graphics.Color.green(p) +
                    0.114 * android.graphics.Color.blue(p)) / 255.0
                if (g > 0.92) bright++
                blueSum += android.graphics.Color.blue(p)
                redSum += android.graphics.Color.red(p)
            }
            val highlight = bright.toDouble() / px.size
            val blueBias = ((blueSum - redSum) / px.size / 255.0).coerceIn(-1.0, 1.0)
            val mean = gray.average()
            val variance = gray.sumOf { (it - mean) * (it - mean) } / gray.size
            SpoofFeatures(
                moireEnergy = moire,
                highlightRatio = highlight,
                blueBias = blueBias,
                flatness = variance,
                valid = true,
            )
        }.getOrElse {
            SpoofFeatures(0.0, 0.0, 0.0, 0.0, valid = false)
        }
    }

    private fun brightnessOf(bitmap: Bitmap, face: DetectedFace): Double {
        val sample = Bitmap.createBitmap(
            bitmap,
            face.box.left.toInt().coerceIn(0, bitmap.width - 1),
            face.box.top.toInt().coerceIn(0, bitmap.height - 1),
            face.box.width().toInt().coerceAtLeast(1).coerceAtMost(bitmap.width),
            face.box.height().toInt().coerceAtLeast(1).coerceAtMost(bitmap.height),
        )
        var sum = 0.0
        val stepX = (sample.width / 8).coerceAtLeast(1)
        val stepY = (sample.height / 8).coerceAtLeast(1)
        var count = 0
        var y = 0
        while (y < sample.height) {
            var x = 0
            while (x < sample.width) {
                val c = sample.getPixel(x, y)
                sum += (0.299 * android.graphics.Color.red(c) +
                    0.587 * android.graphics.Color.green(c) +
                    0.114 * android.graphics.Color.blue(c)) / 255.0
                count++
                x += stepX
            }
            y += stepY
        }
        sample.recycle()
        return if (count == 0) 0.0 else sum / count
    }

    private fun sharpnessOf(bitmap: Bitmap): Double {
        val small = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        val pixels = IntArray(64 * 64)
        small.getPixels(pixels, 0, 64, 0, 0, 64, 64)
        small.recycle()
        var sum = 0.0
        for (y in 1 until 63) {
            for (x in 1 until 63) {
                val center = grayOf(pixels[y * 64 + x])
                val dx = abs(center - grayOf(pixels[y * 64 + x + 1]))
                val dy = abs(center - grayOf(pixels[(y + 1) * 64 + x]))
                sum += (dx + dy)
            }
        }
        return sum / (62 * 62) * 3000.0
    }

    private fun grayOf(color: Int): Double =
        (0.299 * android.graphics.Color.red(color) +
            0.587 * android.graphics.Color.green(color) +
            0.114 * android.graphics.Color.blue(color)) / 255.0

    private companion object {
        const val TAG = "CameraController"
        const val MAX_FRAMES = 120
        const val PARALLAX_W = 64
        const val PARALLAX_H = 48
    }
}