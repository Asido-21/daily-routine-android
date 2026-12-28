package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class AnalyticsRulesTest {
    private val day = LocalDate.of(2026, 12, 26)
    private val zone = ZoneId.of("Asia/Dhaka")
    private val p = ScheduleRules.plannedAt(day, 8, 0, zone)
    private fun row(status: String, actual: Long? = null, reason: String? = null, tracked: Boolean = true) =
        ReportOccurrence(1, day, "Study", p, actual, status, reason, null, null, tracked)

    @Test fun pendingAndRestLogsAreNotInPunctualityDenominator() {
        val m = AnalyticsRules.metrics(listOf(row("ON_TIME", p - 60_000), row("LATE", p + 40 * 60_000, "Busy"),
            row("MISSED"), row("PENDING"), row("SKIPPED", p, "Busy"), row("LATE", p + 100 * 60_000, "Rest", false)))
        assertEquals(5, m.planned)
        assertEquals(25, m.onTimePercent)
        assertEquals(20.0, m.averageDelayMinutes!!, 0.001)
        assertEquals(listOf("Busy" to 2), m.reasons)
    }

    @Test fun reportUsesEffectiveScheduleAndMissedVersusPending() {
        val task = DailyTask(1, "Read", 8, 0, createdDate = day.minusDays(2).toString())
        val v = RoutinePlanner.defaultSchedule(task)
        val override = TaskPostponement(1, day.toString(), p, 10, 0)
        val rows = AnalyticsRules.occurrences(listOf(task), emptyList(), listOf(v), setOf(day.minusDays(1).toString()),
            listOf(override), day.minusDays(2), day, ScheduleRules.plannedAt(day, 9, 0, zone), zone)
        assertEquals(listOf("MISSED", "PENDING"), rows.map { it.status })
        assertEquals(p, rows.last().originalPlannedAt)
        assertEquals(ScheduleRules.plannedAt(day, 10, 0, zone), rows.last().plannedAt)
    }

    @Test fun csvEscapesQuotesNewlinesAndSpreadsheetFormulas() {
        assertEquals("\"read, \"\"book\"\"\"", AnalyticsRules.csvCell("read, \"book\""))
        assertEquals("\"'=2+3\"", AnalyticsRules.csvCell("=2+3"))
        assertEquals("\"line\nbreak\"", AnalyticsRules.csvCell("line\nbreak"))
    }

    @Test fun noResolvedTasksHasNoRateOrAverage() {
        val m = AnalyticsRules.metrics(listOf(row("PENDING")))
        assertNull(m.onTimePercent)
        assertNull(m.averageDelayMinutes)
    }
}
