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
import com.facealarm.domain.policy.FaceQualityInput
import com.facealarm.domain.policy.LivenessSample
import com.facealarm.domain.policy.QualityGate
import com.facealarm.domain.policy.QualityVerdict
import com.facealarm.platform.ml.DetectedFace
import com.facealarm.platform.ml.FaceEmbedder
import com.facealarm.platform.ml.MlKitFaceAnalyzer
import com.facealarm.platform.ml.ProcessedFrame
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * 前摄采集：ImageProxy 转 Bitmap 后立即 close，帧只保留在内存环形缓冲，任何路径都不写磁盘。
 */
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
                            parallaxPx = estimateParallax(face, areaRatio),
                            highlightRatio = highlightRatio(bitmap, face),
                            moireHighFreqEnergy = 0.05,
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

    /** 只读：返回最近帧的质量输入（不含嵌入），供采集页展示“请靠近/正对/光线”等状态。 */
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
                val center = gray(pixels[y * 64 + x])
                val dx = kotlin.math.abs(center - gray(pixels[y * 64 + x + 1]))
                val dy = kotlin.math.abs(center - gray(pixels[(y + 1) * 64 + x]))
                sum += (dx + dy)
            }
        }
        return sum / (62 * 62) * 3000.0
    }

    private fun gray(color: Int): Double =
        (0.299 * android.graphics.Color.red(color) +
            0.587 * android.graphics.Color.green(color) +
            0.114 * android.graphics.Color.blue(color)) / 255.0

    private fun estimateParallax(face: DetectedFace, areaRatio: Double): Double {
        val eyeDistance = if (face.leftEye != null && face.rightEye != null) {
            kotlin.math.hypot(
                (face.leftEye.x - face.rightEye.x).toDouble(),
                (face.leftEye.y - face.rightEye.y).toDouble(),
            )
        } else {
            0.0
        }
        return eyeDistance * 0.35 + areaRatio * 12.0
    }

    private fun highlightRatio(bitmap: Bitmap, face: DetectedFace): Double {
        val sample = Bitmap.createBitmap(
            bitmap,
            face.box.left.toInt().coerceIn(0, bitmap.width - 1),
            face.box.top.toInt().coerceIn(0, bitmap.height - 1),
            face.box.width().toInt().coerceAtLeast(1).coerceAtMost(bitmap.width),
            face.box.height().toInt().coerceAtLeast(1).coerceAtMost(bitmap.height),
        )
        var bright = 0
        var total = 0
        val step = (sample.width / 12).coerceAtLeast(1)
        for (y in 0 until sample.height step step) {
            for (x in 0 until sample.width step step) {
                val g = gray(sample.getPixel(x, y))
                if (g > 0.92) bright++
                total++
            }
        }
        sample.recycle()
        return if (total == 0) 0.0 else bright.toDouble() / total
    }

    private companion object {
        const val TAG = "CameraController"

        // A1：扩大帧缓冲，保证 5 秒窗口有足够有效帧
        const val MAX_FRAMES = 120
    }
}