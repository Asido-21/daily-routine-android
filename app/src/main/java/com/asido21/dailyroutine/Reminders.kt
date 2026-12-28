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
import java.time.format.DateTimeFormatter
import java.time.Instant

private const val ALARM = "com.asido21.dailyroutine.ALARM"
private const val EARLY = "com.asido21.dailyroutine.EARLY"
private const val EARLY_MINUTES = "early_minutes"
private const val GRACE_WARNING = "com.asido21.dailyroutine.GRACE_WARNING"
private const val DONE = "com.asido21.dailyroutine.DONE"
private const val SKIP = "com.asido21.dailyroutine.SKIP"
private const val TASK_ID = "task_id"
private const val DATE = "date"
private const val PLANNED = "planned"

object ReminderPreferences {
    private const val FILE = "routine_reminders"
    private const val KEY = "grace_warning"
    fun graceWarning(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, true)
    fun setGraceWarning(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, enabled).apply()
    }
}

object AlarmScheduler {
    private val mutex = Mutex()
    fun permitted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pending(context: Context, id: Long, date: String = "", planned: Long = 0,
                        warning: Boolean = false, early: Int = 0): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = when { early > 0 -> EARLY; warning -> GRACE_WARNING; else -> ALARM }
            data = Uri.parse(when { early > 0 -> "routine://early/$id/$early"; warning -> "routine://warning/$id"; else -> "routine://alarm/$id" })
            putExtra(EARLY_MINUTES, early)
            putExtra(TASK_ID, id)
            putExtra(DATE, date)
            putExtra(PLANNED, planned)
        }
        return PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun cancel(context: Context, id: Long) {
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.cancel(pending(context, id))
        manager.cancel(pending(context, id, warning = true))
        RoutinePlanner.earlyMinutes.forEach { manager.cancel(pending(context, id, early = it)) }
    }

    suspend fun rescheduleAll(context: Context) = mutex.withLock {
        val dao = (context.applicationContext as RoutineApp).dao
        val cutoff = System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000
        dao.pruneReceipts(cutoff)
        dao.pruneGraceReceipts(cutoff)
        dao.allTasks().forEach { if (it.active) scheduleLocked(context, it) else cancel(context, it.id) }
        PrayerAlarmScheduler.reschedule(context)
        GrowthAlarms.recover(context)
    }

    suspend fun schedule(context: Context, id: Long, handledDate: String? = null,
                         handledWarningDate: String? = null) = mutex.withLock {
        val task = (context.applicationContext as RoutineApp).dao.task(id)
        if (task == null || !task.active) cancel(context, id)
        else scheduleLocked(context, task, handledDate, handledWarningDate)
    }

    private suspend fun scheduleLocked(context: Context, task: DailyTask, handledDate: String? = null,
                                       handledWarningDate: String? = null) {
        val manager = context.getSystemService(AlarmManager::class.java)
        if (!permitted(context)) {
            cancel(context, task.id)
            return
        }
        val dao = (context.applicationContext as RoutineApp).dao
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = ScheduleRules.localDate(now, zone)
        val versions = dao.schedulesFor(task.id)
        val rest = dao.restDays().map { it.date }.toSet()
        // At most one future exact alarm per type per task. A sparse weekly or one-time schedule
        // is searched forward, rather than assuming the task repeats tomorrow.
        val dates = (0L..366L).map { today.plusDays(it) }
            .filter { RoutinePlanner.occurs(task, it, RoutinePlanner.scheduleAt(task, it, versions), it.toString() in rest) }
        data class Occurrence(val date: String, val planned: Long, val trigger: Long)
        suspend fun next(warning: Boolean = false, early: Int = 0): Occurrence? {
            for (day in dates) {
                val text = day.toString()
                val schedule = RoutinePlanner.scheduleAt(task, day, versions)
                if (early > 0 && early !in RoutinePlanner.earlyOffsets(schedule)) continue
                val planned = RoutinePlanner.plan(task, day, zone, schedule, dao.postponement(task.id, text))
                val trigger = planned + when { early > 0 -> -early * 60_000L; warning -> ScheduleRules.WARNING_OFFSET_MS; else -> 0L }
                if (early > 0 && (trigger <= now || ScheduleRules.localDate(trigger, zone) != day)) continue
                if (early == 0 && now > planned + ScheduleRules.GRACE_MS) continue
                if (dao.completion(task.id, text) != null) continue
                if (early == 0 && (if (warning) handledWarningDate == text || dao.warned(task.id, planned)
                    else handledDate == text || dao.notified(task.id, planned))) continue
                return Occurrence(text, planned, maxOf(trigger, now + 1000L))
            }
            return null
        }
        fun apply(occurrence: Occurrence?, warning: Boolean = false, early: Int = 0) {
            if (occurrence == null) manager.cancel(pending(context, task.id, warning = warning, early = early))
            else manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, occurrence.trigger,
                pending(context, task.id, occurrence.date, occurrence.planned, warning, early))
        }
        try {
            apply(next())
            apply(if (ReminderPreferences.graceWarning(context)) next(warning = true) else null, warning = true)
            RoutinePlanner.earlyMinutes.forEach { early -> apply(next(early = early), early = early) }
        } catch (exception: SecurityException) {
            Log.w("RoutineAlarm", "Exact alarm permission was revoked", exception)
        }
    }
}

