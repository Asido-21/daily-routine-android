package com.asido21.dailyroutine

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class LogKind(val label: String, val shortLabel: String, val isMeal: Boolean) {
    WAKE("Wake up", "Wake", false),
    BRUSH("Brush teeth", "Brush", false),
    MEAL("Meal", "Meal", true),
    BREAKFAST("Breakfast", "Breakfast", true),
    LUNCH("Lunch", "Lunch", true),
    DINNER("Dinner", "Dinner", true),
    SNACK("Snack", "Snack", true),
    FAJR("Fajr", "Fajr", false),
    DHUHR("Dhuhr", "Dhuhr", false),
    ASR("Asr", "Asr", false),
    MAGHRIB("Maghrib", "Maghrib", false),
    ISHA("Isha", "Isha", false),
    JUMMAH("Jumu’ah", "Jumu’ah", false);

    val isPrayer: Boolean get() = this in PrayerRules.allKinds

    companion object {
        fun fromStored(value: String): LogKind? = entries.firstOrNull { it.name == value }
    }
}

object ActivityRules {
    const val MAX_KCAL = 99_999
    const val MAX_NOTE = 250

    fun validCalories(input: String): Boolean {
        val clean = input.trim()
        return clean.isEmpty() || (clean.all { it.isDigit() } && clean.toIntOrNull()?.let { it in 0..MAX_KCAL } == true)
    }

    fun zoneFor(entry: ActivityEntry): ZoneId =
        runCatching { ZoneId.of(entry.zoneId) }.getOrDefault(ZoneId.systemDefault())

    fun makeEntry(kind: LogKind, timestamp: Long, zone: ZoneId): ActivityEntry =
        ActivityEntry(
            kind = PrayerRules.kindForDate(kind, Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()).name,
            occurredAt = timestamp,
            localDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate().toString(),
            zoneId = zone.id
        )

    fun edit(
        entry: ActivityEntry,
        kind: LogKind,
        date: LocalDate,
        hour: Int,
        minute: Int,
        calorieText: String,
        note: String
    ): ActivityEntry {
        require(!kind.isMeal || validCalories(calorieText))
        require(hour in 0..23 && minute in 0..59)
        val zone = zoneFor(entry)
        val original = Instant.ofEpochMilli(entry.occurredAt).atZone(zone)
        val sameTime = original.toLocalDate() == date && original.hour == hour && original.minute == minute
        // Editing a description or calories must not trim seconds from the automatic timestamp.
        val selected = date.atTime(hour, minute)
        require(sameTime || zone.rules.getValidOffsets(selected).isNotEmpty()) { "Unavailable local time" }
        val timestamp = if (sameTime) entry.occurredAt else selected.atZone(zone).toInstant().toEpochMilli()
        val actualDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
        val assignedDate = if (sameTime && kind.isPrayer && LogKind.fromStored(entry.kind)?.isPrayer == true)
            runCatching { LocalDate.parse(entry.localDate) }.getOrDefault(actualDate) else actualDate
        return entry.copy(
            kind = PrayerRules.kindForDate(kind, assignedDate).name,
            occurredAt = timestamp,
            localDate = assignedDate.toString(),
            zoneId = zone.id,
            caloriesKcal = if (kind.isMeal) calorieText.trim().toIntOrNull() else null,
            note = note.trim().take(MAX_NOTE).takeIf { it.isNotEmpty() }
        )
    }

    fun loggedCalories(entries: List<ActivityEntry>): Long =
        entries.filter { LogKind.fromStored(it.kind)?.isMeal == true }.sumOf { it.caloriesKcal?.toLong() ?: 0L }
}
