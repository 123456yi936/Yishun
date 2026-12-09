package com.facealarm.domain

import com.facealarm.domain.policy.CalibrationProfile
import com.facealarm.domain.policy.CalibrationTable
import com.facealarm.domain.policy.SimilarityScorer
import kotlin.test.Test
import kotlin.test.assertEquals

class CalibrationProfileTest {

    @Test
    fun defaultMatchesCalibrationTable() {
        val profile = CalibrationProfile.default()
        assertEquals(CalibrationTable.COS_STAR, profile.cosStar, 1e-9)
        assertEquals(CalibrationTable.SLOPE_BELOW_STAR, profile.slopeBelowStar, 1e-9)
        assertEquals(CalibrationTable.SLOPE_ABOVE_STAR, profile.slopeAboveStar, 1e-9)
        assertEquals(CalibrationTable.REFERENCE_PERCENT, profile.referencePercent, 1e-9)
    }

    @Test
    fun scoreAtCosStarEqualsReference() {
        assertEquals(
            80.0,
            SimilarityScorer.scorePercent(CalibrationTable.COS_STAR, CalibrationProfile.default()),
            1e-6,
        )
    }

    @Test
    fun customProfileShiftsMapping() {
        val profile = CalibrationProfile(
            cosStar = 0.5,
            slopeBelowStar = 100.0,
            slopeAboveStar = 100.0,
            referencePercent = 90.0,
        )
        assertEquals(90.0, SimilarityScorer.scorePercent(0.5, profile), 1e-6)
    }
}