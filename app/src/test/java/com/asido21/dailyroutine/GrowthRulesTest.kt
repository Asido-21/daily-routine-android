package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class GrowthRulesTest {
    private val day = LocalDate.parse("2026-12-29")
    @Test fun timerUsesMonotonicClockOnSameBoot() {
        val t = GrowthRules.start(FocusTimer(focusMinutes = 1), 1000000, 5000, 4, "token")
        assertEquals(30000L, GrowthRules.remaining(t, 5000000, 35000, 4))
    }
    @Test fun rebootUsesWallClockAndClamps() {
        val t = GrowthRules.start(FocusTimer(focusMinutes = 1), 1000000, 5000, 4, "token")
        assertEquals(40000L, GrowthRules.remaining(t, 1020000, 1, 5))
        assertEquals(0L, GrowthRules.remaining(t, 1100000, 1, 5))
        assertEquals(60000L, GrowthRules.remaining(t, 900000, 1, 5))
    }
    @Test fun pauseAndResumePreserveDurationAndToken() {
        val t = GrowthRules.start(FocusTimer(focusMinutes = 1), 1000000, 5000, 4, "token")
        val p = GrowthRules.pause(t, 1020000, 25000, 4)
        assertEquals(40000L, GrowthRules.remaining(p, 2000000, 100000, 4))
        val r = GrowthRules.start(p, 2000000, 100000, 4, "another")
        assertEquals("token", r.token)
        assertEquals(60000L, r.durationMs)
        assertEquals(40000L, r.remainingMs)
    }
    @Test fun longBreakAfterConfiguredBlocks() {
        val next = GrowthRules.afterFinish(FocusTimer(cycles = 3), true)
        assertEquals("LONG_BREAK", next.mode)
        assertEquals(4, next.cycles)
        assertEquals("FOCUS", GrowthRules.afterFinish(next, true).mode)
    }
    @Test fun habitScheduleVersionsPreserveHistory() {
        val h = Habit(1, "Reading", day.minusDays(1).toString())
        val v = listOf(HabitVersion(1, h.createdDate, 1, "page"), HabitVersion(1, day.toString(), 10, "pages", 2))
        assertEquals(1, GrowthRules.habitVersion(h, day.minusDays(1), v)?.target)
        assertEquals(10, GrowthRules.habitVersion(h, day, v)?.target)
        assertNull(GrowthRules.habitVersion(h, day.plusDays(1), v))
        assertNull(GrowthRules.habitVersion(h.copy(archivedDate = day.toString()), day, v))
    }
    @Test fun goalsExcludeRecordsBeforeCreation() {
        val g = GrowthGoal(1, "Study", "WEEKLY", "FOCUS_MINUTES", 60, "min", day.toString())
        val before = StudySession("1", "Math", 1, 2, 60000, "MANUAL", day.minusDays(1).toString(), "UTC")
        val now = before.copy(id = "2", localDate = day.toString(), focusedMs = 1800000)
        assertEquals(30L, GrowthRules.goalProgress(g, day, GrowthBackup(sessions = listOf(before, now)), emptyList()))
        assertEquals(day.minusDays(1), GrowthRules.periodStart(day, "WEEKLY"))
        assertEquals(day.withDayOfMonth(1), GrowthRules.periodStart(day, "MONTHLY"))
    }
    @Test fun recoveryDoesNotEarnXpOrCountAsActiveDay() {
        val s = StudySession("1", "Math", 1, 2, 60000, "MANUAL", day.minusDays(2).toString(), "UTC")
        val data = GrowthBackup(sessions = listOf(s))
        val m = GrowthRules.motivation(data, emptyList(), day)
        assertTrue(m.canRecover)
        val recovered = GrowthRules.motivation(data.copy(recovery = listOf(RecoveryDay(day.minusDays(1).toString(), 1))), emptyList(), day)
        assertEquals(m.xp, recovered.xp)
        assertEquals(1, recovered.activeDays)
        assertEquals(2, recovered.streak)
        assertFalse(recovered.canRecover)
    }
    @Test fun xpCappedAndUndoRecalculates() {
        val s = StudySession("1", "Math", 1, 2, 10 * 3600000L, "MANUAL", day.toString(), "UTC")
        assertEquals(120L, GrowthRules.motivation(GrowthBackup(sessions = listOf(s)), emptyList(), day).xp)
        assertEquals(0L, GrowthRules.motivation(GrowthBackup(), emptyList(), day).xp)
    }
    @Test fun growthBackupRoundTrip() {
        val h = Habit(1, "Reading", day.toString())
        val data = GrowthBackup(habits = listOf(h), versions = listOf(HabitVersion(1, day.toString(), 3, "pages")),
            habitLogs = listOf(HabitLog(1, day.toString(), 3, 1)), journal = listOf(JournalEntry(day.toString(), "Note", "Win", "Plan", 1)))
        assertEquals(data, GrowthBackupCodec.decode(GrowthBackupCodec.encode(data)))
    }
}