object ReminderNotifications {
    private const val CHANNEL = "daily_tasks"
    private const val REASON_CHANNEL = "reason_requests"
    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily task reminders", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Time to complete your scheduled daily task" }
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(REASON_CHANNEL, "Reason prompts", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Add context to skipped or late tasks" }
        )
    }

    fun permitted(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            context.getSystemService(NotificationManager::class.java)
                .getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE

    private fun tag(id: Long, date: String) = "$id:$date"

    private fun action(context: Context, task: DailyTask, date: String, planned: Long, type: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = type
            data = Uri.parse("routine://action/${task.id}/$date/$type")
            putExtra(TASK_ID, task.id)
            putExtra(DATE, date)
            putExtra(PLANNED, planned)
        }
        return PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun show(context: Context, task: DailyTask, date: String, planned: Long, warning: Boolean = false,
             conflict: Boolean = false, early: Int = 0): Boolean {
        if (!permitted(context)) return false
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).apply {
            if (conflict) data = Uri.parse("routine://conflict/${task.id}/$date")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }, PendingIntent.FLAG_IMMUTABLE)
        val time = Instant.ofEpochMilli(planned).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(if (conflict) "Calendar conflict: ${task.name}" else if (warning) "Streak at risk: ${task.name}" else task.name)
            .setContentText(if (conflict) "A busy event overlaps your task. Postpone or skip."
                else if (warning) "5 minutes or less to stay on time • scheduled $time"
                else if (early > 0) "Upcoming • scheduled $time"
                else "Scheduled $time • 30-minute grace period")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(open)
        if (conflict) builder.addAction(0, "Postpone", open)
        else builder.addAction(0, "Done", action(context, task, date, planned, DONE))
        builder.addAction(0, "Skip", action(context, task, date, planned, SKIP))
        val notification = builder.build()
        return try {
            context.getSystemService(NotificationManager::class.java)
                .notify(tag(task.id, date), 1, notification)
            true
        } catch (exception: SecurityException) {
            Log.w("RoutineAlarm", "Notification permission was revoked", exception)
            false
        }
    }

    fun showReasonRequest(context: Context, completion: Completion) {
        if (!permitted(context)) return
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).apply {
            data = Uri.parse("routine://reason/${completion.taskId}/${completion.date}")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }, PendingIntent.FLAG_IMMUTABLE)
        val detail = if (completion.status == "SKIPPED") "Skipped" else "Finished late"
        val notification = NotificationCompat.Builder(context, REASON_CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle("Add a reason: ${completion.taskName}")
            .setContentText("$detail • tap to add context")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Add reason", open)
            .build()
        try {
            context.getSystemService(NotificationManager::class.java)
                .notify(tag(completion.taskId, completion.date), 1, notification)
        } catch (exception: SecurityException) {
            Log.w("RoutineAlarm", "Reason notification permission was revoked", exception)
        }
    }

    fun cancel(context: Context, id: Long, date: String) {
        context.getSystemService(NotificationManager::class.java).cancel(tag(id, date), 1)
    }
}

