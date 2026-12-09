package com.facealarm.platform.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.facealarm.domain.policy.FaceAligner
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class TfliteEmbedder private constructor(
    private val interpreter: Interpreter,
    val inputSize: Int,
    override val embeddingDim: Int,
) : FaceEmbedder {

    override val displayName: String = "MobileFaceNet（${inputSize}×$inputSize / ${embeddingDim} 维）"
    override val isDeepModel: Boolean = true

    override fun embed(bitmap: Bitmap, face: DetectedFace): FloatArray? {
        // B1：优先用 5 点仿射对齐到标准 112×112；关键点不足则回退按人脸框裁剪
        val cropped = alignToStandard(bitmap, face, inputSize) ?: cropAligned(bitmap, face.box, inputSize) ?: return null
        val pixels = IntArray(inputSize * inputSize)
        cropped.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
        if (!cropped.isRecycled) cropped.recycle()

        return runCatching {
            val inputTensor = interpreter.getInputTensor(0)
            val channels = inputTensor.shape().takeIf { it.size >= 4 }?.get(3) ?: 3
            val input = ByteBuffer
                .allocateDirect(inputSize * inputSize * channels * bytesPerChannel(inputTensor.dataType()))
                .order(ByteOrder.nativeOrder())
            val quant = inputTensor.quantizationParams()

            for (pixel in pixels) {
                val values = if (channels == 1) {
                    intArrayOf((Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3)
                } else {
                    intArrayOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                }
                for (channel in values) {
                    // B2：与主流 MobileFaceNet 一致的标准归一化
                    val normalized = (channel - 127.5f) / 128.0f
                    when (inputTensor.dataType()) {
                        DataType.INT8 -> input.put(
                            (normalized / quant.scale + quant.zeroPoint).toInt().coerceIn(-128, 127).toByte(),
                        )
                        DataType.UINT8 -> input.put(
                            (normalized / quant.scale + quant.zeroPoint).toInt().coerceIn(0, 255).toByte(),
                        )
                        else -> input.putFloat(normalized)
                    }
                }
            }
            input.rewind()

            val outputTensor = interpreter.getOutputTensor(0)
            val output = Array(1) { FloatArray(embeddingDim) }
            interpreter.run(input, output)

            var embedding = output[0]
            if (outputTensor.dataType() == DataType.INT8) {
                val oq = outputTensor.quantizationParams()
                embedding = FloatArray(embedding.size) { i -> (embedding[i] - oq.zeroPoint) * oq.scale }
            } else if (outputTensor.dataType() == DataType.UINT8) {
                val oq = outputTensor.quantizationParams()
                embedding = FloatArray(embedding.size) { i -> (embedding[i] - oq.zeroPoint) * oq.scale }
            }
            l2Normalize(embedding)
        }.getOrNull()
    }

    override fun close() {
        runCatching { interpreter.close() }
    }

    companion object {
        const val ASSET_PATH = "models/mobilefacenet_int8.tflite"

        fun create(context: Context): TfliteEmbedder? = runCatching {
            val buffer = loadModel(context) ?: return null
            val interpreter = Interpreter(buffer, Interpreter.Options().apply { setNumThreads(2) })
            val inputShape = interpreter.getInputTensor(0).shape()
            val outputShape = interpreter.getOutputTensor(0).shape()
            val size = inputShape.getOrNull(1) ?: 112
            val dim = outputShape.lastOrNull() ?: 0
            if (size !in 32..512 || dim < 64) {
                runCatching { interpreter.close() }
                return null
            }
            TfliteEmbedder(interpreter, size, dim)
        }.getOrNull()

        private fun loadModel(context: Context): ByteBuffer? = runCatching {
            context.assets.openFd(ASSET_PATH).use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                    channel.map(FileChannel.MapMode.READ_ONLY, descriptor.startOffset, descriptor.declaredLength)
                        .order(ByteOrder.nativeOrder())
                }
            }
        }.getOrNull()

        private fun bytesPerChannel(type: DataType): Int = when (type) {
            DataType.FLOAT32 -> 4
            DataType.INT8, DataType.UINT8 -> 1
            else -> 4
        }

        private fun l2Normalize(values: FloatArray): FloatArray {
            var norm = 0.0
            for (v in values) norm += v.toDouble() * v
            norm = kotlin.math.sqrt(norm)
            if (norm <= 1e-8) return values
            return FloatArray(values.size) { i -> (values[i] / norm).toFloat() }
        }

        /** 用 5 点关键点做相似变换，绘制到固定 size×size 画布；关键点不足或退化时返回 null。 */
        private fun alignToStandard(bitmap: Bitmap, face: DetectedFace, size: Int): Bitmap? {
            val l = face.leftEye ?: return null
            val r = face.rightEye ?: return null
            val n = face.nose ?: return null
            val ml = face.mouthLeft ?: return null
            val mr = face.mouthRight ?: return null
            val src = floatArrayOf(
                l.x, l.y,
                r.x, r.y,
                n.x, n.y,
                ml.x, ml.y,
                mr.x, mr.y,
            )
            val dst = FaceAligner.referencePoints112()
            val matrixValues = FaceAligner.similarityTransform(src, dst) ?: return null
            return runCatching {
                val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                val matrix = Matrix().apply { setValues(matrixValues) }
                val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                canvas.drawBitmap(bitmap, matrix, paint)
                output
            }.getOrNull()
        }

        private fun cropAligned(bitmap: Bitmap, box: RectF, size: Int): Bitmap? = runCatching {
            val left = (box.left - box.width() * 0.15f).toInt().coerceIn(0, bitmap.width - 2)
            val top = (box.top - box.height() * 0.2f).toInt().coerceIn(0, bitmap.height - 2)
            val right = (box.right + box.width() * 0.15f).toInt().coerceIn(left + 2, bitmap.width)
            val bottom = (box.bottom + box.height() * 0.2f).toInt().coerceIn(top + 2, bitmap.height)
            Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top).let { raw ->
                val scaled = Bitmap.createScaledBitmap(raw, size, size, true)
                if (scaled !== raw) raw.recycle()
                scaled
            }
        }.getOrNull()
    }
}

