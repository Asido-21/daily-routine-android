package com.asido21.dailyroutine

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.room.withTransaction
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.*
import java.util.UUID

object GrowthAlarms {
    private const val FOCUS = "focus_timer"
    private const val NUDGE = "growth_checkin"
    private val lock = Mutex()
    fun boot(context: Context) = runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
    fun open(context: Context, page: String) = PendingIntent.getActivity(context, 800,
        Intent(context, MainActivity::class.java).setData(Uri.parse("routine://$page"))
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(FOCUS, "Focus timer", NotificationManager.IMPORTANCE_HIGH))
        manager.createNotificationChannel(NotificationChannel(NUDGE, "Optional growth check-in", NotificationManager.IMPORTANCE_DEFAULT))
    }
    private fun notify(context: Context, channel: String, id: Int, title: String, message: String, page: String) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return
        manager.notify(id, NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_routine)
            .setContentTitle(title).setContentText(message).setContentIntent(open(context, page)).setAutoCancel(true).build())
    }
    private fun pending(context: Context, type: String) = PendingIntent.getBroadcast(context, if (type == FOCUS) 801 else 802,
        Intent(context, GrowthAlarmReceiver::class.java).setAction(type),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun set(context: Context, type: String, time: Long, alarm: Int) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, type)
        manager.cancel(pi)
        if (type == FOCUS && (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms())) {
            try { manager.setExactAndAllowWhileIdle(alarm, time, pi); return } catch (_: SecurityException) {}
        }
        manager.setAndAllowWhileIdle(alarm, time, pi)
    }
    suspend fun timerAction(context: Context, action: String = "RECOVER", settings: FocusTimer? = null) = lock.withLock {
        val app = context.applicationContext as RoutineApp
        val d = app.growthDao
        val wall = System.currentTimeMillis(); val elapsed = SystemClock.elapsedRealtime(); val boot = boot(context)
        var notified: String? = null
        val result = app.database.withTransaction {
            var t = d.timer() ?: FocusTimer()
            val left = GrowthRules.remaining(t, wall, elapsed, boot)
            if (t.phase == "RUNNING" && left == 0L) {
                if (t.mode == "FOCUS") {
                    val end = if (t.bootCount == boot && boot >= 0) wall - (elapsed - t.deadlineElapsed).coerceAtLeast(0) else minOf(wall, t.deadlineWall)
                    val zone = ZoneId.systemDefault()
                    d.saveSession(StudySession(t.token, t.subject.ifBlank { "General" }, t.startedAt, end, t.durationMs,
                        "COMPLETED", Instant.ofEpochMilli(end).atZone(zone).toLocalDate().toString(), zone.id))
                }
                notified = if (t.mode == "FOCUS") "Focus complete. Take a break." else "Break complete. Ready when you are."
                t = GrowthRules.afterFinish(t, true)
            } else if (t.phase == "RUNNING") {
                // Re-anchor after reboot or wall-clock edits using the remaining duration.
                t = t.copy(deadlineWall = wall + left, deadlineElapsed = elapsed + left, bootCount = boot, remainingMs = left)
            }
            if (notified == null) {
                t = when (action) {
                    "START" -> GrowthRules.start(t, wall, elapsed, boot, UUID.randomUUID().toString())
                    "PAUSE" -> if (t.phase == "RUNNING") GrowthRules.pause(t, wall, elapsed, boot) else t
                    "DISCARD" -> GrowthRules.idle(t)
                    "END" -> {
                        if (t.phase != "IDLE" && t.mode == "FOCUS") {
                            val focused = t.durationMs - GrowthRules.remaining(t, wall, elapsed, boot)
                            if (focused > 0) {
                                val zone = ZoneId.systemDefault()
                                d.saveSession(StudySession(t.token, t.subject.ifBlank { "General" }, t.startedAt, wall, focused,
                                    "ENDED_EARLY", LocalDate.now(zone).toString(), zone.id))
                            }
                        }
                        GrowthRules.afterFinish(t, false)
                    }
                    "SETTINGS" -> if (t.phase == "IDLE" && settings != null) GrowthRules.idle(settings) else t
                    else -> t
                }
            }
            d.saveTimer(t); t
        }
        if (result.phase == "RUNNING") set(context, FOCUS, result.deadlineElapsed, AlarmManager.ELAPSED_REALTIME_WAKEUP)
        else context.getSystemService(AlarmManager::class.java).cancel(pending(context, FOCUS))
        notified?.let { notify(context, FOCUS, 801, "Focus timer", it, "growth/focus") }
        RoutineWidgets.refresh(context)
    }
    suspend fun scheduleNudge(context: Context) {
        val app = context.applicationContext as RoutineApp
        val settings = app.growthDao.motivation() ?: MotivationSettings()
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, NUDGE))
        if (!settings.enabled || !settings.nudgeEnabled) return
        val now = ZonedDateTime.now()
        val rest = app.dao.restDays().map { it.date }.toSet()
        val next = (0L..366L).asSequence().map { now.toLocalDate().plusDays(it).atTime(settings.nudgeMinute / 60, settings.nudgeMinute % 60).atZone(now.zone) }
            .firstOrNull { it > now && it.toLocalDate().toString() !in rest } ?: return
        set(context, NUDGE, next.toInstant().toEpochMilli(), AlarmManager.RTC_WAKEUP)
    }
    suspend fun nudge(context: Context) {
        val app = context.applicationContext as RoutineApp
        val date = LocalDate.now()
        val settings = app.growthDao.motivation() ?: MotivationSettings()
        val time = LocalTime.now()
        val minute = time.hour * 60 + time.minute
        if (settings.enabled && settings.nudgeEnabled && minute >= settings.nudgeMinute &&
            minute - settings.nudgeMinute <= 120 && !app.dao.isRestDay(date.toString())) {
            val result = app.database.withTransaction {
                val data = app.growthDao.snapshot()
                val active = GrowthRules.activity(data, app.dao.allCompletions(), date).lastOrNull { it.date == date.toString() }
                if (app.growthDao.markNudge(NudgeReceipt(date.toString())) == -1L) null
                else if (active == null) "One small step is enough to get started. Your plan is here when you need it."
                else "You've made progress today. Take a moment to appreciate it."
            }
            result?.let { notify(context, NUDGE, 802, "Daily check-in", it, "growth") }
        }
        app.growthDao.pruneNudges(date.minusDays(30).toString())
        scheduleNudge(context)
    }
    suspend fun recover(context: Context) { timerAction(context); scheduleNudge(context) }
}

class GrowthAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (intent.action == "focus_timer") GrowthAlarms.timerAction(context)
                else if (intent.action == "growth_checkin") GrowthAlarms.nudge(context)
            } finally { pending.finish() }
        }
    }
}
