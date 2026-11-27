package com.facealarm.domain

import com.facealarm.domain.policy.RingDurationTracker
import com.facealarm.domain.policy.VerificationPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RingDurationTrackerTest {

    @Test
    fun accumulatesWithinOneSegment() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        assertEquals(10_000L, tracker.elapsedMs(10_000L))
    }

    @Test
    fun pauseStopsAndResumeContinuesWithoutReset() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        assertEquals(10_000L, tracker.pause(10_000L))
        assertEquals(10_000L, tracker.elapsedMs(20_000L))
        tracker.resume(20_000L)
        assertEquals(15_000L, tracker.elapsedMs(25_000L))
    }

    @Test
    fun forceCloseLockedBeforeFiveMinutes() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        assertFalse(tracker.isForceCloseUnlocked(VerificationPolicy.FORCE_CLOSE_AFTER_MS - 1))
    }

    @Test
    fun forceCloseUnlockedAtExactlyFiveMinutes() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        assertTrue(tracker.isForceCloseUnlocked(VerificationPolicy.FORCE_CLOSE_AFTER_MS))
    }

    @Test
    fun multipleInterruptionsKeepAccumulating() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        tracker.pause(60_000L)
        tracker.resume(120_000L)
        tracker.pause(180_000L)
        tracker.resume(240_000L)
        assertEquals(180_000L, tracker.elapsedMs(300_000L))
        assertFalse(tracker.isForceCloseUnlocked(300_000L))
    }

    @Test
    fun interruptionsStillReachFiveMinutes() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        tracker.pause(120_000L)
        tracker.resume(180_000L)
        tracker.pause(300_000L)
        tracker.resume(360_000L)
        assertEquals(300_000L, tracker.elapsedMs(420_000L))
        assertTrue(tracker.isForceCloseUnlocked(420_000L))
    }

    @Test
    fun restoreFromPersistedNeverGoesBackwards() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        tracker.pause(5_000L)
        tracker.restoreFromPersisted(100_000L, 200_000L)
        assertEquals(100_000L, tracker.elapsedMs(200_000L))
        assertEquals(110_000L, tracker.elapsedMs(210_000L))
    }

    @Test
    fun snapshotPausesSegment() {
        val tracker = RingDurationTracker()
        tracker.start(0L)
        val snapshot = tracker.snapshot(42_000L)
        assertEquals(42_000L, snapshot.accumulatedMs)
        assertEquals(42_000L, tracker.elapsedMs(99_000L))
    }
}