suspend fun recordCompletion(
    context: Context, task: DailyTask, date: String, planned: Long, skipped: Boolean,
    requestReasonNotification: Boolean = false
): Completion? {
    val actual = System.currentTimeMillis()
    val app = context.applicationContext as RoutineApp
    val dao = app.dao
    val saved = app.database.withTransaction {
        val current = dao.task(task.id)?.takeIf { it.active } ?: return@withTransaction null
        val override = dao.postponement(task.id, date)
        val localDay = LocalDate.parse(date)
        val version = RoutinePlanner.scheduleAt(current, localDay, dao.schedulesFor(task.id))
        if (!RoutinePlanner.occurs(current, localDay, version, dao.isRestDay(date))) return@withTransaction null
        val currentPlan = RoutinePlanner.plan(current, localDay, ZoneId.systemDefault(), version, override)
        if (planned != currentPlan) return@withTransaction null
        val status = ScheduleRules.status(planned, actual, skipped)
        if (dao.record(Completion(task.id, date, current.name, planned, actual, status,
                reasonPending = status != "ON_TIME", originalPlannedAt = override?.originalPlannedAt, zoneId = ZoneId.systemDefault().id)) == -1L)
            return@withTransaction null
        dao.completion(task.id, date)
    }
    if (saved == null) {
        AlarmScheduler.schedule(context, task.id)
        return null
    }
    ReminderNotifications.cancel(context, task.id, date)
    if (requestReasonNotification && saved?.reasonPending == true) {
        ReminderNotifications.showReasonRequest(context, saved)
    }
    AlarmScheduler.schedule(context, task.id)
    RoutineWidgets.refresh(context)
    return saved
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.action
        if (type !in listOf(ALARM, GRACE_WARNING, EARLY, DONE, SKIP)) return
        val id = intent.getLongExtra(TASK_ID, -1)
        val date = intent.getStringExtra(DATE) ?: return
        val planned = intent.getLongExtra(PLANNED, -1)
        if (id < 1 || planned < 1) return
        val localDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = (context.applicationContext as RoutineApp).dao
                val task = dao.task(id)
                if (task == null || !task.active) return@launch
                val version = RoutinePlanner.scheduleAt(task, localDate, dao.schedulesFor(id))
                if (!RoutinePlanner.occurs(task, localDate, version, dao.isRestDay(date))) {
                    AlarmScheduler.schedule(context, id)
                    return@launch
                }
                val currentPlan = RoutinePlanner.plan(task, localDate, ZoneId.systemDefault(), version, dao.postponement(id, date))
                when (type) {
                    EARLY -> {
                        val early = intent.getIntExtra(EARLY_MINUTES, 0)
                        val now = System.currentTimeMillis()
                        if (planned == currentPlan && early in RoutinePlanner.earlyOffsets(version) &&
                            now >= planned - early * 60_000L && now < planned && dao.completion(id, date) == null) {
                            val conflict = CalendarAccess.forPlan(context, planned).isNotEmpty()
                            ReminderNotifications.show(context, task, date, planned, conflict = conflict, early = early)
                        }
                        AlarmScheduler.schedule(context, id)
                    }
                    ALARM -> {
                        if (planned != currentPlan) {
                            AlarmScheduler.schedule(context, id)
                            return@launch
                        }
                        if (System.currentTimeMillis() <= planned + ScheduleRules.GRACE_MS &&
                            dao.completion(id, date) == null && !dao.notified(id, planned)) {
                            val conflict = CalendarAccess.forPlan(context, planned).isNotEmpty()
                            if (ReminderNotifications.show(context, task, date, planned, conflict = conflict))
                                dao.markNotified(ReminderReceipt(id, planned))
                        }
                        AlarmScheduler.schedule(context, id, date)
                    }
                    GRACE_WARNING -> {
                        if (planned != currentPlan || !ReminderPreferences.graceWarning(context)) {
                            AlarmScheduler.schedule(context, id)
                            return@launch
                        }
                        val now = System.currentTimeMillis()
                        if (ScheduleRules.warningEligible(now, planned) && dao.completion(id, date) == null &&
                            !dao.warned(id, planned)) {
                            val conflict = CalendarAccess.forPlan(context, planned).isNotEmpty()
                            if (ReminderNotifications.show(context, task, date, planned, warning = true, conflict = conflict))
                                dao.markWarned(GraceReceipt(id, planned))
                        }
                        AlarmScheduler.schedule(context, id, handledWarningDate = date)
                    }
                    DONE, SKIP -> {
                        // Ignore stale notification actions after a schedule change.
                        if (planned != currentPlan) {
                            AlarmScheduler.schedule(context, id)
                            return@launch
                        }
                        recordCompletion(context, task, date, planned, type == SKIP, requestReasonNotification = true)
                    }
                }
            } catch (exception: Exception) {
                Log.e("RoutineAlarm", "Unable to process reminder", exception)
            } finally {
                pending.finish()
            }
        }
    }
}

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in listOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
            )) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AlarmScheduler.rescheduleAll(context)
            } catch (exception: Exception) {
                Log.e("RoutineAlarm", "Unable to reschedule reminders", exception)
            } finally {
                pending.finish()
            }
        }
    }
}
