package com.asido21.dailyroutine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class CalendarBlock(val title: String, val start: Long, val end: Long)

object CalendarRules {
    fun conflicts(plan: Long, events: List<CalendarBlock>): List<CalendarBlock> =
        events.filter { it.end > it.start && it.end > plan && it.start < plan + ScheduleRules.GRACE_MS }
            .sortedBy { it.start }

    fun effectivePlan(task: DailyTask, date: LocalDate, zone: ZoneId, override: TaskPostponement?): Long =
        ScheduleRules.plannedAt(date, override?.hour ?: task.hour, override?.minute ?: task.minute, zone)

    fun validPostpone(plan: Long, candidate: Long, now: Long, date: LocalDate, zone: ZoneId): Boolean =
        candidate > plan && candidate > now && ScheduleRules.localDate(candidate, zone) == date

    // Search forward past any intersecting busy blocks, maintaining the entire grace window.
    fun suggestedTime(plan: Long, now: Long, date: LocalDate, zone: ZoneId, events: List<CalendarBlock>): Long? {
        var time = (maxOf(plan + 60_000L, now + 60_000L) + 59_999L) / 60_000L * 60_000L
        repeat(events.size + 1) {
            if (!validPostpone(plan, time, now, date, zone)) return null
            val matches = conflicts(time, events)
            if (matches.isEmpty()) return time
            time = (matches.maxOf { it.end } + 59_999L) / 60_000L * 60_000L
        }
        return null
    }

    fun toPostponement(task: DailyTask, date: LocalDate, original: Long, chosen: Long, zone: ZoneId): TaskPostponement {
        val time = Instant.ofEpochMilli(chosen).atZone(zone)
        return TaskPostponement(task.id, date.toString(), original, time.hour, time.minute)
    }
}
