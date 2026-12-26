package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class StreakRulesTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val today = LocalDate.of(2026, 12, 26)
    private val yesterday = today.minusDays(1)
    private val task = DailyTask(1, "Study", 8, 0, createdDate = today.minusDays(2).toString())
    private fun at(date: LocalDate, hour: Int, minute: Int = 0) = ScheduleRules.plannedAt(date, hour, minute, zone)
    private fun log(date: LocalDate, status: String, id: Long = 1) = Completion(
        id, date.toString(), "Study", at(date, 8), at(date, if (status == "LATE") 9 else 8), status
    )

    @Test fun pendingTodayPreservesYesterdayAndBest() {
        val result = StreakRules.summarize(listOf(task), listOf(
            log(today.minusDays(2), "ON_TIME"), log(yesterday, "ON_TIME")
        ), today, at(today, 8, 15), zone)
        assertEquals(2, result.punctuality)
        assertEquals(2, result.consistency)
        assertTrue(result.days.last().punctualityStillPossible)
    }

    @Test fun completionLateBreaksPunctualityButNotConsistency() {
        val result = StreakRules.summarize(listOf(task), listOf(
            log(today.minusDays(2), "ON_TIME"), log(yesterday, "ON_TIME"), log(today, "LATE")
        ), today, at(today, 9), zone)
        assertEquals(3, result.consistency)
        assertEquals(0, result.punctuality)
        assertEquals(2, result.bestPunctuality)
    }

    @Test fun missingDayBreaksStreakEvenIfAppNotOpened() {
        val result = StreakRules.summarize(listOf(task),
            listOf(log(today.minusDays(2), "ON_TIME"), log(today, "ON_TIME")), today, at(today, 8), zone)
        assertEquals(1, result.punctuality)
        assertEquals(1, result.consistency)
    }

    @Test fun overdueTodayBreaksPunctualityButCanStillComplete() {
        val result = StreakRules.summarize(listOf(task),
            listOf(log(yesterday, "ON_TIME")), today, at(today, 8, 31), zone)
        assertEquals(0, result.punctuality)
        assertEquals(1, result.consistency)
        assertTrue(result.days.last().completionStillPossible)
    }

    @Test fun newTaskDoesNotRetroactivelyBreakOldDays() {
        val newTask = DailyTask(2, "Brush", 9, 0, createdDate = today.toString())
        val result = StreakRules.summarize(listOf(task, newTask),
            listOf(log(today.minusDays(2), "ON_TIME"), log(yesterday, "ON_TIME")),
            today, at(today, 7), zone)
        assertEquals(2, result.punctuality)
        assertEquals(1, result.days[result.days.lastIndex - 1].required)
        assertEquals(2, result.days.last().required)
    }

    @Test fun removingDueTaskDoesNotEraseTodaysFailure() {
        val archived = task.copy(active = false, archivedDate = today.plusDays(1).toString())
        val result = StreakRules.summarize(listOf(archived), listOf(log(yesterday, "ON_TIME")),
            today, at(today, 9), zone)
        assertEquals(1, result.days.last().required)
        assertEquals(0, result.punctuality)
    }

    @Test fun removingLoggedSkippedTaskDoesNotEraseSkip() {
        val archived = task.copy(active = false, archivedDate = today.toString())
        val result = StreakRules.summarize(listOf(archived), listOf(log(today, "SKIPPED")),
            today, at(today, 7), zone)
        assertEquals(1, result.days.last().required)
        assertEquals(1, result.days.last().skipped)
        assertEquals(0, result.consistency)
    }

    @Test fun noTasksDoesNotManufactureAStreak() {
        val result = StreakRules.summarize(emptyList(), emptyList(), today, at(today, 7), zone)
        assertEquals(0, result.punctuality)
        assertFalse(result.days.last().perfect)
    }

    @Test fun allTasksMustBeOnTimeForPerfectDay() {
        val other = DailyTask(2, "Brush", 7, 0, createdDate = today.toString())
        val result = StreakRules.summarize(listOf(task, other), listOf(log(today, "ON_TIME"), log(today, "LATE", 2)),
            today, at(today, 9), zone)
        assertEquals(0, result.punctuality)
        assertEquals(1, result.consistency)
        assertFalse(result.days.last().perfect)
    }
}
