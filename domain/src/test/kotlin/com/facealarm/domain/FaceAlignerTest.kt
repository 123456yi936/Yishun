package com.facealarm.domain

import com.facealarm.domain.policy.FaceAligner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FaceAlignerTest {

    @Test
    fun recoversKnownSimilarityTransform() {
        val src = floatArrayOf(
            10f, 20f,
            110f, 30f,
            60f, 80f,
            30f, 130f,
            95f, 128f,
        )
        val a = 1.3
        val b = 0.4
        val tx = 7.0
        val ty = -9.0
        val dst = FloatArray(src.size)
        var i = 0
        while (i < src.size) {
            val x = src[i].toDouble()
            val y = src[i + 1].toDouble()
            dst[i] = (a * x - b * y + tx).toFloat()
            dst[i + 1] = (b * x + a * y + ty).toFloat()
            i += 2
        }
        val m = FaceAligner.similarityTransform(src, dst)
        assertNotNull(m)
        assertEquals(a, m[0].toDouble(), 1e-4)
        assertEquals(b, -m[1].toDouble(), 1e-4)
        assertEquals(tx, m[2].toDouble(), 1e-3)
        assertEquals(ty, m[5].toDouble(), 1e-3)
    }

    @Test
    fun tooFewPointsReturnsNull() {
        assertNull(FaceAligner.similarityTransform(floatArrayOf(0f, 0f), floatArrayOf(1f, 1f)))
    }

    @Test
    fun degeneratePointsReturnNull() {
        assertNull(
            FaceAligner.similarityTransform(
                floatArrayOf(5f, 5f, 5f, 5f),
                floatArrayOf(1f, 1f, 2f, 2f),
            ),
        )
    }

    @Test
    fun referenceHasFivePoints() {
        assertEquals(10, FaceAligner.referencePoints112().size)
        assertTrue(FaceAligner.referencePoints112().all { it >= 0f })
    }
}