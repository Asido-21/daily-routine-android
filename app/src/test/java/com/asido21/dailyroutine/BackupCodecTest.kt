package com.asido21.dailyroutine

import org.junit.Assert.*
import org.junit.Test

class BackupCodecTest {
    private val date = "2026-12-25"
    private val task = DailyTask(1, "Study, math", 8, 0, createdDate = date)
    private val backup = RoutineBackup(listOf(task),
        listOf(Completion(1, date, task.name, 1000, 2000, "ON_TIME", originalPlannedAt = 900, zoneId = "Asia/Dhaka")),
        listOf(ActivityEntry(1, "JUMMAH", 2000, 2000, date, "Asia/Dhaka", note = "At mosque")),
        listOf(RoutinePlanner.defaultSchedule(task).copy(dayMask = 31, priority = 2, earlyMask = 3)),
        listOf(TaskPostponement(1, date, 900, 8, 10)), listOf(RestDay("2026-12-26", "Vacation")),
        PrayerSettings(mode = "MANUAL", jummahMinute = 780, enabledMask = 32))

    @Test fun completeBackupRoundTrips() {
        assertEquals(backup, BackupCodec.decode(BackupCodec.encode(backup)))
    }

    @Test fun duplicatePrayerIsRejectedBeforeAnyRestore() {
        assertTrue(runCatching { BackupCodec.validate(backup.copy(activities =
            backup.activities + backup.activities[0].copy(id = 2, kind = "DHUHR"))) }.isFailure)
    }

    @Test fun legacyVersionOneBackupStillRestores() {
        val legacy = org.json.JSONObject(BackupCodec.encode(backup)).apply {
            put("version", 1); remove("growth")
        }
        assertEquals(backup, BackupCodec.decode(legacy.toString()))
    }

    @Test fun malformedOrUnknownJsonCannotRestore() {
        assertTrue(runCatching { BackupCodec.decode("{}") }.isFailure)
        assertTrue(runCatching { BackupCodec.validate(backup.copy(schedules = backup.schedules.map { it.copy(taskId = 999) })) }.isFailure)
    }
}
