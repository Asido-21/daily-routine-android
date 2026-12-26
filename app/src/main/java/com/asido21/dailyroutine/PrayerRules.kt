package com.asido21.dailyroutine

import java.time.DayOfWeek
import java.time.LocalDate

object PrayerRules {
    val allKinds = listOf(LogKind.FAJR, LogKind.DHUHR, LogKind.ASR, LogKind.MAGHRIB, LogKind.ISHA, LogKind.JUMMAH)

    fun kindForDate(kind: LogKind, date: LocalDate): LogKind =
        if (kind == LogKind.DHUHR || kind == LogKind.JUMMAH) {
            if (date.dayOfWeek == DayOfWeek.FRIDAY) LogKind.JUMMAH else LogKind.DHUHR
        } else kind

    fun dailyKinds(date: LocalDate): List<LogKind> =
        listOf(LogKind.FAJR, kindForDate(LogKind.DHUHR, date), LogKind.ASR, LogKind.MAGHRIB, LogKind.ISHA)

    fun logged(date: LocalDate, entries: List<ActivityEntry>): Map<LogKind, ActivityEntry> =
        entries.filter { it.localDate == date.toString() }.mapNotNull { entry ->
            LogKind.fromStored(entry.kind)?.takeIf { it.isPrayer }?.let { kindForDate(it, date) to entry }
        }.groupBy({ it.first }, { it.second }).mapValues { (_, values) -> values.minBy { it.occurredAt } }

    fun level(count: Int?): Int = when (count) {
        null -> 0
        0 -> 1
        1, 2 -> 2
        3, 4 -> 3
        else -> 4
    }
}
