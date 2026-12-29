package com.asido21.dailyroutine

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

object GrowthBackupCodec {
    private fun obj(vararg entries: Pair<String, Any?>) = JSONObject().apply { entries.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }
    private fun <T> arr(values: List<T>, block: (T) -> JSONObject) = JSONArray().apply { values.forEach { put(block(it)) } }
    private fun <T> JSONObject.rows(name: String, max: Int = 100_000, block: (JSONObject) -> T): List<T> {
        val rows = getJSONArray(name); require(rows.length() <= max) { "Too many $name entries" }
        return List(rows.length()) { block(rows.getJSONObject(it)) }
    }
    private fun JSONObject.nullable(key: String) = if (isNull(key)) null else getString(key)
    fun encode(d: GrowthBackup): JSONObject = obj(
        "timer" to d.timer.let { obj("subject" to it.subject, "mode" to it.mode, "focus" to it.focusMinutes,
            "short" to it.shortMinutes, "long" to it.longMinutes, "every" to it.longEvery, "cycles" to it.cycles) },
        "sessions" to arr(d.sessions) { obj("id" to it.id, "subject" to it.subject, "start" to it.startedAt, "end" to it.endedAt,
            "ms" to it.focusedMs, "status" to it.status, "date" to it.localDate, "zone" to it.zoneId) },
        "habits" to arr(d.habits) { obj("id" to it.id, "name" to it.name, "created" to it.createdDate, "archived" to it.archivedDate) },
        "versions" to arr(d.versions) { obj("id" to it.habitId, "from" to it.effectiveFrom, "target" to it.target, "unit" to it.unit, "mask" to it.dayMask) },
        "habitLogs" to arr(d.habitLogs) { obj("id" to it.habitId, "date" to it.date, "value" to it.value, "updated" to it.updatedAt) },
        "goals" to arr(d.goals) { obj("id" to it.id, "name" to it.name, "period" to it.period, "kind" to it.kind,
            "target" to it.target, "unit" to it.unit, "created" to it.createdDate, "archived" to it.archivedDate) },
        "goalLogs" to arr(d.goalLogs) { obj("id" to it.goalId, "date" to it.date, "value" to it.value) },
        "journal" to arr(d.journal) { obj("date" to it.date, "note" to it.note, "win" to it.win, "tomorrow" to it.tomorrow, "edited" to it.editedAt) },
        "motivation" to d.motivation.let { obj("enabled" to it.enabled, "nudgeEnabled" to it.nudgeEnabled, "nudgeMinute" to it.nudgeMinute) },
        "recovery" to arr(d.recovery) { obj("date" to it.date, "used" to it.usedAt) }
    )
    fun decode(j: JSONObject): GrowthBackup = GrowthBackup(
        timer = j.getJSONObject("timer").let { FocusTimer(subject = it.getString("subject"), mode = it.getString("mode"),
            focusMinutes = it.getInt("focus"), shortMinutes = it.getInt("short"), longMinutes = it.getInt("long"), longEvery = it.getInt("every"), cycles = it.getInt("cycles")) },
        sessions = j.rows("sessions") { StudySession(it.getString("id"), it.getString("subject"), it.getLong("start"), it.getLong("end"),
            it.getLong("ms"), it.getString("status"), it.getString("date"), it.getString("zone")) },
        habits = j.rows("habits", 5000) { Habit(it.getLong("id"), it.getString("name"), it.getString("created"), it.nullable("archived")) },
        versions = j.rows("versions") { HabitVersion(it.getLong("id"), it.getString("from"), it.getInt("target"), it.getString("unit"), it.getInt("mask")) },
        habitLogs = j.rows("habitLogs") { HabitLog(it.getLong("id"), it.getString("date"), it.getInt("value"), it.getLong("updated")) },
        goals = j.rows("goals", 5000) { GrowthGoal(it.getLong("id"), it.getString("name"), it.getString("period"), it.getString("kind"),
            it.getInt("target"), it.getString("unit"), it.getString("created"), it.nullable("archived")) },
        goalLogs = j.rows("goalLogs") { GoalLog(it.getLong("id"), it.getString("date"), it.getInt("value")) },
        journal = j.rows("journal", 20000) { JournalEntry(it.getString("date"), it.getString("note"), it.getString("win"), it.getString("tomorrow"), it.getLong("edited")) },
        motivation = j.getJSONObject("motivation").let { MotivationSettings(enabled = it.getBoolean("enabled"), nudgeEnabled = it.getBoolean("nudgeEnabled"), nudgeMinute = it.getInt("nudgeMinute")) },
        recovery = j.rows("recovery", 20000) { RecoveryDay(it.getString("date"), it.getLong("used")) }
    ).also { validate(it) }
    private fun date(s: String) = runCatching { LocalDate.parse(s).let { it.year in 1900..2200 && it.toString() == s } }.getOrDefault(false)
    private fun span(start: String, end: String?) = date(start) && (end == null || (date(end) && end >= start))
    private fun name(s: String) = s.isNotBlank() && s.length <= 80
    fun validate(d: GrowthBackup) {
        val t = d.timer
        require(t.id == 1 && t.subject.length <= 80 && t.mode in GrowthRules.modes && t.focusMinutes in 1..180 &&
            t.shortMinutes in 1..60 && t.longMinutes in 1..90 && t.longEvery in 1..12 && t.cycles in 0..1_000_000) { "Invalid focus settings" }
        require(d.sessions.distinctBy { it.id }.size == d.sessions.size && d.sessions.all {
            it.id.isNotBlank() && it.id.length <= 100 && name(it.subject) && it.focusedMs in 1..43_200_000 &&
                it.startedAt > 0 && it.endedAt > 0 && it.status in listOf("COMPLETED", "ENDED_EARLY", "MANUAL") &&
                date(it.localDate) && runCatching { ZoneId.of(it.zoneId) }.isSuccess
        }) { "Invalid study session" }
        val habits = d.habits.associateBy { it.id }
        val goals = d.goals.associateBy { it.id }
        require(habits.size == d.habits.size && d.habits.all { it.id > 0 && name(it.name) && span(it.createdDate, it.archivedDate) }) { "Invalid habits" }
        require(d.versions.distinctBy { it.habitId to it.effectiveFrom }.size == d.versions.size &&
            d.versions.all { it.habitId in habits && date(it.effectiveFrom) && it.effectiveFrom >= habits.getValue(it.habitId).createdDate &&
                it.target in 1..100000 && it.unit.isNotBlank() && it.unit.length <= 24 && it.dayMask in 1..127 } &&
            d.habits.all { h -> d.versions.any { it.habitId == h.id && it.effectiveFrom == h.createdDate } }) { "Invalid habit schedules" }
        require(d.habitLogs.distinctBy { it.habitId to it.date }.size == d.habitLogs.size &&
            d.habitLogs.all { it.habitId in habits && date(it.date) && it.value in 1..100000 && it.updatedAt > 0 &&
                GrowthRules.habitVersion(habits.getValue(it.habitId), LocalDate.parse(it.date), d.versions) != null }) { "Invalid habit logs" }
        require(goals.size == d.goals.size && d.goals.all { it.id > 0 && name(it.name) && span(it.createdDate, it.archivedDate) &&
            it.period in GrowthRules.periods && it.kind in GrowthRules.kinds && it.target in 1..100000 && it.unit.isNotBlank() && it.unit.length <= 24 }) { "Invalid goals" }
        require(d.goalLogs.distinctBy { it.goalId to it.date }.size == d.goalLogs.size && d.goalLogs.all {
            it.goalId in goals && date(it.date) && it.value in 1..100000 && goals.getValue(it.goalId).let { g ->
                g.kind == "MANUAL" && it.date >= g.createdDate && (g.archivedDate == null || it.date < g.archivedDate) }
        }) { "Invalid goal logs" }
        require(d.journal.distinctBy { it.date }.size == d.journal.size && d.journal.all { date(it.date) && it.editedAt > 0 &&
            it.note.length <= 10000 && it.win.length <= 2000 && it.tomorrow.length <= 2000 }) { "Invalid journal" }
        require(d.motivation.id == 1 && d.motivation.nudgeMinute in 0..1439 && d.recovery.distinctBy { it.date }.size == d.recovery.size &&
            d.recovery.all { date(it.date) && it.usedAt > 0 }) { "Invalid motivation settings" }
    }
    fun csv(d: GrowthBackup): String = buildString {
        fun row(vararg cells: String?) {
            append((cells.toList() + List(5) { null }).joinToString(",") { AnalyticsRules.csvCell(it) }).append("\r\n")
        }
        d.sessions.forEach { s ->
            val z = ZoneId.of(s.zoneId)
            fun stamp(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(z).toOffsetDateTime().toString()
            row(s.localDate, "STUDY", s.subject, stamp(s.startedAt), stamp(s.endedAt), s.status, null, "Focused milliseconds: ${s.focusedMs}", null, null, null, null, s.zoneId)
        }
        d.habitLogs.forEach { l ->
            val h = d.habits.firstOrNull { it.id == l.habitId } ?: return@forEach
            val v = GrowthRules.habitVersion(h, LocalDate.parse(l.date), d.versions)
            row(l.date, "HABIT", h.name, null, null, if (v != null && l.value >= v.target) "COMPLETE" else "LOGGED", null,
                "${l.value} ${v?.unit.orEmpty()} (target ${v?.target ?: 0})", null, null, null, null, null)
        }
        d.goalLogs.forEach { l ->
            val g = d.goals.firstOrNull { it.id == l.goalId } ?: return@forEach
            row(l.date, "GOAL", g.name, null, null, "LOGGED", null, "${l.value} ${g.unit}", null, null, null, null, null)
        }
        // Journal is intentionally JSON-only, as CSV is often opened in spreadsheets and shared.
    }
}
