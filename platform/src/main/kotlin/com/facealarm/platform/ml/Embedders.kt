package com.facealarm.platform.ml

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.facealarm.domain.policy.CalibrationTable
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class TfliteEmbedder private constructor(
    private val interpreter: Interpreter,
) : FaceEmbedder {

    override val displayName: String = "MobileFaceNet（深度特征）"
    override val isDeepModel: Boolean = true

    override fun embed(bitmap: Bitmap, face: DetectedFace): FloatArray? {
        val cropped = cropAligned(bitmap, face.box) ?: return null
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        cropped.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        if (!cropped.isRecycled) cropped.recycle()

        val inputTensor = interpreter.getInputTensor(0)
        val input = ByteBuffer.allocateDirect(1 * INPUT_SIZE * INPUT_SIZE * 3 * bytesPerChannel(inputTensor.dataType()))
            .order(ByteOrder.nativeOrder())

        val quant = inputTensor.quantizationParams()
        for (pixel in pixels) {
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            for (channel in intArrayOf(r, g, b)) {
                val normalized = (channel / 127.5f) - 1.0f
                if (inputTensor.dataType() == DataType.INT8) {
                    val q = (normalized / quant.scale + quant.zeroPoint).toInt().coerceIn(-128, 127).toByte()
                    input.put(q)
                } else {
                    input.putFloat(normalized)
                }
            }
        }
        input.rewind()

        val outputTensor = interpreter.getOutputTensor(0)
        val output = Array(1) { FloatArray(CalibrationTable.EXPECTED_DIM) }
        interpreter.run(input, output)

        var embedding = output[0]
        if (outputTensor.dataType() == DataType.INT8) {
            val oq = outputTensor.quantizationParams()
            embedding = FloatArray(embedding.size) { i -> (embedding[i] - oq.zeroPoint) * oq.scale }
        }
        if (embedding.size != CalibrationTable.EXPECTED_DIM) return null
        return l2Normalize(embedding)
    }

    override fun close() {
        runCatching { interpreter.close() }
    }

    companion object {
        const val INPUT_SIZE = 112
        const val ASSET_PATH = "models/mobilefacenet_int8.tflite"

        fun create(context: Context): TfliteEmbedder? = runCatching {
            val buffer = loadModel(context) ?: return null
            val options = Interpreter.Options().apply { setNumThreads(2) }
            TfliteEmbedder(Interpreter(buffer, options))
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

        private fun cropAligned(bitmap: Bitmap, box: android.graphics.RectF): Bitmap? = runCatching {
            val left = (box.left - box.width() * 0.15f).toInt().coerceIn(0, bitmap.width - 2)
            val top = (box.top - box.height() * 0.2f).toInt().coerceIn(0, bitmap.height - 2)
            val right = (box.right + box.width() * 0.15f).toInt().coerceIn(left + 2, bitmap.width)
            val bottom = (box.bottom + box.height() * 0.2f).toInt().coerceIn(top + 2, bitmap.height)
            Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top).let { raw ->
                val scaled = Bitmap.createScaledBitmap(raw, INPUT_SIZE, INPUT_SIZE, true)
                if (scaled !== raw) raw.recycle()
                scaled
            }
        }.getOrNull()
    }
}

/**
 * 未打包深度模型时的可用回退：对齐后 16×12 灰度网格 + 局部标准化 + L2 归一化。
 * 相似度判定路径与深度特征完全一致（≥80% 且 cos ≥ COS_STAR），不会跳过验证。
 */
class GeometricEmbedder : FaceEmbedder {

    override val displayName: String = "几何纹理（演示模式）"
    override val isDeepModel: Boolean = false

    override fun embed(bitmap: Bitmap, face: DetectedFace): FloatArray? = runCatching {
        val cols = 12
        val rows = 16
        val box: Rect = run {
            val l = face.box.left.toInt().coerceIn(0, bitmap.width - 2)
            val t = face.box.top.toInt().coerceIn(0, bitmap.height - 2)
            val r = face.box.right.toInt().coerceIn(l + 2, bitmap.width)
            val b = face.box.bottom.toInt().coerceIn(t + 2, bitmap.height)
            Rect(l, t, r, b)
        }
        val raw = Bitmap.createBitmap(bitmap, box.left, box.top, box.width(), box.height())
        val small = Bitmap.createScaledBitmap(raw, cols, rows, true)
        if (small !== raw) raw.recycle()

        val pixels = IntArray(cols * rows)
        small.getPixels(pixels, 0, cols, 0, 0, cols, rows)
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
}