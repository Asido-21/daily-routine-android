package com.asido21.dailyroutine

import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

data class ReportOccurrence(
    val taskId: Long, val date: LocalDate, val name: String, val plannedAt: Long,
    val actualAt: Long?, val status: String, val reason: String?, val note: String?,
    val originalPlannedAt: Long?, val tracked: Boolean, val zoneId: String? = null
)

data class TaskMetrics(val planned: Int, val onTime: Int, val late: Int, val skipped: Int, val missed: Int,
                       val pending: Int, val averageDelayMinutes: Double?, val reasons: List<Pair<String, Int>>) {
    val resolved get() = onTime + late + skipped + missed
    val onTimePercent: Int? get() = if (resolved == 0) null else onTime * 100 / resolved
    val completed get() = onTime + late
}

object AnalyticsRules {
    fun occurrences(
        tasks: List<DailyTask>, history: List<Completion>, schedules: List<TaskSchedule>, rest: Set<String>,
        postponements: List<TaskPostponement>, from: LocalDate, through: LocalDate, now: Long, zone: ZoneId
    ): List<ReportOccurrence> {
        if (from > through) return emptyList()
        val logs = history.groupBy { it.date }.mapValues { (_, v) -> v.associateBy { it.taskId } }
        val versions = schedules.groupBy { it.taskId }
        val overrides = postponements.associateBy { it.taskId to it.date }
        val result = mutableListOf<ReportOccurrence>()
        var date = from
        while (date <= through) {
            val key = date.toString()
            val dayLogs = logs[key].orEmpty()
            val consumed = mutableSetOf<Long>()
            for (task in tasks) {
                val version = RoutinePlanner.scheduleAt(task, date, versions[task.id].orEmpty())
                val log = dayLogs[task.id]
                val tracked = key !in rest && key >= task.createdDate &&
                    (log != null || RoutinePlanner.occurs(task, date, version))
                if (!tracked && log == null) continue
                consumed.add(task.id)
                val override = overrides[task.id to key]
                val planned = log?.plannedAt ?: RoutinePlanner.plan(task, date, zone, version, override)
                result += ReportOccurrence(task.id, date, log?.taskName ?: task.name, planned, log?.actualAt,
                    log?.status ?: if (now > planned + ScheduleRules.GRACE_MS || date < ScheduleRules.localDate(now, zone)) "MISSED" else "PENDING",
                    log?.reason, log?.note, log?.originalPlannedAt ?: override?.originalPlannedAt, tracked, log?.zoneId)
            }
            dayLogs.values.filter { it.taskId !in consumed }.forEach { log ->
                result += ReportOccurrence(log.taskId, date, log.taskName, log.plannedAt, log.actualAt, log.status,
                    log.reason, log.note, log.originalPlannedAt, false, log.zoneId)
            }
            date = date.plusDays(1)
        }
        return result.sortedWith(compareBy<ReportOccurrence> { it.date }.thenBy { it.plannedAt }.thenBy { it.taskId })
    }

    fun metrics(occurrences: List<ReportOccurrence>): TaskMetrics {
        val tracked = occurrences.filter { it.tracked }
        fun count(status: String) = tracked.count { it.status == status }
        val completed = tracked.filter { it.status in listOf("ON_TIME", "LATE") && it.actualAt != null }
        val avg = completed.takeIf { it.isNotEmpty() }?.map { maxOf(0L, it.actualAt!! - it.plannedAt) / 60_000.0 }?.average()
        val reasons = tracked.filter { it.status in listOf("LATE", "SKIPPED") }.mapNotNull { it.reason?.takeIf(String::isNotBlank) }
            .groupingBy { it }.eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        return TaskMetrics(tracked.size, count("ON_TIME"), count("LATE"), count("SKIPPED"), count("MISSED"), count("PENDING"), avg, reasons)
    }

    // RFC 4180-style quoting and spreadsheet formula-injection guard for user-entered text.
    fun csvCell(raw: String?): String {
        val value = raw.orEmpty()
        val clean = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@') || value.startsWith('\t') ||
            value.startsWith('\r') || value.startsWith('\n')) "'$value" else value
        return "\"" + clean.replace("\"", "\"\"") + "\""
    }

    fun taskCsv(rows: List<ReportOccurrence>, activities: List<ActivityEntry>, zone: ZoneId): String {
        fun stamp(value: Long?, rowZone: ZoneId) = value?.let { Instant.ofEpochMilli(it).atZone(rowZone).toOffsetDateTime().toString() }
        val header = listOf("date", "type", "task_or_activity", "planned_time", "actual_time", "status", "reason", "note",
            "original_planned_time", "tracked", "calories_kcal", "captured_at", "recorded_zone", "protein_g", "carbs_g", "fat_g", "nutrition_source", "estimate_note")
        return buildString {
            append(header.joinToString(",") { csvCell(it) }).append("\r\n")
            rows.forEach { row ->
                val rowZone = row.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
                append(listOf(row.date.toString(), "TASK", row.name, stamp(row.plannedAt, rowZone), stamp(row.actualAt, rowZone),
                    row.status, row.reason, row.note, stamp(row.originalPlannedAt, rowZone), row.tracked.toString(), null, null, row.zoneId, null, null, null, null, null)
                    .joinToString(",") { csvCell(it) }).append("\r\n")
            }
            activities.forEach { a ->
                val localZone = ActivityRules.zoneFor(a)
                append(listOf(a.localDate, if (LogKind.fromStored(a.kind)?.isPrayer == true) "PRAYER" else "ACTIVITY",
                    a.kind, null, Instant.ofEpochMilli(a.occurredAt).atZone(localZone).toOffsetDateTime().toString(), "LOGGED",
                    null, a.note, null, null, a.caloriesKcal?.toString(),
                    Instant.ofEpochMilli(a.capturedAt).atZone(localZone).toOffsetDateTime().toString(), a.zoneId, a.proteinG?.toString(), a.carbsG?.toString(), a.fatG?.toString(), a.nutritionSource, a.estimateNote)
                    .joinToString(",") { csvCell(it) }).append("\r\n")
            }
        }
    }
}
