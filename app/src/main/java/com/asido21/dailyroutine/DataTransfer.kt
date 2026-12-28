package com.asido21.dailyroutine

import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.ZoneId

object DataTransfer {
    suspend fun snapshot(app: RoutineApp): RoutineBackup = app.database.withTransaction {
        RoutineBackup(app.dao.allTasks(), app.dao.allCompletions(), app.activityDao.all(), app.dao.schedules(),
            app.dao.allPostponements(), app.dao.restDays(), app.dao.prayerSettings(), app.growthDao.snapshot())
    }

    suspend fun export(context: Context, uri: Uri, json: Boolean) = withContext(Dispatchers.IO) {
        val app = context.applicationContext as RoutineApp
        val data = snapshot(app)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val text = if (json) BackupCodec.encode(data) else {
            val earliest = (data.tasks.map { it.createdDate } + data.completions.map { it.date })
                .minOrNull()?.let { LocalDate.parse(it) } ?: today
            // Never synthesize decades of obligations if an edited date is accidentally ancient.
            // All existing records still export, even when older than the inferred reporting horizon.
            val start = maxOf(earliest, today.minusYears(10))
            val generated = AnalyticsRules.occurrences(data.tasks, data.completions, data.schedules,
                data.restDays.map { it.date }.toSet(), data.postponements, start, today, System.currentTimeMillis(), zone)
            val older = data.completions.filter { it.date < start.toString() || it.date > today.toString() }.map {
                ReportOccurrence(it.taskId, LocalDate.parse(it.date), it.taskName, it.plannedAt, it.actualAt, it.status,
                    it.reason, it.note, it.originalPlannedAt, false, it.zoneId)
            }
            AnalyticsRules.taskCsv((older + generated).sortedBy { it.date }, data.activities, zone) + GrowthBackupCodec.csv(data.growth)
        }
        require(text.toByteArray(Charsets.UTF_8).size <= BackupCodec.MAX_BYTES) { "Export is too large" }
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            ?: error("Cannot open destination")
    }

    suspend fun read(context: Context, uri: Uri): RoutineBackup = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: error("Cannot open backup")
        val data = input.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                require(output.size() + n <= BackupCodec.MAX_BYTES) { "Backup exceeds 25 MB" }
                output.write(buffer, 0, n)
            }
            output.toString(Charsets.UTF_8.name())
        }
        BackupCodec.decode(data)
    }

    suspend fun restore(context: Context, data: RoutineBackup) = withContext(Dispatchers.IO) {
        val app = context.applicationContext as RoutineApp
        BackupCodec.validate(data)
        val previousIds = app.database.withTransaction {
            val ids = app.dao.allTasks().map { it.id }
            app.dao.clearReminders(); app.dao.clearGraceReceipts(); app.dao.clearPrayerReceipts()
            app.dao.clearCompletions(); app.dao.clearPostponements(); app.dao.clearSchedules(); app.dao.clearRestDays()
            app.activityDao.clear(); app.dao.clearPrayerSettings(); app.dao.clearTasks()
            app.dao.insertTasks(data.tasks)
            app.dao.insertSchedules(data.schedules)
            app.dao.insertCompletions(data.completions)
            app.dao.insertPostponements(data.postponements)
            app.dao.saveRestDays(data.restDays)
            app.activityDao.insertAll(data.activities)
            data.prayer?.let { app.dao.savePrayerSettings(it) }
            app.growthDao.replace(data.growth)
            ids
        }
        // Cancel old pending alarms and notifications only after a fully successful transaction.
        try {
            previousIds.forEach { AlarmScheduler.cancel(context, it) }
            PrayerAlarmScheduler.cancelAll(context)
            context.getSystemService(NotificationManager::class.java).cancelAll()
            AlarmScheduler.rescheduleAll(context)
            true
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (_: Exception) { false }
    }
}
