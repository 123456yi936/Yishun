package com.facealarm.domain

import com.facealarm.domain.model.FailureReason
import com.facealarm.domain.policy.FaceQualityInput
import com.facealarm.domain.policy.QualityGate
import com.facealarm.domain.policy.QualityVerdict
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class QualityGateTest {

    private fun input(
        faceCount: Int = 1,
        brightness: Double = 0.5,
        blur: Double = 100.0,
        area: Double = 0.2,
        landmark: Double = 1.0,
    ) = FaceQualityInput(faceCount, brightness, blur, area, landmark)

    @Test
    fun acceptsNormalFace() {
        assertEquals(QualityVerdict.Ok, QualityGate.check(input()))
    }

    @Test
    fun rejectsNoFace() {
        val v = QualityGate.check(input(faceCount = 0))
        assertIs<QualityVerdict.Rejected>(v)
        assertEquals(FailureReason.FaceNotDetected, v.reason)
    }

    @Test
    fun rejectsMultipleFaces() {
        val v = QualityGate.check(input(faceCount = 2))
        assertIs<QualityVerdict.Rejected>(v)
        assertEquals(FailureReason.MultipleFaces, v.reason)
    }

    @Test
    fun rejectsTooDark() {
        val v = QualityGate.check(input(brightness = 0.05))
        assertIs<QualityVerdict.Rejected>(v)
        assertEquals(FailureReason.LowLight, v.reason)
    }

    @Test
    fun rejectsTooBlurry() {
        val v = QualityGate.check(input(blur = 10.0))
        assertIs<QualityVerdict.Rejected>(v)
        assertEquals(FailureReason.Blurred, v.reason)
    }

    @Test
    fun rejectsTooFar() {
        val v = QualityGate.check(input(area = 0.03))
        assertIs<QualityVerdict.Rejected>(v)
        assertEquals(FailureReason.TooFar, v.reason)
    }

    @Test
    fun v13RelaxedThresholdsAcceptBorderline() {
        // 模糊 15（旧阈值 22 会拒），新阈值 12 应通过；面积 0.06（旧 0.08 会拒）应通过
        assertEquals(QualityVerdict.Ok, QualityGate.check(input(blur = 15.0, area = 0.06)))
    }
}