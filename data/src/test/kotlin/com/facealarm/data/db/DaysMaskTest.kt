package com.facealarm.data.db

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class DaysMaskTest {

    @Test
    fun roundTripAllDays() {
        val all = DayOfWeek.entries.toSet()
        assertEquals(all, DaysMask.fromMask(DaysMask.toMask(all)))
    }

    @Test
    fun mondayIsLowestBit() {
        assertEquals(1, DaysMask.toMask(setOf(DayOfWeek.MONDAY)))
    }

    @Test
    fun sundayIsHighestBit() {
        assertEquals(64, DaysMask.toMask(setOf(DayOfWeek.SUNDAY)))
    }

    @Test
    fun emptySetIsZero() {
        assertEquals(0, DaysMask.toMask(emptySet()))
        assertEquals(emptySet<DayOfWeek>(), DaysMask.fromMask(0))
    }

    @Test
    fun mixedSetRoundTrip() {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        assertEquals(days, DaysMask.fromMask(DaysMask.toMask(days)))
    }

    @Test
    fun unknownBitsAreIgnored() {
        assertEquals(setOf(DayOfWeek.MONDAY), DaysMask.fromMask(1 or 128 or 256))
    }
}