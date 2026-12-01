package com.facealarm.domain

import com.facealarm.domain.policy.CalibrationTable
import com.facealarm.domain.policy.ModelContractViolation
import com.facealarm.domain.policy.SimilarityScorer
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SimilarityScorerTest {

    @Test
    fun cosineAtStarMapsToReferenceEighty() {
        assertEquals(80.0, SimilarityScorer.scorePercent(CalibrationTable.COS_STAR), 1e-6)
    }

    @Test
    fun belowStarMapsBelowEighty() {
        assertEquals(70.0, SimilarityScorer.scorePercent(CalibrationTable.COS_STAR - 0.05), 1e-6)
    }

    @Test
    fun aboveStarMapsAboveEighty() {
        assertEquals(86.0, SimilarityScorer.scorePercent(CalibrationTable.COS_STAR + 0.05), 1e-6)
    }

    @Test
    fun perfectCosineIsHundred() {
        assertEquals(100.0, SimilarityScorer.scorePercent(1.0), 1e-6)
    }

    @Test
    fun percentStaysWithinDisplayRange() {
        assertEquals(100.0, SimilarityScorer.scorePercent(3.0), 1e-6)
        val extremeLow = SimilarityScorer.scorePercent(-3.0)
        assertTrue(extremeLow in 0.0..100.0)
        assertTrue(extremeLow < 80.0)
    }

    @Test
    fun passUsesConfiguredThresholdOnPercent() {
        assertFalse(SimilarityScorer.isPass(CalibrationTable.COS_STAR - 0.001, 80))
        assertTrue(SimilarityScorer.isPass(CalibrationTable.COS_STAR, 80))
        assertTrue(SimilarityScorer.isPass(CalibrationTable.COS_STAR + 0.3, 80))
        assertTrue(SimilarityScorer.isPass(CalibrationTable.COS_STAR, 75))
    }

    @Test
    fun identicalNormalizedVectorsHaveCosineOne() {
        val dimension = 192
        val scale = (1.0 / sqrt(dimension.toDouble())).toFloat()
        val vector = FloatArray(dimension) { scale }
        assertEquals(1.0, SimilarityScorer.cosine(vector, vector), 1e-5)
    }

    @Test
    fun oppositeVectorsHaveCosineMinusOne() {
        val dimension = 192
        val scale = (1.0 / sqrt(dimension.toDouble())).toFloat()
        val a = FloatArray(dimension) { scale }
        val b = FloatArray(dimension) { -scale }
        assertEquals(-1.0, SimilarityScorer.cosine(a, b), 1e-5)
    }

    @Test
    fun dimensionMismatchThrows() {
        assertFailsWith<ModelContractViolation> {
            SimilarityScorer.cosine(FloatArray(192) { 0.1f }, FloatArray(96) { 0.1f })
        }
    }

    @Test
    fun zeroVectorThrows() {
        assertFailsWith<ModelContractViolation> {
            SimilarityScorer.cosine(FloatArray(192) { 0f }, FloatArray(192) { 0.1f })
        }
    }
}