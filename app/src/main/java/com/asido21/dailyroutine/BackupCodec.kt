package com.asido21.dailyroutine

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

data class RoutineBackup(
    val tasks: List<DailyTask>,
    val completions: List<Completion>,
    val activities: List<ActivityEntry>,
    val schedules: List<TaskSchedule>,
    val postponements: List<TaskPostponement>,
    val restDays: List<RestDay>,
    val prayer: PrayerSettings?,
    val growth: GrowthBackup = GrowthBackup()
)

object BackupCodec {
    const val FORMAT = "daily-routine-backup"
    const val VERSION = 3
    const val MAX_BYTES = 25 * 1024 * 1024
    private fun obj(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply {
        pairs.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
    }
    private fun <T> array(entries: List<T>, encode: (T) -> JSONObject): JSONArray = JSONArray().apply {
        entries.forEach { put(encode(it)) }
    }
    private fun JSONObject.str(key: String): String? = if (isNull(key)) null else getString(key)
    private fun JSONObject.int(key: String): Int? = if (isNull(key)) null else getInt(key)
    private fun JSONObject.long(key: String): Long? = if (isNull(key)) null else getLong(key)
    private fun <T> JSONObject.rows(key: String, max: Int, decode: (JSONObject) -> T): List<T> {
        val values = getJSONArray(key)
        require(values.length() <= max) { "Too many $key entries" }
        return List(values.length()) { decode(values.getJSONObject(it)) }
    }

    fun encode(snapshot: RoutineBackup): String = obj(
        "format" to FORMAT, "version" to VERSION, "exportedAt" to System.currentTimeMillis(),
        "growth" to GrowthBackupCodec.encode(snapshot.growth),
        "tasks" to array(snapshot.tasks) { t -> obj("id" to t.id, "name" to t.name, "hour" to t.hour, "minute" to t.minute,
            "active" to t.active, "createdDate" to t.createdDate, "archivedDate" to t.archivedDate) },
        "completions" to array(snapshot.completions) { c -> obj("taskId" to c.taskId, "date" to c.date, "taskName" to c.taskName,
            "plannedAt" to c.plannedAt, "actualAt" to c.actualAt, "status" to c.status, "reason" to c.reason, "note" to c.note,
            "reasonPending" to c.reasonPending, "originalPlannedAt" to c.originalPlannedAt, "zoneId" to c.zoneId) },
        "activities" to array(snapshot.activities) { a -> obj("id" to a.id, "kind" to a.kind, "occurredAt" to a.occurredAt,
            "capturedAt" to a.capturedAt, "localDate" to a.localDate, "zoneId" to a.zoneId, "caloriesKcal" to a.caloriesKcal, "note" to a.note, "proteinG" to a.proteinG, "carbsG" to a.carbsG,
            "fatG" to a.fatG, "nutritionSource" to a.nutritionSource, "estimateNote" to a.estimateNote) },
        "schedules" to array(snapshot.schedules) { s -> obj("taskId" to s.taskId, "effectiveFrom" to s.effectiveFrom,
            "hour" to s.hour, "minute" to s.minute, "dayMask" to s.dayMask, "oneTimeDate" to s.oneTimeDate,
            "weekendHour" to s.weekendHour, "weekendMinute" to s.weekendMinute, "category" to s.category,
            "priority" to s.priority, "earlyMask" to s.earlyMask) },
        "postponements" to array(snapshot.postponements) { p -> obj("taskId" to p.taskId, "date" to p.date,
            "originalPlannedAt" to p.originalPlannedAt, "hour" to p.hour, "minute" to p.minute) },
        "restDays" to array(snapshot.restDays) { r -> obj("date" to r.date, "note" to r.note) },
        "prayer" to snapshot.prayer?.let { s -> obj("id" to s.id, "mode" to s.mode, "latitude" to s.latitude,
            "longitude" to s.longitude, "method" to s.method, "asr" to s.asr, "highLatitude" to s.highLatitude,
            "manualFajr" to s.manualFajr, "manualDhuhr" to s.manualDhuhr, "manualAsr" to s.manualAsr,
            "manualMaghrib" to s.manualMaghrib, "manualIsha" to s.manualIsha, "jummahMinute" to s.jummahMinute,
            "enabledMask" to s.enabledMask, "fajrOffset" to s.fajrOffset, "dhuhrOffset" to s.dhuhrOffset,
            "asrOffset" to s.asrOffset, "maghribOffset" to s.maghribOffset, "ishaOffset" to s.ishaOffset) }
    ).toString(2)

    fun decode(text: String): RoutineBackup {
        val root = JSONObject(text)
        require(root.getString("format") == FORMAT && root.getInt("version") in 1..VERSION) { "Unsupported backup format" }
        require(root.has("prayer") && (root.isNull("prayer") || root.optJSONObject("prayer") != null)) { "Invalid prayer settings object" }
        val data = RoutineBackup(
            growth = if (root.getInt("version") == 1) GrowthBackup() else GrowthBackupCodec.decode(root.getJSONObject("growth")),
            tasks = root.rows("tasks", 5000) { j -> DailyTask(j.getLong("id"), j.getString("name"), j.getInt("hour"), j.getInt("minute"),
                j.getBoolean("active"), j.getString("createdDate"), j.str("archivedDate")) },
            completions = root.rows("completions", 100_000) { j -> Completion(j.getLong("taskId"), j.getString("date"),
                j.getString("taskName"), j.getLong("plannedAt"), j.getLong("actualAt"), j.getString("status"),
                j.str("reason"), j.str("note"), j.getBoolean("reasonPending"), j.long("originalPlannedAt"), j.str("zoneId")) },
            activities = root.rows("activities", 100_000) { j -> ActivityEntry(j.getLong("id"), j.getString("kind"),
                j.getLong("occurredAt"), j.getLong("capturedAt"), j.getString("localDate"), j.getString("zoneId"), j.int("caloriesKcal"), j.str("note"),
                j.int("proteinG"), j.int("carbsG"), j.int("fatG"), j.str("nutritionSource"), j.str("estimateNote")) },
            schedules = root.rows("schedules", 100_000) { j -> TaskSchedule(j.getLong("taskId"), j.getString("effectiveFrom"),
                j.getInt("hour"), j.getInt("minute"), j.getInt("dayMask"), j.str("oneTimeDate"),
                j.int("weekendHour"), j.int("weekendMinute"), j.getString("category"), j.getInt("priority"), j.getInt("earlyMask")) },
            postponements = root.rows("postponements", 100_000) { j -> TaskPostponement(j.getLong("taskId"), j.getString("date"),
                j.getLong("originalPlannedAt"), j.getInt("hour"), j.getInt("minute")) },
            restDays = root.rows("restDays", 20_000) { j -> RestDay(j.getString("date"), j.getString("note")) },
            prayer = root.optJSONObject("prayer")?.let { j -> PrayerSettings(j.getInt("id"), j.getString("mode"),
                j.getDouble("latitude"), j.getDouble("longitude"), j.getString("method"), j.getString("asr"),
                j.getString("highLatitude"), j.getInt("manualFajr"), j.getInt("manualDhuhr"), j.getInt("manualAsr"),
                j.getInt("manualMaghrib"), j.getInt("manualIsha"), j.int("jummahMinute"), j.getInt("enabledMask"),
                j.getInt("fajrOffset"), j.getInt("dhuhrOffset"), j.getInt("asrOffset"), j.getInt("maghribOffset"), j.getInt("ishaOffset")) }
        )
        validate(data)
        return data
    }

    private fun validDate(value: String): Boolean = runCatching {
        val date = LocalDate.parse(value)
        date.year in 1900..2200 && date.toString() == value
    }.getOrDefault(false)

    fun validate(data: RoutineBackup) {
        GrowthBackupCodec.validate(data.growth)
        val ids = data.tasks.map { it.id }.toSet()
        require(ids.size == data.tasks.size && ids.all { it > 0 }) { "Duplicate or invalid task IDs" }
        require(data.tasks.all { it.name.isNotBlank() && it.name.length <= 80 && it.hour in 0..23 && it.minute in 0..59 &&
            validDate(it.createdDate) && (it.archivedDate == null || validDate(it.archivedDate)) }) { "Invalid task" }
        require(data.schedules.distinctBy { it.taskId to it.effectiveFrom }.size == data.schedules.size &&
            data.schedules.all { it.taskId in ids && validDate(it.effectiveFrom) &&
                (it.oneTimeDate == null || validDate(it.oneTimeDate)) && RoutinePlanner.valid(it) }) { "Invalid task schedule" }
        require(data.completions.distinctBy { it.taskId to it.date }.size == data.completions.size &&
            data.completions.all { it.taskId in ids && validDate(it.date) && it.status in listOf("ON_TIME", "LATE", "SKIPPED") &&
                it.plannedAt > 0 && it.actualAt > 0 && it.taskName.length <= 80 &&
                (it.reason?.length ?: 0) <= 1000 && (it.note?.length ?: 0) <= 1000 &&
                (it.zoneId == null || runCatching { ZoneId.of(it.zoneId) }.isSuccess) }) { "Invalid completion" }
        require(data.activities.distinctBy { it.id }.size == data.activities.size &&
            data.activities.all { it.id > 0 && LogKind.fromStored(it.kind) != null && validDate(it.localDate) &&
                (it.caloriesKcal == null || it.caloriesKcal in 0..ActivityRules.MAX_KCAL) &&
                listOf(it.proteinG, it.carbsG, it.fatG).all { v -> v == null || v in 0..ActivityRules.MAX_MACRO } &&
                (it.nutritionSource == null || it.nutritionSource in listOf("MANUAL", "GEMINI_ESTIMATE", "EDITED_ESTIMATE")) &&
                (it.estimateNote?.length ?: 0) <= 500 &&
                (it.note?.length ?: 0) <= ActivityRules.MAX_NOTE && runCatching { ZoneId.of(it.zoneId) }.isSuccess }) { "Invalid activity" }
        val prayerKeys = data.activities.filter { LogKind.fromStored(it.kind)?.isPrayer == true }.map {
            it.localDate to PrayerRules.kindForDate(LogKind.fromStored(it.kind)!!, LocalDate.parse(it.localDate))
        }
        require(prayerKeys.distinct().size == prayerKeys.size) { "Duplicate prayer entries" }
        require(data.postponements.distinctBy { it.taskId to it.date }.size == data.postponements.size &&
            data.postponements.all { it.taskId in ids && validDate(it.date) && it.hour in 0..23 && it.minute in 0..59 &&
                it.originalPlannedAt > 0 }) { "Invalid postponed task" }
        require(data.restDays.distinctBy { it.date }.size == data.restDays.size &&
            data.restDays.all { validDate(it.date) && it.note.length <= 80 }) { "Invalid rest day" }
        require(data.prayer == null || PrayerTimetable.valid(data.prayer)) { "Invalid prayer timetable" }
    }
}
