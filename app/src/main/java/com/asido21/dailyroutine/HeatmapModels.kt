package com.asido21.dailyroutine

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

data class HeatCell(val date: LocalDate, val level: Int, val description: String, val rest: Boolean = false, val available: Boolean = true)
data class HeatWeek(val start: LocalDate, val month: String, val cells: List<HeatCell>)

object HeatmapModels {
    private val month = DateTimeFormatter.ofPattern("MMM")
    private val full = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy")
    fun weeks(end: LocalDate, count: Int, cell: (LocalDate) -> HeatCell): List<HeatWeek> {
        val last = end.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val first = last.minusWeeks((count - 1).toLong())
        return List(count) { i ->
            val start = first.plusWeeks(i.toLong())
            val dates = List(7) { start.plusDays(it.toLong()) }
            HeatWeek(start, dates.firstOrNull { it.dayOfMonth == 1 }?.format(month) ?: if (i == 0) start.format(month) else "",
                dates.map { day -> if (day > end) HeatCell(day, 0, "", available = false) else cell(day) })
        }
    }
    fun routines(end: LocalDate, count: Int, days: Map<LocalDate, DayProgress>, rest: Set<String>): List<HeatWeek> =
        weeks(end, count) { date ->
            val info = days[date]
            val isRest = date.toString() in rest
            val detail = when {
                isRest -> "planned rest"
                info == null || info.required == 0 -> "no scheduled tasks"
                else -> "${info.onTime} of ${info.required} on time"
            }
            HeatCell(date, progressLevel(info), "${date.format(full)}, $detail", rest = isRest)
        }
    fun prayers(end: LocalDate, count: Int, days: Map<LocalDate, Int>): List<HeatWeek> {
        val start = days.keys.minOrNull()
        return weeks(end, count) { date ->
            val n = if (start == null || date < start) null else days[date] ?: 0
            HeatCell(date, PrayerRules.level(n), "${date.format(full)}, ${n?.let { "$it of 5 prayers logged" } ?: "not tracked"}")
        }
    }
    fun growth(end: LocalDate, count: Int, study: Boolean, data: GrowthBackup): List<HeatWeek> {
        // Single indexing pass; no full-history filtering inside each date cell.
        val minutesByDay = if (study) data.sessions.groupingBy { it.localDate }.fold(0L) { sum, session -> sum + session.focusedMs } else emptyMap()
        val earliest = if (study) minutesByDay.keys.minOrNull() else null
        val versions = if (study) emptyMap() else data.versions.groupBy { it.habitId }
        val logs = if (study) emptyMap() else data.habitLogs.associateBy { it.habitId to it.date }
        return weeks(end, count) { date ->
            val code = date.toString()
            if (study) {
                val minutes = (minutesByDay[code] ?: 0L) / 60_000L
                val level = if (earliest == null || code < earliest) 0 else when {
                    minutes == 0L -> 1; minutes < 30L -> 2; minutes < 90L -> 3; else -> 4
                }
                HeatCell(date, level, "${date.format(full)}, " + if (level == 0) "not tracked" else "$minutes study minutes")
            } else {
                var due = 0; var done = 0
                data.habits.forEach { h ->
                    val v = GrowthRules.habitVersion(h, date, versions[h.id].orEmpty())
                    if (v != null) {
                        due++
                        if ((logs[h.id to code]?.value ?: 0) >= v.target) done++
                    }
                }
                val level = when { due == 0 -> 0; done == 0 -> 1; done == due -> 4; done * 2 < due -> 2; else -> 3 }
                HeatCell(date, level, "${date.format(full)}, " + if (due == 0) "no habits due" else "$done of $due habits completed")
            }
        }
    }
}
