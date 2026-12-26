package com.asido21.dailyroutine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ScheduleRulesTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val date = LocalDate.of(2026, 12, 26)
    private val planned = ScheduleRules.plannedAt(date, 8, 0, zone)

    @Test fun doneBeforeOrWithinGraceIsOnTime() {
        assertEquals("ON_TIME", ScheduleRules.status(planned, planned - 1, false))
        assertEquals("ON_TIME", ScheduleRules.status(planned, planned, false))
        assertEquals("ON_TIME", ScheduleRules.status(planned, planned + 30 * 60_000L, false))
    }
    @Test fun doneAfterGraceIsLate() {
        assertEquals("LATE", ScheduleRules.status(planned, planned + 30 * 60_000L + 1, false))
    }
    @Test fun warningOnlyWithinLastFiveMinutes() {
        assertEquals(false, ScheduleRules.warningEligible(planned + 24 * 60_000L, planned))
        assertEquals(true, ScheduleRules.warningEligible(planned + 25 * 60_000L, planned))
        assertEquals(true, ScheduleRules.warningEligible(planned + 30 * 60_000L, planned))
        assertEquals(false, ScheduleRules.warningEligible(planned + 31 * 60_000L, planned))
    }

    @Test fun skipAlwaysWins() {
        assertEquals("SKIPPED", ScheduleRules.status(planned, planned + 90 * 60_000L, true))
    }
    @Test fun beforeReminderSchedulesToday() {
        assertEquals(date, ScheduleRules.nextDate(planned - 60_000, 8, 0, zone, false))
    }
    @Test fun catchesUpInsideGrace() {
        assertEquals(date, ScheduleRules.nextDate(planned + 5 * 60_000, 8, 0, zone, false))
    }
    @Test fun afterGraceOrHandledSchedulesTomorrow() {
        assertEquals(date.plusDays(1), ScheduleRules.nextDate(planned + 31 * 60_000, 8, 0, zone, false))
        assertEquals(date.plusDays(1), ScheduleRules.nextDate(planned, 8, 0, zone, true))
    }
    @Test fun daylightSavingsUsesCalendarDateNot24HourInterval() {
        val transition = LocalDate.of(2026, 3, 28)
        val dayOne = ScheduleRules.plannedAt(transition, 8, 0, zone)
        val dayTwo = ScheduleRules.plannedAt(transition.plusDays(1), 8, 0, zone)
        assertEquals(23L * 60 * 60_000, dayTwo - dayOne)
    }
}
