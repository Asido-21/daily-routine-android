package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PrayerRulesTest {
    private val friday = LocalDate.of(2026, 12, 25)
    private val saturday = friday.plusDays(1)
    private val zone = ZoneId.of("Asia/Dhaka")

    @Test fun fridayReplacesDhuhrWithJummah() {
        assertEquals(listOf(LogKind.FAJR, LogKind.JUMMAH, LogKind.ASR, LogKind.MAGHRIB, LogKind.ISHA), PrayerRules.dailyKinds(friday))
        assertEquals(listOf(LogKind.FAJR, LogKind.DHUHR, LogKind.ASR, LogKind.MAGHRIB, LogKind.ISHA), PrayerRules.dailyKinds(saturday))
    }

    @Test fun editAcrossFridayBoundaryNormalizesMiddayPrayer() {
        val time = friday.atTime(13, 0).atZone(zone).toInstant().toEpochMilli()
        val entry = ActivityRules.makeEntry(LogKind.DHUHR, time, zone)
        assertEquals(LogKind.JUMMAH.name, entry.kind)
        val changed = ActivityRules.edit(entry, LogKind.JUMMAH, saturday, 13, 0, "", "")
        assertEquals(LogKind.DHUHR.name, changed.kind)
        assertEquals(time, changed.capturedAt)
    }

    @Test fun duplicateMiddayLogsCountOnlyOnceAndOtherDatesAreIgnored() {
        val time = friday.atTime(13, 0).atZone(zone).toInstant().toEpochMilli()
        val prayer = ActivityRules.makeEntry(LogKind.JUMMAH, time, zone)
        val meal = ActivityRules.makeEntry(LogKind.LUNCH, time, zone)
        val anotherDate = ActivityRules.makeEntry(LogKind.FAJR, time + 86_400_000L, zone)
        val count = PrayerRules.logged(friday, listOf(prayer, prayer.copy(kind = "DHUHR"), meal, anotherDate))
        assertEquals(1, count.size)
        assertTrue(count.containsKey(LogKind.JUMMAH))
    }

    @Test fun heatmapLevelsSeparateNoDataFromZeroAndPerfect() {
        assertEquals(0, PrayerRules.level(null))
        assertEquals(1, PrayerRules.level(0))
        assertEquals(2, PrayerRules.level(2))
        assertEquals(3, PrayerRules.level(4))
        assertEquals(4, PrayerRules.level(5))
    }

    @Test fun editingNoteOnMidnightPrayerRetainsOccurrenceDate() {
        val time = saturday.atTime(0, 10).atZone(zone).toInstant().toEpochMilli()
        val entry = ActivityRules.makeEntry(LogKind.ISHA, time, zone).copy(localDate = friday.toString())
        val corrected = ActivityRules.edit(entry, LogKind.ISHA, saturday, 0, 10, "", "After midnight")
        assertEquals(friday.toString(), corrected.localDate)
        assertEquals(time, corrected.occurredAt)
    }
}
