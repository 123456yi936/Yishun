package com.facealarm.domain

import com.facealarm.domain.policy.FrameVotingSelector
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FrameVotingSelectorTest {

    @Test
    fun emptyFramesFail() {
        val result = FrameVotingSelector.select(emptyList(), 80)
        assertNull(result.mergedPercent)
        assertFalse(result.passed)
    }

    @Test
    fun consistentHighFramesPass() {
        val result = FrameVotingSelector.select(listOf(0.9, 0.88, 0.85, 0.8, 0.78), 80)
        assertTrue(result.passed)
        assertEquals(1.0, result.voteRatio, 1e-9)
    }

    @Test
    fun lowFramesFail() {
        val result = FrameVotingSelector.select(listOf(0.1, 0.12, 0.2, 0.15), 80)
        assertFalse(result.passed)
    }

    @Test
    fun topKReducesSingleFrameNoise() {
        val noisy = listOf(0.9, 0.88, 0.86, 0.10, 0.05)
        val result = FrameVotingSelector.select(noisy, 80, topK = 3, minVoteRatio = 0.5)
        assertTrue(result.passed)
    }

    @Test
    fun voteRatioBelowMinimumFails() {
        val mostlyLow = listOf(0.9, 0.1, 0.1, 0.1, 0.1)
        val result = FrameVotingSelector.select(mostlyLow, 80, topK = 1, minVoteRatio = 0.6)
        assertFalse(result.passed)
    }

    @Test
    fun defaultsAreRelaxedInV13() {
        assertEquals(8, FrameVotingSelector.DEFAULT_TOP_K)
        assertEquals(0.4, FrameVotingSelector.DEFAULT_MIN_VOTE_RATIO, 1e-9)
    }
}