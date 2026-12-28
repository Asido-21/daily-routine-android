package com.asido21.dailyroutine

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class RoutinePlannerTest {
    private val friday = LocalDate.of(2026, 12, 25)
    private val saturday = friday.plusDays(1)
    private val sunday = friday.plusDays(2)
    private val zone = ZoneId.of("Asia/Dhaka")
    private val task = DailyTask(1, "Study", 8, 0, createdDate = friday.toString())
    private val base = RoutinePlanner.defaultSchedule(task)

    @Test fun weekdayMaskAndWeekendTime() {
        val weekdays = base.copy(dayMask = 31)
        assertTrue(RoutinePlanner.occurs(task, friday, weekdays))
        assertFalse(RoutinePlanner.occurs(task, saturday, weekdays))
        val hybrid = base.copy(weekendHour = 10, weekendMinute = 15)
        assertEquals(10, RoutinePlanner.atTime(task, saturday, hybrid).hour)
        assertEquals(15, RoutinePlanner.atTime(task, sunday, hybrid).minute)
        assertEquals(8, RoutinePlanner.atTime(task, friday, hybrid).hour)
    }

    @Test fun oneTimeOccursOnlyOnChosenDate() {
        val once = base.copy(oneTimeDate = saturday.toString())
        assertFalse(RoutinePlanner.occurs(task, friday, once))
        assertTrue(RoutinePlanner.occurs(task, saturday, once))
        assertFalse(RoutinePlanner.occurs(task, sunday, once))
    }

    @Test fun versionChangeDoesNotRewritePastSchedule() {
        val next = base.copy(effectiveFrom = saturday.toString(), dayMask = 96, hour = 12)
        assertEquals(base, RoutinePlanner.scheduleAt(task.copy(hour = 12), friday, listOf(next, base)))
        assertEquals(next, RoutinePlanner.scheduleAt(task, saturday, listOf(base, next)))
    }

    @Test fun restDayOrUnscheduledDayPausesStreak() {
        val oldPlan = ScheduleRules.plannedAt(friday, 8, 0, zone)
        val log = Completion(1, friday.toString(), "Study", oldPlan, oldPlan, "ON_TIME")
        val summary = StreakRules.summarize(listOf(task), listOf(log), sunday,
            ScheduleRules.plannedAt(sunday, 7, 0, zone), zone, schedules = listOf(base.copy(dayMask = 31)),
            restDays = setOf(saturday.toString()))
        assertEquals(1, summary.punctuality)
        assertEquals(0, summary.days.last().required)
        assertEquals(0, summary.days[1].required)
    }

    @Test fun restDoesNotIncludeLoggedOccurrenceInTarget() {
        val p = ScheduleRules.plannedAt(friday, 8,0, zone)
        val log = Completion(1, friday.toString(), "Study", p, p, "ON_TIME")
        assertTrue(StreakRules.eligibleTasks(listOf(task), listOf(log), friday, listOf(base), setOf(friday.toString())).isEmpty())
    }

    @Test fun multipleEarlyReminderOffsetsAreIndependent() {
        assertEquals(listOf(5, 30), RoutinePlanner.earlyOffsets(base.copy(earlyMask = 5)))
        assertEquals(emptyList<Int>(), RoutinePlanner.earlyOffsets(base))
        assertFalse(RoutinePlanner.valid(base.copy(dayMask = 0)))
    }
}
