package com.facealarm.domain.policy

import kotlin.math.abs
import kotlin.math.hypot

/**
 * 背景运动估计：在降采样灰度图上做小范围块匹配（SAD），返回全局平移 (dx,dy)。
 * 与“人脸关键点位移”求相对差即真实视差——真人头动人脸与背景相对位移不同，
 * 照片/屏幕整体同动则相对视差≈0。
 */
object BackgroundMotionEstimator {
    fun estimateShift(
        prev: IntArray,
        curr: IntArray,
        width: Int,
        height: Int,
        maxShift: Int = 4,
    ): Pair<Int, Int>? {
        if (prev.size != curr.size || width <= 0 || height <= 0) return null
        if (width <= 2 * maxShift || height <= 2 * maxShift) return null
        var best: Pair<Int, Int>? = null
        var bestSad = Long.MAX_VALUE
        for (dy in -maxShift..maxShift) {
            for (dx in -maxShift..maxShift) {
                var sad = 0L
                var count = 0
                var y = maxShift
                while (y < height - maxShift) {
                    var x = maxShift
                    while (x < width - maxShift) {
                        val cv = curr[y * width + x]
                        val pv = prev[(y + dy) * width + (x + dx)]
                        sad += abs(cv - pv).toLong()
                        count++
                        x += 4
                    }
                    y += 4
                }
                if (count > 0 && sad < bestSad) {
                    bestSad = sad
                    best = dx to dy
                }
            }
        }
        return best
    }
}

object ParallaxEstimator {
    fun relativeParallaxPx(faceDx: Double, faceDy: Double, bgDx: Double, bgDy: Double): Double =
        hypot(faceDx - bgDx, faceDy - bgDy)
}