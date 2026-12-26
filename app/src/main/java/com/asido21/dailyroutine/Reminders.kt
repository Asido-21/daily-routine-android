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
                        warning: Boolean = false): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = if (warning) GRACE_WARNING else ALARM
            data = Uri.parse(if (warning) "routine://warning/$id" else "routine://alarm/$id")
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
    }

    suspend fun rescheduleAll(context: Context) = mutex.withLock {
        val dao = (context.applicationContext as RoutineApp).dao
        val cutoff = System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000
        dao.pruneReceipts(cutoff)
        dao.pruneGraceReceipts(cutoff)
        dao.activeTasks().forEach { scheduleLocked(context, it) }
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
        val todayPlan = CalendarRules.effectivePlan(task, today, zone, dao.postponement(task.id, today.toString()))
        val handled = handledDate == today.toString() ||
            dao.completion(task.id, today.toString()) != null ||
            dao.notified(task.id, todayPlan)
        val date = if (!handled && now <= todayPlan + ScheduleRules.GRACE_MS) today else today.plusDays(1)
        val planned = CalendarRules.effectivePlan(task, date, zone, dao.postponement(task.id, date.toString()))
        val intent = pending(context, task.id, date.toString(), planned)
        try {
            manager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, maxOf(planned, now + 1000L), intent
            )
            if (!ReminderPreferences.graceWarning(context)) {
                manager.cancel(pending(context, task.id, warning = true))
            } else {
                val warningHandled = handledWarningDate == today.toString() ||
                    dao.completion(task.id, today.toString()) != null || dao.warned(task.id, todayPlan)
                val warningDate = if (!warningHandled && now <= todayPlan + ScheduleRules.GRACE_MS) today else today.plusDays(1)
                val warningPlan = CalendarRules.effectivePlan(task, warningDate, zone, dao.postponement(task.id, warningDate.toString()))
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                    maxOf(warningPlan + ScheduleRules.WARNING_OFFSET_MS, now + 1000L),
                    pending(context, task.id, warningDate.toString(), warningPlan, warning = true))
            }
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
             conflict: Boolean = false): Boolean {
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
        val currentPlan = CalendarRules.effectivePlan(current, LocalDate.parse(date), ZoneId.systemDefault(), override)
        if (planned != currentPlan) return@withTransaction null
        val status = ScheduleRules.status(planned, actual, skipped)
        if (dao.record(Completion(task.id, date, current.name, planned, actual, status,
                reasonPending = status != "ON_TIME", originalPlannedAt = override?.originalPlannedAt)) == -1L)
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
    return saved
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.action
        if (type !in listOf(ALARM, GRACE_WARNING, DONE, SKIP)) return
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
                when (type) {
                    ALARM -> {
                        val currentPlan = CalendarRules.effectivePlan(task, localDate, ZoneId.systemDefault(), dao.postponement(id, date))
                        if (planned != currentPlan) {
                            AlarmScheduler.schedule(context, id)
                            return@launch
                        }
                        if (dao.completion(id, date) == null && !dao.notified(id, planned)) {
                            val conflict = CalendarAccess.forPlan(context, planned).isNotEmpty()
                            if (ReminderNotifications.show(context, task, date, planned, conflict = conflict))
                                dao.markNotified(ReminderReceipt(id, planned))
                        }
                        AlarmScheduler.schedule(context, id, date)
                    }
                    GRACE_WARNING -> {
                        val currentPlan = CalendarRules.effectivePlan(task, localDate, ZoneId.systemDefault(), dao.postponement(id, date))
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
                        val override = dao.postponement(id, date)
                        // A stale action from the old reminder must not replace a new planned time.
                        if (override != null && planned != CalendarRules.effectivePlan(task, localDate, ZoneId.systemDefault(), override)) {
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