/**
 * 仅在深度模型缺失时使用：8×12 灰度网格 + 局部标准化 + L2 归一化，输出 96 维。
 * 维度与深度模型不同，因此旧模板会触发"请重新录入"，不会与深度特征混用。
 */
class GeometricEmbedder : FaceEmbedder {

    override val displayName: String = "几何纹理（演示模式）"
    override val isDeepModel: Boolean = false
    override val embeddingDim: Int = COLS * ROWS

    override fun embed(bitmap: Bitmap, face: DetectedFace): FloatArray? = runCatching {
        val box: Rect = run {
            val l = face.box.left.toInt().coerceIn(0, bitmap.width - 2)
            val t = face.box.top.toInt().coerceIn(0, bitmap.height - 2)
            val r = face.box.right.toInt().coerceIn(l + 2, bitmap.width)
            val b = face.box.bottom.toInt().coerceIn(t + 2, bitmap.height)
            Rect(l, t, r, b)
        }
        val raw = Bitmap.createBitmap(bitmap, box.left, box.top, box.width(), box.height())
        val small = Bitmap.createScaledBitmap(raw, COLS, ROWS, true)
        if (small !== raw) raw.recycle()

        val pixels = IntArray(COLS * ROWS)
        small.getPixels(pixels, 0, COLS, 0, 0, COLS, ROWS)
        small.recycle()

        val gray = DoubleArray(pixels.size) { i ->
            val p = pixels[i]
            (0.299 * Color.red(p) + 0.587 * Color.green(p) + 0.114 * Color.blue(p)) / 255.0
        }
        val mean = gray.average()
        val variance = gray.sumOf { (it - mean) * (it - mean) } / gray.size
        val std = kotlin.math.sqrt(variance).coerceAtLeast(1e-4)

        var norm = 0.0
        val z = DoubleArray(gray.size) { i -> (gray[i] - mean) / std }
        z.forEach { norm += it * it }
        norm = kotlin.math.sqrt(norm).coerceAtLeast(1e-8)
        FloatArray(gray.size) { i -> (z[i] / norm).toFloat() }
    }.getOrNull()

    override fun close() = Unit

    private companion object {
        const val COLS = 8
        const val ROWS = 12
    }
}