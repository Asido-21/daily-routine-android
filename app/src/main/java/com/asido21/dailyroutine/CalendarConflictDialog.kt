package com.asido21.dailyroutine

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class ConflictRequest(val taskId: Long, val date: String)

internal fun calendarTime(epoch: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epoch).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))

internal fun completionZone(completion: Completion): ZoneId =
    completion.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

@Composable
internal fun CalendarConflictDialog(
    task: DailyTask, planned: Long, date: LocalDate, events: List<CalendarBlock>,
    now: Long, zone: ZoneId, onDismiss: () -> Unit, onPostpone: (Long) -> Unit, onSkip: () -> Unit
) {
    val context = LocalContext.current
    val matches = CalendarRules.conflicts(planned, events)
    val suggested = remember(task.id, planned, events, date) {
        CalendarRules.suggestedTime(planned, now, date, zone, events)
    }
    var selected by remember(task.id, planned, events) { mutableStateOf(suggested) }
    val selectedPlan = selected
    val valid = selectedPlan != null && CalendarRules.validPostpone(planned, selectedPlan, now, date, zone) &&
        CalendarRules.conflicts(selectedPlan, events).isEmpty()
    val dark = MaterialTheme.colorScheme.background.isDarkSurface()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Calendar conflict") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(task.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Planned for ${calendarTime(planned, zone)} • 30-minute grace window")
                if (matches.isEmpty()) {
                    Text("No overlapping busy event is visible right now. You can return to Today or choose another time.",
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    matches.forEach { event ->
                        Text(event.title, fontWeight = FontWeight.SemiBold)
                        Text("${calendarTime(event.start, zone)} – ${calendarTime(event.end, zone)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
                Text("Postpone this occurrence", fontWeight = FontWeight.SemiBold)
                if (suggested != null) {
                    FilterChip(selected = selected == suggested, onClick = { selected = suggested },
                        label = { Text("Suggested: ${calendarTime(suggested, zone)}") })
                } else Text("No available time was found today. You can skip or choose a different time.",
                    style = MaterialTheme.typography.bodySmall)
                val picked = Instant.ofEpochMilli(selected ?: maxOf(now, planned)).atZone(zone)
                OutlinedButton(onClick = {
                    TimePickerDialog(context,
                        if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert,
                        { _, hour, minute -> selected = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli() },
                        picked.hour, picked.minute, true).show()
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(selected?.let { "Choose time: ${calendarTime(it, zone)}" } ?: "Choose time")
                }
                if (selected != null && !valid) {
                    Text("Choose a future time today with a free 30-minute window.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Text("Only today changes. Tomorrow keeps the regular time. The original time is retained in history.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(enabled = valid, onClick = { selectedPlan?.let(onPostpone) }) { Text("Postpone") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = onSkip) { Text("Skip today") }
            }
        }
    )
}
