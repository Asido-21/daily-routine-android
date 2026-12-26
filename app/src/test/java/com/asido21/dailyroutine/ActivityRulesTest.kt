package com.asido21.dailyroutine

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ActivityRulesTest {
    val zone = ZoneId.of("Asia/Dhaka")
    val date = LocalDate.of(2026, 12, 26)
    val timestamp = date.atTime(8, 0, 42).atZone(zone).toInstant().toEpochMilli()

    @Test fun oneTapCapturesExactTimestampAndLocalDate() {
        val entry = ActivityRules.makeEntry(LogKind.WAKE, timestamp, zone)
        assertEquals(timestamp, entry.occurredAt)
        assertEquals(timestamp, entry.capturedAt)
        assertEquals(date.toString(), entry.localDate)
        assertEquals(zone.id, entry.zoneId)
        assertNull(entry.caloriesKcal)
    }

    @Test fun calorieEntryIsOptionalAndZeroIsValid() {
        val entry = ActivityRules.makeEntry(LogKind.MEAL, timestamp, zone)
        assertTrue(ActivityRules.validCalories(""))
        assertTrue(ActivityRules.validCalories("0"))
        assertTrue(ActivityRules.validCalories("1200"))
        assertNull(ActivityRules.edit(entry, LogKind.MEAL, date, 8, 0, "", "").caloriesKcal)
        assertEquals(0, ActivityRules.edit(entry, LogKind.MEAL, date, 8, 0, "0", "").caloriesKcal)
    }

    @Test fun invalidCaloriesAreRejected() {
        listOf("-5", "3.5", "abc", "100000", "99999999999999999").forEach {
            assertFalse(ActivityRules.validCalories(it))
        }
    }

    @Test fun addingMealDetailsPreservesSecondsAndOriginalCapture() {
        val entry = ActivityRules.makeEntry(LogKind.MEAL, timestamp, zone)
        val edited = ActivityRules.edit(entry, LogKind.LUNCH, date, 8, 0, "550", "Rice and vegetables")
        assertEquals(timestamp, edited.occurredAt)
        assertEquals(timestamp, edited.capturedAt)
        assertEquals(550, edited.caloriesKcal)
        assertEquals("Rice and vegetables", edited.note)
        assertEquals(LogKind.LUNCH.name, edited.kind)
    }

    @Test fun correctingDateMovesEntryButPreservesCaptureTimestamp() {
        val entry = ActivityRules.makeEntry(LogKind.BRUSH, timestamp, zone)
        val corrected = ActivityRules.edit(entry, LogKind.BRUSH, date.minusDays(1), 23, 30, "", "")
        assertEquals(date.minusDays(1).toString(), corrected.localDate)
        assertEquals(timestamp, corrected.capturedAt)
        assertEquals(date.minusDays(1).atTime(23,30).atZone(zone).toInstant().toEpochMilli(), corrected.occurredAt)
    }

    @Test fun nonMealsCannotCarryCalorieValue() {
        val entry = ActivityRules.makeEntry(LogKind.MEAL, timestamp, zone)
        val changed = ActivityRules.edit(entry, LogKind.BRUSH, date, 8, 0, "400", "")
        assertNull(changed.caloriesKcal)
    }

    @Test fun totalCountsOnlyKnownMealValues() {
        val meal = ActivityRules.makeEntry(LogKind.LUNCH, timestamp, zone)
        val snack = ActivityRules.makeEntry(LogKind.SNACK, timestamp, zone)
        val unknown = ActivityRules.makeEntry(LogKind.DINNER, timestamp, zone)
        val brush = ActivityRules.makeEntry(LogKind.BRUSH, timestamp, zone)
        assertEquals(700L, ActivityRules.loggedCalories(listOf(
            meal.copy(caloriesKcal = 500), snack.copy(caloriesKcal = 200), unknown,
            brush.copy(caloriesKcal = 100)
        )))
    }

    @Test fun skippedDaylightSavingsHourCannotBeSelected() {
        val helsinki = ZoneId.of("Europe/Helsinki")
        val spring = LocalDate.of(2026, 3, 29)
        val entry = ActivityRules.makeEntry(LogKind.WAKE, spring.atTime(2,0).atZone(helsinki).toInstant().toEpochMilli(), helsinki)
        assertTrue(runCatching { ActivityRules.edit(entry, LogKind.WAKE, spring, 3, 30, "", "") }.isFailure)
    }
}
