package com.facealarm.domain

import com.facealarm.domain.policy.BackgroundMotionEstimator
import com.facealarm.domain.policy.ParallaxEstimator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ParallaxEstimatorTest {

    @Test
    fun detectsKnownBackgroundShift() {
        val w = 20
        val h = 16
        val prev = IntArray(w * h) { (it * 37) % 251 }
        val curr = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val sx = (x - 2).coerceIn(0, w - 1)
            prev[y * w + sx]
        }
        val shift = BackgroundMotionEstimator.estimateShift(prev, curr, w, h, maxShift = 3)
        assertNotNull(shift)
        assertEquals(-2, shift.first)
        assertEquals(0, shift.second)
    }

    @Test
    fun invalidInputReturnsNull() {
        assertEquals(null, BackgroundMotionEstimator.estimateShift(IntArray(4), IntArray(6), 2, 2))
    }

    @Test
    fun relativeParallaxZeroWhenIdentical() {
        assertEquals(0.0, ParallaxEstimator.relativeParallaxPx(3.0, 2.0, 3.0, 2.0), 1e-9)
    }

    @Test
    fun relativeParallaxPositiveWhenDifferent() {
        assertTrue(ParallaxEstimator.relativeParallaxPx(5.0, 0.0, 1.0, 0.0) > 0.0)
    }
}