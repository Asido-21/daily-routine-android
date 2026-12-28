package com.asido21.dailyroutine

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

private const val PRAYER_CHANNEL = "prayer_times"
private const val PRAYER_ALERT = "com.asido21.dailyroutine.PRAYER_ALERT"
private const val PRAYER_LOG = "com.asido21.dailyroutine.PRAYER_LOG"

object PrayerAlarmScheduler {
    private val mutex = Mutex()
    private const val RECOVERY_MS = 5 * 60_000L

    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(PRAYER_CHANNEL, "Prayer reminders", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun alarm(context: Context, kind: LogKind, date: String = "", planned: Long = 0): PendingIntent =
        PendingIntent.getBroadcast(context, 0, Intent(context, PrayerReceiver::class.java).apply {
            action = PRAYER_ALERT
            data = Uri.parse("routine://prayer-alarm/${kind.name}")
            putExtra("kind", kind.name); putExtra("date", date); putExtra("planned", planned)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun cancelAll(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        PrayerRules.allKinds.forEach {
            manager.cancel(alarm(context, it))
            context.getSystemService(NotificationManager::class.java).cancel("prayer-${it.name}", 1)
        }
    }

    private suspend fun alreadyLogged(dao: ActivityDao, date: String, kind: LogKind): Boolean =
        kind in PrayerRules.logged(LocalDate.parse(date), dao.entriesOfKinds(date, PrayerRules.allKinds.map { it.name }))

    suspend fun reschedule(context: Context) = mutex.withLock {
        val app = context.applicationContext as RoutineApp
        val dao = app.dao
        val settings = dao.prayerSettings() ?: PrayerSettings()
        val manager = context.getSystemService(AlarmManager::class.java)
        if (!AlarmScheduler.permitted(context) || settings.mode == "OFF") {
            cancelAll(context)
            return@withLock
        }
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = ScheduleRules.localDate(now, zone)
        dao.prunePrayerReceipts(today.minusDays(8).toString())
        // Include yesterday and the following week: Isha can cross midnight, Friday occurs once a week.
        val candidates = (-1L..8L).map { PrayerTimetable.calculate(settings, today.plusDays(it), zone) }
        for (kind in PrayerRules.allKinds) {
            var next: Pair<String, Long>? = null
            if (PrayerTimetable.enabled(settings, kind)) {
                val future = candidates.mapNotNull { plan -> plan.times[kind]?.let { plan.date.toString() to it } }
                    .filter { (_, planned) -> planned >= now - RECOVERY_MS }.sortedBy { it.second }
                for ((date, planned) in future) {
                    if (!dao.prayerNotified(kind.name, date, planned) &&
                        !alreadyLogged(app.activityDao, date, kind)) {
                        next = date to planned; break
                    }
                }
            }
            try {
                if (next == null) manager.cancel(alarm(context, kind))
                else manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(now + 1000, next.second),
                    alarm(context, kind, next.first, next.second))
            } catch (e: SecurityException) { Log.w("PrayerAlarm", "Exact alarm access unavailable", e) }
        }
    }

    internal suspend fun logged(dao: ActivityDao, date: LocalDate, kind: LogKind): Boolean =
        alreadyLogged(dao, date.toString(), kind)

    fun cancelNotification(context: Context, kind: LogKind) {
        context.getSystemService(NotificationManager::class.java).cancel("prayer-${kind.name}", 1)
    }

    fun show(context: Context, kind: LogKind, date: String, planned: Long): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(PRAYER_CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE)
        val log = PendingIntent.getBroadcast(context, 0, Intent(context, PrayerReceiver::class.java).apply {
            action = PRAYER_LOG
            data = Uri.parse("routine://prayer-log/${kind.name}/$date")
            putExtra("kind", kind.name); putExtra("date", date); putExtra("planned", planned)
        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, PRAYER_CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder).setContentTitle("${kind.label} prayer")
            .setContentText("Scheduled ${calendarTime(planned)} • tap Log prayer when completed")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open)
            .addAction(0, "Log prayer", log).build()
        return try { manager.notify("prayer-${kind.name}", 1, notification); true } catch (_: SecurityException) { false }
    }

    fun recoverable(now: Long, planned: Long) = now >= planned && now <= planned + RECOVERY_MS
}

class PrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in listOf(PRAYER_ALERT, PRAYER_LOG)) return
        val kind = intent.getStringExtra("kind")?.let(LogKind::fromStored)?.takeIf { it.isPrayer } ?: return
        val date = intent.getStringExtra("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        val planned = intent.getLongExtra("planned", -1L)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as RoutineApp
                val zone = ZoneId.systemDefault()
                val now = System.currentTimeMillis()
                val settings = app.dao.prayerSettings() ?: PrayerSettings()
                val current = PrayerTimetable.calculate(settings, date, zone).times[kind]
                if (planned != current || !PrayerTimetable.enabled(settings, kind)) return@launch
                if (intent.action == PRAYER_ALERT && PrayerAlarmScheduler.recoverable(now, planned)) {
                    if (!app.dao.prayerNotified(kind.name, date.toString(), planned) &&
                        !PrayerAlarmScheduler.logged(app.activityDao, date, kind)) {
                        // Record the attempt even if notifications are disabled, preventing a rapid retry loop.
                        app.dao.markPrayerNotified(PrayerReceipt(kind.name, date.toString(), planned))
                        PrayerAlarmScheduler.show(context, kind, date.toString(), planned)
                    }
                } else if (intent.action == PRAYER_LOG && now >= planned && date >= ScheduleRules.localDate(now, zone).minusDays(1)) {
                    app.database.withTransaction {
                        if (!PrayerAlarmScheduler.logged(app.activityDao, date, kind)) {
                            app.activityDao.insert(ActivityRules.makeEntry(kind, now, zone).copy(kind = kind.name, localDate = date.toString()))
                        }
                    }
                    PrayerAlarmScheduler.cancelNotification(context, kind)
                }
            } catch (e: Exception) { Log.e("PrayerAlarm", "Unable to handle prayer reminder", e) }
            finally {
                try { PrayerAlarmScheduler.reschedule(context) } finally { pending.finish() }
            }
        }
    }
}
