package com.asido21.dailyroutine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class CalendarRead(val events: List<CalendarBlock> = emptyList(), val unavailable: Boolean = false)

object CalendarAccess {
    private const val FILE = "routine_calendar"
    private const val KEY = "enabled"
    fun requested(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY, false)
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    fun enabled(context: Context): Boolean = requested(context) && hasPermission(context)
    fun setEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply()
    }

    suspend fun day(context: Context, date: LocalDate, zone: ZoneId): CalendarRead {
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + ScheduleRules.GRACE_MS
        return read(context, start, end)
    }

    suspend fun forPlan(context: Context, planned: Long): List<CalendarBlock> =
        CalendarRules.conflicts(planned, read(context, planned, planned + ScheduleRules.GRACE_MS).events)

    private suspend fun read(context: Context, start: Long, end: Long): CalendarRead = withContext(Dispatchers.IO) {
        if (!enabled(context)) return@withContext CalendarRead()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.AVAILABILITY,
            CalendarContract.Instances.STATUS, CalendarContract.Instances.SELF_ATTENDEE_STATUS
        )
        try {
            val events = mutableListOf<CalendarBlock>()
            val cursor = CalendarContract.Instances.query(context.contentResolver, projection, start, end)
                ?: return@withContext CalendarRead(unavailable = true)
            cursor.use {
                while (it.moveToNext()) {
                    // Informational all-day, free, canceled and declined events should not block a task.
                    if (it.getInt(3) != 0 ||
                        (!it.isNull(4) && it.getInt(4) == CalendarContract.Events.AVAILABILITY_FREE) ||
                        (!it.isNull(5) && it.getInt(5) == CalendarContract.Events.STATUS_CANCELED) ||
                        (!it.isNull(6) && it.getInt(6) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED)) continue
                    val title = it.getString(0)?.takeIf { title -> title.isNotBlank() } ?: "Calendar event"
                    events.add(CalendarBlock(title, it.getLong(1), it.getLong(2)))
                }
            }
            CalendarRead(events.sortedBy { it.start })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Fail open: if calendar access is denied/unavailable, normal task reminders continue.
            CalendarRead(unavailable = true)
        }
    }
}
