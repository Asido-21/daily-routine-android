package com.asido21.dailyroutine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object ScheduleRules {
    const val GRACE_MINUTES = 30L
    const val GRACE_MS = GRACE_MINUTES * 60_000L
    const val WARNING_OFFSET_MS = 25L * 60_000L

    fun warningEligible(now: Long, plannedAt: Long): Boolean =
        now >= plannedAt + WARNING_OFFSET_MS && now <= plannedAt + GRACE_MS

    fun plannedAt(date: LocalDate, hour: Int, minute: Int, zone: ZoneId): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    fun localDate(epochMs: Long, zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()

    fun status(plannedAt: Long, actualAt: Long, skipped: Boolean): String =
        when {
            skipped -> "SKIPPED"
            actualAt <= plannedAt + GRACE_MS -> "ON_TIME"
            else -> "LATE"
        }

    // A missed reminder is recovered only inside its grace window, never the next day.
    fun nextDate(now: Long, hour: Int, minute: Int, zone: ZoneId, todayHandled: Boolean): LocalDate {
        val today = localDate(now, zone)
        val planned = plannedAt(today, hour, minute, zone)
        return if (!todayHandled && now <= planned + GRACE_MS) today else today.plusDays(1)
    }
}
