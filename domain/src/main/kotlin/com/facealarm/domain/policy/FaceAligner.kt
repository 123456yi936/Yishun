package com.facealarm.domain.policy

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * 纯几何的 5 点相似变换（旋转+等比缩放+平移）估算，用于把人脸对齐到标准 112×112。
 * 与 Android 解耦，便于单元测试；平台层把返回的 3×3 矩阵交给 Bitmap/Matrix 做实际 warp。
 *
 * 输入/输出均为扁平坐标数组 [x0,y0,x1,y1,...]，至少 2 个点（推荐 5 点：左右眼、鼻、两嘴角）。
 * 返回 9 元素行主序矩阵 [a,-b,tx, b,a,ty, 0,0,1]，即：
 *   x' = a*x - b*y + tx
 *   y' = b*x + a*y + ty
 * 无法估算（点数不足、退化）时返回 null。
 */
object FaceAligner {

    fun similarityTransform(src: FloatArray, dst: FloatArray): FloatArray? {
        if (src.size != dst.size || src.size < 4 || src.size % 2 != 0) return null
        val n = src.size / 2
        var sx = 0.0
        var sy = 0.0
        var dx = 0.0
        var dy = 0.0
        for (i in 0 until n) {
            sx += src[2 * i]
            sy += src[2 * i + 1]
            dx += dst[2 * i]
            dy += dst[2 * i + 1]
        }
        val msx = sx / n
        val msy = sy / n
        val mdx = dx / n
        val mdy = dy / n

        var sumSq = 0.0
        var a = 0.0
        var b = 0.0
        for (i in 0 until n) {
            val px = src[2 * i] - msx
            val py = src[2 * i + 1] - msy
            val qx = dst[2 * i] - mdx
            val qy = dst[2 * i + 1] - mdy
            sumSq += px * px + py * py
            a += px * qx + py * qy
            b += px * qy - py * qx
        }
        if (sumSq < 1e-7) return null
        a /= sumSq
        b /= sumSq
        if (absSmall(a) && absSmall(b)) return null

        val tx = mdx - (a * msx - b * msy)
        val ty = mdy - (b * msx + a * msy)
        return floatArrayOf(
            a.toFloat(), (-b).toFloat(), tx.toFloat(),
            b.toFloat(), a.toFloat(), ty.toFloat(),
            0f, 0f, 1f,
        )
    }

    /** 标准 112×112 的 5 点参考坐标（左右眼、鼻、左嘴角、右嘴角）。 */
    fun referencePoints112(): FloatArray = floatArrayOf(
        38.2946f, 51.6963f,
        73.5318f, 51.5014f,
        56.0252f, 71.7366f,
        41.5493f, 92.3655f,
        70.7299f, 92.2041f,
    )

    private fun absSmall(v: Double): Boolean = v > -1e-7 && v < 1e-7

    @Suppress("unused")
    private fun distance(ax: Float, ay: Float, bx: Float, by: Float): Double =
        hypot((ax - bx).toDouble(), (ay - by).toDouble())

    @Suppress("unused")
    private fun norm(x: Double, y: Double): Double = sqrt(x * x + y * y)

    @Suppress("unused")
    private fun angle(ax: Float, ay: Float, bx: Float, by: Float): Double =
        atan2((by - ay).toDouble(), (bx - ax).toDouble())
}