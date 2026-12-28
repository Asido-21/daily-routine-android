package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PrayerTimetableTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private val friday = LocalDate.of(2026, 12, 25)
    private val manual = PrayerSettings(mode = "MANUAL", jummahMinute = 13 * 60 + 15, enabledMask = 33)

    @Test fun manualFridayUsesExplicitCongregationalTime() {
        val plan = PrayerTimetable.calculate(manual, friday, zone)
        assertFalse(plan.times.containsKey(LogKind.DHUHR))
        assertEquals(ScheduleRules.plannedAt(friday, 13, 15, zone), plan.times[LogKind.JUMMAH])
        assertEquals(5, plan.times.size)
        assertTrue(PrayerTimetable.enabled(manual, LogKind.FAJR))
        assertTrue(PrayerTimetable.enabled(manual, LogKind.JUMMAH))
        assertFalse(PrayerTimetable.enabled(manual, LogKind.DHUHR))
    }

    @Test fun fridayWithoutCongregationTimeDoesNotInventOne() {
        val plan = PrayerTimetable.calculate(manual.copy(jummahMinute = null), friday, zone)
        assertEquals(4, plan.times.size)
        assertFalse(plan.times.containsKey(LogKind.JUMMAH))
    }

    @Test fun offOrInvalidCoordinatesDisableCalculation() {
        assertTrue(PrayerTimetable.calculate(PrayerSettings(), friday, zone).times.isEmpty())
        assertFalse(PrayerTimetable.valid(PrayerSettings(mode = "CALCULATED", latitude = Double.NaN)))
        assertTrue(PrayerTimetable.calculate(PrayerSettings(mode = "CALCULATED", latitude = 91.0), friday, zone).unavailable)
    }

    @Test fun manualTimesThatAreOutOfOrderAreRejected() {
        assertTrue(PrayerTimetable.calculate(manual.copy(manualAsr = 100), friday, zone).unavailable)
    }

    @Test fun manualIshaCanCrossMidnightWhileOwningOriginalDate() {
        val plan = PrayerTimetable.calculate(manual.copy(manualIsha = 15), friday, zone)
        assertEquals(ScheduleRules.plannedAt(friday.plusDays(1), 0, 15, zone), plan.times[LogKind.ISHA])
        assertEquals(friday, plan.date)
        assertFalse(plan.unavailable)
    }

    @Test fun calculatedDhakaTimesAreOrderedAndSeasonallyPlausible() {
        val date = friday.plusDays(1)
        val setting = PrayerSettings(mode = "CALCULATED", latitude = 23.81, longitude = 90.41, method = "KARACHI")
        val plan = PrayerTimetable.calculate(setting, date, zone)
        assertFalse(plan.unavailable)
        val times = PrayerRules.dailyKinds(date).map { plan.times.getValue(it) }
        assertTrue(times.zipWithNext().all { (a,b) -> a < b })
        val fajr = java.time.Instant.ofEpochMilli(times.first()).atZone(zone)
        val maghrib = java.time.Instant.ofEpochMilli(times[3]).atZone(zone)
        assertTrue(fajr.hour in 4..6)
        assertTrue(maghrib.hour in 17..18)
    }
}
