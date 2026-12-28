package com.asido21.dailyroutine

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class PrayerPlan(val date: LocalDate, val times: Map<LogKind, Long>, val unavailable: Boolean = false)

object PrayerTimetable {
    val methods = linkedMapOf("KARACHI" to "Karachi (18° / 18°)", "MUSLIM_WORLD_LEAGUE" to "Muslim World League",
        "NORTH_AMERICA" to "North America (ISNA)", "EGYPTIAN" to "Egyptian", "UMM_AL_QURA" to "Umm al-Qura")
    val highLatitudeRules = linkedMapOf("TWILIGHT_ANGLE" to "Twilight angle", "MIDDLE_OF_THE_NIGHT" to "Middle of night",
        "SEVENTH_OF_THE_NIGHT" to "One seventh of night")

    fun enabled(settings: PrayerSettings, kind: LogKind): Boolean =
        PrayerRules.allKinds.indexOf(kind).let { it >= 0 && settings.enabledMask and (1 shl it) != 0 }

    fun valid(settings: PrayerSettings): Boolean =
        settings.id == 1 && settings.mode in listOf("OFF", "CALCULATED", "MANUAL") &&
            settings.latitude.isFinite() && settings.latitude in -90.0..90.0 &&
            settings.longitude.isFinite() && settings.longitude in -180.0..180.0 &&
            settings.method in methods.keys && settings.asr in listOf("HANAFI", "SHAFI") &&
            settings.highLatitude in highLatitudeRules.keys && settings.enabledMask in 0..63 &&
            listOf(settings.manualFajr, settings.manualDhuhr, settings.manualAsr, settings.manualMaghrib, settings.manualIsha)
                .all { it in 0..1439 } &&
            (settings.jummahMinute == null || settings.jummahMinute in 0..1439) &&
            (settings.mode != "MANUAL" || manualOrdered(settings)) &&
            listOf(settings.fajrOffset, settings.dhuhrOffset, settings.asrOffset, settings.maghribOffset, settings.ishaOffset).all { it in -60..60 }

    fun manualOrdered(settings: PrayerSettings): Boolean =
        listOf(settings.manualFajr, settings.manualDhuhr, settings.manualAsr, settings.manualMaghrib)
            .zipWithNext().all { (a, b) -> a < b } &&
            (settings.manualIsha > settings.manualMaghrib || settings.manualIsha < settings.manualFajr)

    fun calculate(settings: PrayerSettings, date: LocalDate, zone: ZoneId): PrayerPlan {
        if (settings.mode == "OFF" || !valid(settings)) return PrayerPlan(date, emptyMap(), settings.mode != "OFF")
        fun at(minute: Int, day: LocalDate = date): Long? {
            val local = day.atTime(minute / 60, minute % 60)
            if (zone.rules.getValidOffsets(local).isEmpty()) return null
            return local.atZone(zone).toInstant().toEpochMilli()
        }
        val ordinary = if (settings.mode == "MANUAL") {
            val raw = listOf(settings.manualFajr, settings.manualDhuhr, settings.manualAsr, settings.manualMaghrib, settings.manualIsha)
            if (!manualOrdered(settings)) return PrayerPlan(date, emptyMap(), true)
            val times = raw.mapIndexed { index, minute ->
                at(minute, if (index == 4 && minute < settings.manualFajr) date.plusDays(1) else date)
            }
            listOf(LogKind.FAJR, LogKind.DHUHR, LogKind.ASR, LogKind.MAGHRIB, LogKind.ISHA)
                .zip(times).mapNotNull { (kind, time) -> time?.let { kind to it } }.toMap()
        } else runCatching {
            val params = CalculationMethod.valueOf(settings.method).getParameters()
            params.madhab = Madhab.valueOf(settings.asr)
            params.highLatitudeRule = HighLatitudeRule.valueOf(settings.highLatitude)
            // The library is pure Java, operates entirely offline, and returns UTC Date values.
            // Refuse malformed results (e.g. no sunrise/sunset during polar day/night).
            val p = PrayerTimes(Coordinates(settings.latitude, settings.longitude),
                DateComponents(date.year, date.monthValue, date.dayOfMonth), params)
            val raw = listOf(p.fajr, p.sunrise, p.dhuhr, p.asr, p.maghrib, p.isha).map { it?.time ?: error("No solar time") }
            require(raw.zipWithNext().all { (a, b) -> a < b })
            require(raw.take(5).all { ScheduleRules.localDate(it, zone) == date })
            require(ScheduleRules.localDate(raw[5], zone) in date..date.plusDays(1))
            require(raw[5] - raw[0] < 26L * 60 * 60 * 1000)
            val adjusted = listOf(raw[0] + settings.fajrOffset * 60_000L, raw[2] + settings.dhuhrOffset * 60_000L,
                raw[3] + settings.asrOffset * 60_000L, raw[4] + settings.maghribOffset * 60_000L, raw[5] + settings.ishaOffset * 60_000L)
            require(adjusted.zipWithNext().all { (a, b) -> a < b })
            require(adjusted.take(4).all { ScheduleRules.localDate(it, zone) == date })
            require(ScheduleRules.localDate(adjusted.last(), zone) in date..date.plusDays(1))
            listOf(LogKind.FAJR, LogKind.DHUHR, LogKind.ASR, LogKind.MAGHRIB, LogKind.ISHA).zip(adjusted).toMap()
        }.getOrElse { return PrayerPlan(date, emptyMap(), true) }
        val result = ordinary.toMutableMap()
        if (PrayerRules.kindForDate(LogKind.DHUHR, date) == LogKind.JUMMAH) {
            result.remove(LogKind.DHUHR)
            // A mosque's congregational time is not an astronomical calculation.
            settings.jummahMinute?.let { at(it)?.let { time -> result[LogKind.JUMMAH] = time } }
        }
        return PrayerPlan(date, result, ordinary.size != 5)
    }

    fun label(plan: PrayerPlan, kind: LogKind, zone: ZoneId): String? = plan.times[kind]?.let {
        val time = Instant.ofEpochMilli(it).atZone(zone)
        val suffix = when { time.toLocalDate() > plan.date -> " (+1d)"; time.toLocalDate() < plan.date -> " (−1d)"; else -> "" }
        String.format(java.util.Locale.ROOT, "%02d:%02d", time.hour, time.minute) + suffix
    }
}
