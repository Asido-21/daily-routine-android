package com.asido21.dailyroutine

import java.time.LocalDate
import java.time.ZoneId

data class DayProgress(
    val date: LocalDate,
    val required: Int,
    val done: Int,
    val onTime: Int,
    val skipped: Int,
    val overdue: Int,
    val unresolved: Int
) {
    val perfect: Boolean get() = required > 0 && onTime == required
    val allDone: Boolean get() = required > 0 && done == required
    val logged: Int get() = done + skipped
    val punctualityStillPossible: Boolean
        get() = required > 0 && skipped == 0 && done == onTime && overdue == 0
    val completionStillPossible: Boolean
        get() = required > 0 && skipped == 0
}

data class StreakSummary(
    val consistency: Int,
    val punctuality: Int,
    val bestConsistency: Int,
    val bestPunctuality: Int,
    val days: List<DayProgress>
)

object StreakRules {
    fun eligibleTasks(tasks: List<DailyTask>, history: List<Completion>, date: LocalDate,
                      schedules: List<TaskSchedule> = emptyList(), restDays: Set<String> = emptySet()): List<DailyTask> {
        if (date.toString() in restDays) return emptyList()
        val dateText = date.toString()
        val logged = history.filter { it.date == dateText }.map { it.taskId }.toSet()
        val versions = schedules.groupBy { it.taskId }
        return tasks.filter { task ->
            val created = runCatching { LocalDate.parse(task.createdDate) }.getOrNull()
            created != null && !date.isBefore(created) &&
                (task.id in logged || RoutinePlanner.occurs(task, date, RoutinePlanner.scheduleAt(task, date, versions[task.id].orEmpty())))
        }.map { RoutinePlanner.atTime(it, date, RoutinePlanner.scheduleAt(it, date, versions[it.id].orEmpty())) }
    }

    /**
     * A task's lifetime—not the current task count—defines historical eligibility.
     * Removal takes effect on the configured archive date; already-due tasks remain
     * eligible until tomorrow. Logged occurrences always remain eligible for their date.
     */
    fun summarize(
        tasks: List<DailyTask>, history: List<Completion>, today: LocalDate, now: Long, zone: ZoneId,
        postponements: List<TaskPostponement> = emptyList(),
        schedules: List<TaskSchedule> = emptyList(), restDays: Set<String> = emptySet()
    ): StreakSummary {
        val tracked = tasks.mapNotNull { task ->
            runCatching { LocalDate.parse(task.createdDate) }.getOrNull()?.let { task to it }
        }
        val first = tracked.minOfOrNull { it.second }?.let { minOf(it, today) } ?: today
        val historyByDate = history.groupBy { it.date }.mapValues { (_, values) ->
            values.associateBy { it.taskId }
        }
        val overrides = postponements.associateBy { it.taskId to it.date }
        val versions = schedules.groupBy { it.taskId }
        val days = mutableListOf<DayProgress>()
        var day = first
        var consistency = 0
        var punctuality = 0
        var bestConsistency = 0
        var bestPunctuality = 0
        while (!day.isAfter(today)) {
            val dateText = day.toString()
            val logs = historyByDate[dateText].orEmpty()
            val eligible = if (dateText in restDays) emptyList() else tracked.filter { (task, created) ->
                !day.isBefore(created) && (logs.containsKey(task.id) ||
                    RoutinePlanner.occurs(task, day, RoutinePlanner.scheduleAt(task, day, versions[task.id].orEmpty())))
            }.map { (task, _) -> RoutinePlanner.atTime(task, day, RoutinePlanner.scheduleAt(task, day, versions[task.id].orEmpty())) }
            var onTime = 0
            var done = 0
            var skipped = 0
            var overdue = 0
            var unresolved = 0
            eligible.forEach { task ->
                when (logs[task.id]?.status) {
                    "ON_TIME" -> { onTime++; done++ }
                    "LATE" -> done++
                    "SKIPPED" -> skipped++
                    else -> {
                        unresolved++
                        if (day.isBefore(today) ||
                            now > CalendarRules.effectivePlan(task, day, zone, overrides[task.id to dateText]) + ScheduleRules.GRACE_MS
                        ) overdue++
                    }
                }
            }
            val progress = DayProgress(day, eligible.size, done, onTime, skipped, overdue, unresolved)
            days.add(progress)
            // Incomplete today doesn't break yesterday's streak while success is still possible.
            consistency = when {
                progress.required == 0 -> consistency
                progress.allDone -> consistency + 1
                day == today && progress.completionStillPossible -> consistency
                else -> 0
            }
            punctuality = when {
                progress.required == 0 -> punctuality
                progress.perfect -> punctuality + 1
                day == today && progress.punctualityStillPossible -> punctuality
                else -> 0
            }
            bestConsistency = maxOf(bestConsistency, consistency)
            bestPunctuality = maxOf(bestPunctuality, punctuality)
            day = day.plusDays(1)
        }
        return StreakSummary(consistency, punctuality, bestConsistency, bestPunctuality, days)
    }
}
