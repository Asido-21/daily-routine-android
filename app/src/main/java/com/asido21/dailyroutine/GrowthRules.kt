package com.asido21.dailyroutine

import java.time.LocalDate
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object GrowthRules {
    val modes = listOf("FOCUS", "SHORT_BREAK", "LONG_BREAK")
    val periods = listOf("DAILY", "WEEKLY", "MONTHLY")
    val kinds = listOf("MANUAL", "FOCUS_MINUTES", "TASKS_DONE", "HABITS_DONE")
    fun minutes(timer: FocusTimer) = when (timer.mode) {
        "SHORT_BREAK" -> timer.shortMinutes
        "LONG_BREAK" -> timer.longMinutes
        else -> timer.focusMinutes
    }
    fun idle(timer: FocusTimer) = timer.copy(phase = "IDLE", token = "", durationMs = 0, remainingMs = 0,
        startedAt = 0, deadlineWall = 0, deadlineElapsed = 0, bootCount = -1)
    fun remaining(timer: FocusTimer, wall: Long, elapsed: Long, boot: Int): Long = when (timer.phase) {
        "IDLE" -> minutes(timer) * 60_000L
        "PAUSED" -> timer.remainingMs
        else -> (if (boot >= 0 && timer.bootCount == boot) timer.deadlineElapsed - elapsed else timer.deadlineWall - wall)
            .coerceIn(0, timer.remainingMs)
    }
    fun start(timer: FocusTimer, wall: Long, elapsed: Long, boot: Int, token: String): FocusTimer {
        if (timer.phase == "RUNNING") return timer
        val left = remaining(timer, wall, elapsed, boot)
        return timer.copy(phase = "RUNNING", token = if (timer.phase == "PAUSED") timer.token else token,
            durationMs = if (timer.phase == "PAUSED") timer.durationMs else left,
            remainingMs = left, startedAt = if (timer.phase == "PAUSED") timer.startedAt else wall,
            deadlineWall = wall + left, deadlineElapsed = elapsed + left, bootCount = boot)
    }
    fun pause(timer: FocusTimer, wall: Long, elapsed: Long, boot: Int) =
        timer.copy(phase = "PAUSED", remainingMs = remaining(timer, wall, elapsed, boot))
    fun afterFinish(timer: FocusTimer, completed: Boolean): FocusTimer {
        val cycles = timer.cycles + if (completed && timer.mode == "FOCUS") 1 else 0
        val next = if (!completed || timer.mode != "FOCUS") "FOCUS"
            else if (cycles % timer.longEvery == 0) "LONG_BREAK" else "SHORT_BREAK"
        return idle(timer).copy(mode = next, cycles = cycles)
    }
    fun habitVersion(habit: Habit, date: LocalDate, versions: List<HabitVersion>): HabitVersion? {
        val day = date.toString()
        if (day < habit.createdDate || habit.archivedDate?.let { day >= it } == true) return null
        return versions.filter { it.habitId == habit.id && it.effectiveFrom <= day }.maxByOrNull { it.effectiveFrom }
            ?.takeIf { it.dayMask and (1 shl (date.dayOfWeek.value - 1)) != 0 }
    }
    fun habitValue(habit: Long, date: LocalDate, logs: List<HabitLog>) =
        date.toString().let { key -> logs.firstOrNull { it.habitId == habit && it.date == key } }?.value ?: 0
    // Immutable, reusable index for progress calculations across many dates.
    class HabitIndex(data: GrowthBackup) {
        private val habits = data.habits
        private val versions = data.versions.groupBy { it.habitId }
        private val logs = data.habitLogs.associateBy { it.habitId to it.date }
        fun counts(date: LocalDate): Pair<Int, Int> {
            var due = 0; var done = 0
            val key = date.toString()
            for (h in habits) {
                val v = habitVersion(h, date, versions[h.id].orEmpty()) ?: continue
                due++
                if ((logs[h.id to key]?.value ?: 0) >= v.target) done++
            }
            return due to done
        }
    }
    fun habitsDone(date: LocalDate, data: GrowthBackup) = HabitIndex(data).counts(date).second
    fun periodStart(date: LocalDate, period: String) = when (period) {
        "WEEKLY" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        "MONTHLY" -> date.withDayOfMonth(1)
        else -> date
    }
    fun goalProgress(goal: GrowthGoal, date: LocalDate, data: GrowthBackup, history: List<Completion>): Long {
        val start = maxOf(periodStart(date, goal.period), LocalDate.parse(goal.createdDate))
        val end = minOf(date, goal.archivedDate?.let { LocalDate.parse(it).minusDays(1) } ?: date)
        if (end < start) return 0
        fun inPeriod(d: String) = d >= start.toString() && d <= end.toString()
        return when (goal.kind) {
            "FOCUS_MINUTES" -> data.sessions.filter { inPeriod(it.localDate) }.sumOf { it.focusedMs } / 60_000
            "TASKS_DONE" -> history.count { inPeriod(it.date) && it.status in listOf("ON_TIME", "LATE") }.toLong()
            "HABITS_DONE" -> HabitIndex(data).let { index -> generateSequence(start) { it.plusDays(1).takeIf { d -> d <= end } }.sumOf { index.counts(it).second.toLong() } }
            else -> data.goalLogs.filter { it.goalId == goal.id && inPeriod(it.date) }.sumOf { it.value.toLong() }
        }
    }
    data class Activity(val date: String, val xp: Int, val focusMinutes: Long, val tasks: Int, val habits: Int)
    fun activity(data: GrowthBackup, history: List<Completion>, today: LocalDate): List<Activity> {
        val tasks = history.filter { it.status in listOf("ON_TIME", "LATE") }.groupBy { it.date }
        val study = data.sessions.groupBy { it.localDate }
        val index = HabitIndex(data)
        val days = (tasks.keys + study.keys + data.habitLogs.map { it.date }).filter { it <= today.toString() }.distinct().sorted()
        return days.map { d ->
            val t = tasks[d].orEmpty(); val minutes = study[d].orEmpty().sumOf { it.focusedMs } / 60_000
            val habits = index.counts(LocalDate.parse(d)).second
            Activity(d, t.sumOf { if (it.status == "ON_TIME") 10L else 6L }.coerceAtMost(100).toInt() +
                minutes.coerceAtMost(120).toInt() + (habits * 8).coerceAtMost(80), minutes, t.size, habits)
        }.filter { it.xp > 0 }
    }
    data class Motivation(val xp: Long, val level: Long, val streak: Int, val best: Int, val activeDays: Int, val bestFocus: Long,
        val todayActive: Boolean, val weekDays: Int, val weekBlocks: Int, val canRecover: Boolean)
    fun motivation(data: GrowthBackup, history: List<Completion>, today: LocalDate): Motivation {
        val activity = activity(data, history, today)
        val days = activity.map { LocalDate.parse(it.date) }.toSet()
        val recovery = data.recovery.map { LocalDate.parse(it.date) }.filter { it <= today }.toSet()
        val connected = (days + recovery).sorted()
        var running = 0; var best = 0; var prev: LocalDate? = null
        for (d in connected) {
            running = if (prev?.plusDays(1) == d) running + 1 else 1
            best = maxOf(best, running); prev = d
        }
        val streak = if (prev == today || prev == today.minusDays(1)) running else 0
        val week = periodStart(today, "WEEKLY")
        val yesterday = today.minusDays(1)
        val canRecover = yesterday !in days && yesterday !in recovery && today.minusDays(2) in days &&
            recovery.none { it >= today.minusDays(7) }
        val xp = activity.sumOf { it.xp.toLong() }
        return Motivation(xp, xp / 100 + 1, streak, best, days.size, activity.maxOfOrNull { it.focusMinutes } ?: 0,
            today in days, days.count { it >= week }, data.sessions.count { it.localDate >= week.toString() &&
                it.localDate <= today.toString() && it.status == "COMPLETED" }, canRecover)
    }
}
