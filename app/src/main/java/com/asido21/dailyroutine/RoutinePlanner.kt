package com.asido21.dailyroutine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

object RoutinePlanner {
    val earlyMinutes = listOf(5, 15, 30)
    fun bit(day: DayOfWeek) = 1 shl (day.value - 1)
    fun defaultSchedule(task: DailyTask) = TaskSchedule(task.id, task.createdDate, task.hour, task.minute)
    fun scheduleAt(task: DailyTask, date: LocalDate, versions: List<TaskSchedule>): TaskSchedule =
        versions.asSequence().filter { it.taskId == task.id && it.effectiveFrom <= date.toString() }
            .maxByOrNull { it.effectiveFrom } ?: defaultSchedule(task)

    fun occurs(task: DailyTask, date: LocalDate, schedule: TaskSchedule, rest: Boolean = false): Boolean {
        val text = date.toString()
        if (rest || text < task.createdDate || (task.archivedDate != null && text >= task.archivedDate)) return false
        return schedule.oneTimeDate?.let { it == text } ?: ((schedule.dayMask and bit(date.dayOfWeek)) != 0)
    }

    fun atTime(task: DailyTask, date: LocalDate, schedule: TaskSchedule): DailyTask {
        val weekend = date.dayOfWeek in listOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
        return task.copy(hour = if (weekend) schedule.weekendHour ?: schedule.hour else schedule.hour,
            minute = if (weekend) schedule.weekendMinute ?: schedule.minute else schedule.minute)
    }

    fun plan(task: DailyTask, date: LocalDate, zone: ZoneId, version: TaskSchedule, postponement: TaskPostponement?): Long =
        CalendarRules.effectivePlan(atTime(task, date, version), date, zone, postponement)

    fun earlyOffsets(schedule: TaskSchedule): List<Int> =
        earlyMinutes.filterIndexed { index, _ -> (schedule.earlyMask and (1 shl index)) != 0 }

    fun recurrenceLabel(schedule: TaskSchedule): String =
        schedule.oneTimeDate?.let { "Once • $it" } ?: when (schedule.dayMask) {
            127 -> "Every day"
            31 -> "Weekdays"
            96 -> "Weekends"
            else -> DayOfWeek.values().filter { (schedule.dayMask and bit(it)) != 0 }
                .joinToString(" ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
        }

    fun valid(schedule: TaskSchedule): Boolean =
        schedule.hour in 0..23 && schedule.minute in 0..59 &&
            schedule.dayMask in 1..127 &&
            (schedule.weekendHour == null && schedule.weekendMinute == null ||
                (schedule.weekendHour ?: -1) in 0..23 && (schedule.weekendMinute ?: -1) in 0..59) &&
            schedule.priority in 0..2 && schedule.earlyMask in 0..7 &&
            schedule.category.length <= 40 &&
            (schedule.oneTimeDate == null || runCatching { LocalDate.parse(schedule.oneTimeDate) }.isSuccess)
}
