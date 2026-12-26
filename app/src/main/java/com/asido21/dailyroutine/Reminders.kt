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
private const val DONE = "com.asido21.dailyroutine.DONE"
private const val SKIP = "com.asido21.dailyroutine.SKIP"
private const val TASK_ID = "task_id"
private const val DATE = "date"
private const val PLANNED = "planned"

object AlarmScheduler {
    private val mutex = Mutex()
    fun permitted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun pending(context: Context, id: Long, date: String = "", planned: Long = 0): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ALARM
            data = Uri.parse("routine://alarm/$id")
            putExtra(TASK_ID, id)
            putExtra(DATE, date)
            putExtra(PLANNED, planned)
        }
        return PendingIntent.getBroadcast(context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun cancel(context: Context, id: Long) {
        context.getSystemService(AlarmManager::class.java).cancel(pending(context, id))
    }

    suspend fun rescheduleAll(context: Context) = mutex.withLock {
        val dao = (context.applicationContext as RoutineApp).dao
        dao.pruneReceipts(System.currentTimeMillis() - 8L * 24 * 60 * 60 * 1000)
        dao.activeTasks().forEach { scheduleLocked(context, it) }
    }

    suspend fun schedule(context: Context, id: Long, handledDate: String? = null) = mutex.withLock {
        val task = (context.applicationContext as RoutineApp).dao.task(id)
        if (task == null || !task.active) cancel(context, id)
        else scheduleLocked(context, task, handledDate)
    }

    private suspend fun scheduleLocked(context: Context, task: DailyTask, handledDate: String? = null) {
        val manager = context.getSystemService(AlarmManager::class.java)
        if (!permitted(context)) {
            cancel(context, task.id)
            return
        }
        val dao = (context.applicationContext as RoutineApp).dao
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = ScheduleRules.localDate(now, zone)
        val todayPlan = ScheduleRules.plannedAt(today, task.hour, task.minute, zone)
        val handled = handledDate == today.toString() ||
            dao.completion(task.id, today.toString()) != null ||
            dao.notified(task.id, todayPlan)
        val date = ScheduleRules.nextDate(now, task.hour, task.minute, zone, handled)
        val planned = ScheduleRules.plannedAt(date, task.hour, task.minute, zone)
        val intent = pending(context, task.id, date.toString(), planned)
        try {
            manager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP, maxOf(planned, now + 1000L), intent
            )
        } catch (exception: SecurityException) {
            Log.w("RoutineAlarm", "Exact alarm permission was revoked", exception)
        }
    }
}

object ReminderNotifications {
    private const val CHANNEL = "daily_tasks"
    fun createChannel(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Daily task reminders", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Time to complete your scheduled daily task" }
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

    fun show(context: Context, task: DailyTask, date: String, planned: Long): Boolean {
        if (!permitted(context)) return false
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }, PendingIntent.FLAG_IMMUTABLE)
        val time = Instant.ofEpochMilli(planned).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(task.name)
            .setContentText("Scheduled $time • 30-minute grace period")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Done", action(context, task, date, planned, DONE))
            .addAction(0, "Skip", action(context, task, date, planned, SKIP))
            .build()
        return try {
            context.getSystemService(NotificationManager::class.java)
                .notify(tag(task.id, date), 1, notification)
            true
        } catch (exception: SecurityException) {
            Log.w("RoutineAlarm", "Notification permission was revoked", exception)
            false
        }
    }

    fun cancel(context: Context, id: Long, date: String) {
        context.getSystemService(NotificationManager::class.java).cancel(tag(id, date), 1)
    }
}

suspend fun recordCompletion(
    context: Context, task: DailyTask, date: String, planned: Long, skipped: Boolean
) {
    val actual = System.currentTimeMillis()
    (context.applicationContext as RoutineApp).dao.record(
        Completion(task.id, date, task.name, planned, actual, ScheduleRules.status(planned, actual, skipped))
    )
    ReminderNotifications.cancel(context, task.id, date)
    AlarmScheduler.schedule(context, task.id)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val type = intent.action
        if (type !in listOf(ALARM, DONE, SKIP)) return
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
                        val currentPlan = ScheduleRules.plannedAt(localDate, task.hour, task.minute, ZoneId.systemDefault())
                        if (planned != currentPlan) {
                            AlarmScheduler.schedule(context, id)
                            return@launch
                        }
                        if (dao.completion(id, date) == null && !dao.notified(id, planned)) {
                            if (ReminderNotifications.show(context, task, date, planned))
                                dao.markNotified(ReminderReceipt(id, planned))
                        }
                        AlarmScheduler.schedule(context, id, date)
                    }
                    DONE, SKIP -> recordCompletion(context, task, date, planned, type == SKIP)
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
