package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CalendarRulesTest {
    private val date = LocalDate.of(2026, 12, 26)
    private val zone = ZoneId.of("Asia/Dhaka")
    private fun at(hour: Int, minute: Int = 0) = ScheduleRules.plannedAt(date, hour, minute, zone)
    private val task = DailyTask(1, "Study", 8, 0, createdDate = date.toString())

    @Test fun overlapIncludesGraceButNotAdjacentEvents() {
        val before = CalendarBlock("Before", at(7), at(8))
        val after = CalendarBlock("After", at(8,30), at(9))
        val intersect = CalendarBlock("Busy", at(8,25), at(9))
        assertEquals(listOf(intersect), CalendarRules.conflicts(at(8), listOf(before, after, intersect)))
    }

    @Test fun suggestionSkipsChainedBusyIntervals() {
        val events = listOf(CalendarBlock("A", at(7,45), at(8,15)), CalendarBlock("B", at(8,35), at(9)))
        assertEquals(at(9), CalendarRules.suggestedTime(at(8), at(7), date, zone, events))
    }

    @Test fun noSlotUntilTomorrowIsRejected() {
        val tomorrow = ScheduleRules.plannedAt(date.plusDays(1), 1, 0, zone)
        assertNull(CalendarRules.suggestedTime(at(23,30), at(23,30), date, zone,
            listOf(CalendarBlock("Night", at(23), tomorrow))))
        assertFalse(CalendarRules.validPostpone(at(23,30), tomorrow, at(23,30), date, zone))
    }

    @Test fun postponeRetainsOriginalAndNormalTomorrowTime() {
        val override = CalendarRules.toPostponement(task, date, at(8), at(10,15), zone)
        assertEquals(at(8), override.originalPlannedAt)
        assertEquals(at(10,15), CalendarRules.effectivePlan(task, date, zone, override))
        assertEquals(ScheduleRules.plannedAt(date.plusDays(1), 8, 0, zone),
            CalendarRules.effectivePlan(task, date.plusDays(1), zone, null))
    }

    @Test fun postponementKeepsTodayFromBecomingOverduePrematurely() {
        val postponement = CalendarRules.toPostponement(task, date, at(8), at(10), zone)
        val summary = StreakRules.summarize(listOf(task), emptyList(), date, at(9), zone, listOf(postponement))
        assertEquals(0, summary.days.last().overdue)
        assertTrue(summary.days.last().punctualityStillPossible)
    }
}
