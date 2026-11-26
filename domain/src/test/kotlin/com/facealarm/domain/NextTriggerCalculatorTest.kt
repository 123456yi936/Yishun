package com.facealarm.domain

import com.facealarm.domain.model.RepeatRule
import com.facealarm.domain.policy.NextTriggerCalculator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NextTriggerCalculatorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun at(date: String, time: String): Long =
        ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone).toInstant().toEpochMilli()

    @Test
    fun dailySameDayLaterToday() {
        val now = at("2026-03-05", "06:00")
        val next = NextTriggerCalculator.next(now, 7, 0, RepeatRule.Daily, zone)
        assertEquals(at("2026-03-05", "07:00"), next)
    }

    @Test
    fun dailyRollsToTomorrowWhenPassed() {
        val now = at("2026-03-05", "08:00")
        val next = NextTriggerCalculator.next(now, 7, 0, RepeatRule.Daily, zone)
        assertEquals(at("2026-03-06", "07:00"), next)
    }

    @Test
    fun equalInstantRollsForward() {
        val now = at("2026-03-05", "07:00")
        val next = NextTriggerCalculator.next(now, 7, 0, RepeatRule.Daily, zone)
        assertEquals(at("2026-03-06", "07:00"), next)
    }

    @Test
    fun onceInFuture() {
        val now = at("2026-03-05", "06:00")
        val next = NextTriggerCalculator.next(now, 7, 0, RepeatRule.Once, zone)
        assertEquals(at("2026-03-05", "07:00"), next)
    }

    @Test
    fun onceInPastReturnsNull() {
        val now = at("2026-03-05", "08:00")
        assertNull(NextTriggerCalculator.next(now, 7, 0, RepeatRule.Once, zone))
    }

    @Test
    fun weeklyPicksNearestMatchingDay() {
        val now = at("2026-03-05", "09:00")
        val rule = RepeatRule.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        val next = NextTriggerCalculator.next(now, 7, 0, rule, zone)
        assertEquals(at("2026-03-06", "07:00"), next)
    }

    @Test
    fun weeklyRollsToNextWeekWhenAllPassed() {
        val now = at("2026-03-06", "09:00")
        val rule = RepeatRule.Weekly(setOf(DayOfWeek.MONDAY))
        val next = NextTriggerCalculator.next(now, 7, 0, rule, zone)
        assertEquals(at("2026-03-09", "07:00"), next)
    }

    @Test
    fun emptyWeeklyReturnsNull() {
        val now = at("2026-03-05", "09:00")
        assertNull(NextTriggerCalculator.next(now, 7, 0, RepeatRule.Weekly(emptySet()), zone))
    }

    @Test
    fun invalidHourReturnsNull() {
        assertNull(NextTriggerCalculator.next(at("2026-03-05", "09:00"), 24, 0, RepeatRule.Daily, zone))
    }

    @Test
    fun endOfDayBoundary() {
        val now = at("2026-03-05", "23:59")
        val next = NextTriggerCalculator.next(now, 23, 59, RepeatRule.Daily, zone)
        assertEquals(at("2026-03-06", "23:59"), next)
    }

    @Test
    fun leapDayHandled() {
        val now = at("2028-02-28", "23:00")
        val next = NextTriggerCalculator.next(now, 7, 0, RepeatRule.Daily, zone)
        assertEquals(at("2028-02-29", "07:00"), next)
    }

    @Test
    fun crossMonthHandled() {
        val now = at("2026-01-31", "23:59")
        val next = NextTriggerCalculator.next(now, 22, 0, RepeatRule.Daily, zone)
        assertEquals(at("2026-02-01", "22:00"), next)
    }

    @Test
    fun nextIsAlwaysStrictlyAfterNow() {
        val now = at("2026-03-05", "07:00")
        val next = NextTriggerCalculator.next(now, 7, 0, RepeatRule.Daily, zone)
        assertNotNull(next)
        assertTrue(next!! > now)
    }
}