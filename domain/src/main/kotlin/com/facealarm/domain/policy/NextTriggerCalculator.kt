package com.facealarm.domain.policy

import com.facealarm.domain.model.RepeatRule
import java.time.Instant
import java.time.ZoneId

object NextTriggerCalculator {

    fun next(
        nowEpochMs: Long,
        hour: Int,
        minute: Int,
        rule: RepeatRule,
        zone: ZoneId,
    ): Long? {
        if (hour !in 0..23 || minute !in 0..59) return null
        val now = Instant.ofEpochMilli(nowEpochMs)
        val today = now.atZone(zone).toLocalDate()

        return when (rule) {
            is RepeatRule.Once -> {
                val candidate = today.atTime(hour, minute).atZone(zone).toInstant()
                if (candidate.isAfter(now)) candidate.toEpochMilli() else null
            }

            is RepeatRule.Daily -> {
                for (offset in 0..370) {
                    val instant = today.plusDays(offset.toLong())
                        .atTime(hour, minute)
                        .atZone(zone)
                        .toInstant()
                    if (instant.isAfter(now)) return instant.toEpochMilli()
                }
                null
            }

            is RepeatRule.Weekly -> {
                if (rule.days.isEmpty()) return null
                for (offset in 0..(7 * 9)) {
                    val date = today.plusDays(offset.toLong())
                    if (date.dayOfWeek !in rule.days) continue
                    val instant = date.atTime(hour, minute).atZone(zone).toInstant()
                    if (instant.isAfter(now)) return instant.toEpochMilli()
                }
                null
            }
        }
    }
}