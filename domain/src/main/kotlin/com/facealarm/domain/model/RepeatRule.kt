package com.facealarm.domain.model

import java.time.DayOfWeek

sealed interface RepeatRule {
    data object Once : RepeatRule
    data object Daily : RepeatRule
    data class Weekly(val days: Set<DayOfWeek>) : RepeatRule

    fun describe(): String = when (this) {
        Once -> "仅一次"
        Daily -> "每天"
        is Weekly -> {
            if (days.isEmpty()) {
                "自定义"
            } else {
                val order = listOf(
                    DayOfWeek.MONDAY to "一",
                    DayOfWeek.TUESDAY to "二",
                    DayOfWeek.WEDNESDAY to "三",
                    DayOfWeek.THURSDAY to "四",
                    DayOfWeek.FRIDAY to "五",
                    DayOfWeek.SATURDAY to "六",
                    DayOfWeek.SUNDAY to "日",
                )
                "每周" + order.filter { it.first in days }.joinToString("、") { it.second }
            }
        }
    }
}