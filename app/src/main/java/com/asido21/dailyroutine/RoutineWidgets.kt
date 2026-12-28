package com.asido21.dailyroutine

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.room.withTransaction
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter

object RoutineWidgets {
    suspend fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val todayIds = manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java))
        val focusIds = manager.getAppWidgetIds(ComponentName(context, FocusWidget::class.java))
        if (todayIds.isEmpty() && focusIds.isEmpty()) return
        val app = context.applicationContext as RoutineApp
        val today = LocalDate.now()
        val date = today.toString()
        val data = app.database.withTransaction { app.growthDao.snapshot() }
        if (todayIds.isNotEmpty()) {
            val history = app.dao.allCompletions()
            val tasks = StreakRules.eligibleTasks(app.dao.allTasks(), history, today, app.dao.schedules(), app.dao.restDays().map { it.date }.toSet())
            val done = history.count { it.date == date && it.status in listOf("ON_TIME", "LATE") && tasks.any { t -> t.id == it.taskId } }
            val habits = GrowthRules.habitsDone(today, data)
            val due = data.habits.count { GrowthRules.habitVersion(it, today, data.versions) != null }
            val minutes = data.sessions.filter { it.localDate == date }.sumOf { it.focusedMs } / 60_000L
            val prayers = app.activityDao.entriesOfKinds(date, LogKind.entries.filter { it.isPrayer }.map { it.name }).size
            val views = RemoteViews(context.packageName, R.layout.widget_today).apply {
                setTextViewText(R.id.widget_title, today.format(DateTimeFormatter.ofPattern("EEE, d MMM")))
                setTextViewText(R.id.widget_main, "$done / ${tasks.size} tasks")
                setTextViewText(R.id.widget_detail, "$habits/$due habits · $minutes min focus\n$prayers/5 prayers")
                setOnClickPendingIntent(R.id.widget_root, GrowthAlarms.open(context, "today"))
            }
            manager.updateAppWidget(todayIds, views)
        }
        if (focusIds.isNotEmpty()) {
            val timer = data.timer
            val rem = GrowthRules.remaining(timer, System.currentTimeMillis(), SystemClock.elapsedRealtime(), GrowthAlarms.boot(context))
            val title = when (timer.mode) { "SHORT_BREAK" -> "Short break"; "LONG_BREAK" -> "Long break"; else -> "Focus" }
            val text = when (timer.phase) {
                "RUNNING" -> if (rem <= 0) "Open to finish" else "Until " + Instant.ofEpochMilli(System.currentTimeMillis() + rem).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
                "PAUSED" -> "${(rem + 59_999) / 60_000} min left"
                else -> "${GrowthRules.minutes(timer)} min"
            }
            val views = RemoteViews(context.packageName, R.layout.widget_focus).apply {
                setTextViewText(R.id.widget_title, "$title · " + timer.phase.lowercase())
                setTextViewText(R.id.widget_main, text)
                setTextViewText(R.id.widget_detail, timer.subject.ifBlank { "General" } + " · Tap to open")
                setOnClickPendingIntent(R.id.widget_root, GrowthAlarms.open(context, "growth/focus"))
            }
            manager.updateAppWidget(focusIds, views)
        }
    }
}
open class RoutineWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { RoutineWidgets.refresh(context) } finally { pending.finish() } }
    }
}
class TodayWidget : RoutineWidget()
class FocusWidget : RoutineWidget()
