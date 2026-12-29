package com.asido21.dailyroutine

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant
import java.time.format.TextStyle
import java.util.Locale

internal fun minuteLabel(minutes: Int): String = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60)

@Composable
internal fun TimeChoice(label: String, minutes: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.isDarkSurface()
    OutlinedButton(modifier = modifier.heightIn(min = 48.dp), onClick = {
        TimePickerDialog(context, if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert,
            { _, h, m -> onChange(h * 60 + m) }, minutes / 60, minutes % 60, true).show()
    }) { Text("$label: ${minuteLabel(minutes)}") }
}

@Composable
internal fun DateChoice(label: String, date: LocalDate, min: LocalDate?, max: LocalDate?, onChange: (LocalDate) -> Unit,
                        modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.isDarkSurface()
    val zone = ZoneId.systemDefault()
    OutlinedButton(modifier = modifier.heightIn(min = 48.dp), onClick = {
        DatePickerDialog(context, if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert,
            { _, y, m, d -> onChange(LocalDate.of(y, m + 1, d)) }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
            min?.let { datePicker.minDate = it.atStartOfDay(zone).toInstant().toEpochMilli() }
            max?.let { datePicker.maxDate = it.atTime(23, 59).atZone(zone).toInstant().toEpochMilli() }
        }.show()
    }) { Text("$label: $date") }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoutineEditor(initial: DailyTask, previous: TaskSchedule, today: LocalDate,
                           onDismiss: () -> Unit, onSave: (DailyTask, TaskSchedule) -> Unit) {
    var title by remember(initial) { mutableStateOf(initial.name) }
    var schedule by remember(previous) { mutableStateOf(previous) }
    var once by remember(previous) { mutableStateOf(previous.oneTimeDate != null) }
    var onceDay by remember(previous) { mutableStateOf(previous.oneTimeDate?.let { LocalDate.parse(it) }?.coerceAtLeast(today) ?: today) }
    val valid = title.isNotBlank() && (once || schedule.dayMask > 0) &&
        (!once || onceDay in today..today.plusDays(365))
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (initial.id == 0L) "New routine" else "Edit routine") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { if (it.length <= 80) title = it }, singleLine = true,
                    label = { Text("Task name") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !once, onClick = { once = false }, label = { Text("Repeating") })
                    FilterChip(selected = once, onClick = { once = true }, label = { Text("One-time") })
                }
                if (once) DateChoice("Date", onceDay, today, today.plusDays(365), { onceDay = it }, Modifier.fillMaxWidth())
                else {
                    Text("Repeat on", fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("Daily" to 127, "Weekdays" to 31, "Weekends" to 96).forEach { (name, mask) ->
                            FilterChip(selected = schedule.dayMask == mask, onClick = { schedule = schedule.copy(dayMask = mask) }, label = { Text(name) })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        DayOfWeek.values().forEach { day ->
                            val bit = RoutinePlanner.bit(day)
                            FilterChip(selected = schedule.dayMask and bit != 0,
                                onClick = { schedule = schedule.copy(dayMask = schedule.dayMask xor bit) },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) })
                        }
                    }
                    if (schedule.dayMask == 0) Text("Select at least one day.", color = MaterialTheme.colorScheme.error)
                }
                TimeChoice(if (!once && schedule.weekendHour != null) "Weekday time" else "Time",
                    schedule.hour * 60 + schedule.minute, { schedule = schedule.copy(hour = it / 60, minute = it % 60) }, Modifier.fillMaxWidth())
                if (!once && schedule.dayMask and 96 != 0 && schedule.dayMask and 31 != 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Different weekend time", Modifier.weight(1f))
                        Switch(checked = schedule.weekendHour != null, onCheckedChange = {
                            schedule = schedule.copy(weekendHour = if (it) schedule.hour else null, weekendMinute = if (it) schedule.minute else null)
                        })
                    }
                    if (schedule.weekendHour != null) TimeChoice("Weekend", schedule.weekendHour!! * 60 + schedule.weekendMinute!!,
                        { schedule = schedule.copy(weekendHour = it / 60, weekendMinute = it % 60) }, Modifier.fillMaxWidth())
                }
                OutlinedTextField(value = schedule.category, onValueChange = { if (it.length <= 40) schedule = schedule.copy(category = it) },
                    singleLine = true, label = { Text("Category (optional)") }, modifier = Modifier.fillMaxWidth())
                Text("Priority", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Low", "Normal", "High").forEachIndexed { index, name ->
                        FilterChip(selected = schedule.priority == index, onClick = { schedule = schedule.copy(priority = index) }, label = { Text(name) })
                    }
                }
                Text("Extra reminders before task", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoutinePlanner.earlyMinutes.forEachIndexed { index, minutes ->
                        val bit = 1 shl index
                        FilterChip(selected = schedule.earlyMask and bit != 0,
                            onClick = { schedule = schedule.copy(earlyMask = schedule.earlyMask xor bit) }, label = { Text("$minutes min") })
                    }
                }
                Text("The scheduled reminder and 30-minute grace period still apply. Changes to a task already due today begin tomorrow.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }, confirmButton = {
            Button(enabled = valid, onClick = {
                val final = schedule.copy(dayMask = if (once) 127 else schedule.dayMask,
                    oneTimeDate = if (once) onceDay.toString() else null,
                    weekendHour = if (!once && schedule.dayMask and 96 != 0 && schedule.dayMask and 31 != 0) schedule.weekendHour else null,
                    weekendMinute = if (!once && schedule.dayMask and 96 != 0 && schedule.dayMask and 31 != 0) schedule.weekendMinute else null,
                    category = schedule.category.trim())
                onSave(initial.copy(name = title.trim(), hour = final.hour, minute = final.minute), final)
            }) { Text("Save") }
        }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
internal fun RoutinesScreen(tasks: List<DailyTask>, schedules: List<TaskSchedule>, restDays: List<RestDay>,
                            today: LocalDate, onEdit: (DailyTask) -> Unit, onArchive: (DailyTask) -> Unit,
                            onPlanRest: () -> Unit, onRemoveRest: (RestDay) -> Unit, onClearRest: () -> Unit,
                            modifier: Modifier = Modifier) {
    val active = tasks.filter { it.active }
    val rest = restDays.filter { it.date >= today.toString() }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Routines", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Manage repeating and one-time tasks.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Rest & vacation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(if (rest.isEmpty()) "No planned rest days." else "${rest.size} upcoming rest days. Task reminders pause; prayer reminders stay active.",
                        style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = onPlanRest) { Text("Plan rest days") }
                    if (rest.isNotEmpty()) Text("Tap a date to remove it.", style = MaterialTheme.typography.labelMedium)
                    rest.take(7).forEach { day ->
                        TextButton(onClick = { onRemoveRest(day) }) { Text("${day.date}${if (day.note.isBlank()) "" else " • ${day.note}"}") }
                    }
                    if (rest.isNotEmpty()) TextButton(onClick = onClearRest) { Text("Clear remaining rest days") }
                    if (rest.size > 7) Text("The next 7 are shown. More appear as earlier dates pass.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Text("All active tasks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
        if (active.isEmpty()) item { Text("Use Add task to create your first routine.") }
        items(active, key = { it.id }) { task ->
            val version = schedules.filter { it.taskId == task.id }.maxByOrNull { it.effectiveFrom } ?: RoutinePlanner.defaultSchedule(task)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(task.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("${RoutinePlanner.recurrenceLabel(version)} • ${minuteLabel(version.hour * 60 + version.minute)}")
                    version.weekendHour?.let { Text("Weekend ${minuteLabel(it * 60 + (version.weekendMinute ?: 0))}") }
                    Text(listOfNotNull(version.category.takeIf { it.isNotBlank() },
                        listOf("Low", "Normal", "High")[version.priority] + " priority",
                        if (version.effectiveFrom > today.toString()) "Changes ${version.effectiveFrom}" else null).joinToString(" • "),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { onEdit(task) }) { Text("Edit") }
                        TextButton(onClick = { onArchive(task) }) { Text("Remove") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RestDayEditor(today: LocalDate, onDismiss: () -> Unit, onSave: (List<RestDay>) -> Unit) {
    var start by remember { mutableStateOf(today) }
    var end by remember { mutableStateOf(today) }
    var note by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Plan rest days") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            DateChoice("From", start, today, today.plusDays(365), { start = it; end = maxOf(start, minOf(end, start.plusDays(89))) }, Modifier.fillMaxWidth())
            DateChoice("Through", end, start, minOf(today.plusDays(365), start.plusDays(89)), { end = it }, Modifier.fillMaxWidth())
            OutlinedTextField(value = note, onValueChange = { if (it.length <= 80) note = it }, label = { Text("Label (optional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Text("Tasks will not count toward your goals or send reminders on these dates. Existing logs are preserved; your streak pauses.")
        }
    }, confirmButton = { Button(onClick = {
        onSave(generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end }.map { RestDay(it.toString(), note.trim()) }.toList())
    }) { Text("Plan rest") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
internal fun CompletionEditor(entry: Completion, onDismiss: () -> Unit, onSave: (Completion) -> Unit, onUndo: () -> Unit) {
    val zone = completionZone(entry)
    val actual = Instant.ofEpochMilli(entry.actualAt).atZone(zone)
    var date by remember(entry) { mutableStateOf(actual.toLocalDate()) }
    var time by remember(entry) { mutableIntStateOf(actual.hour * 60 + actual.minute) }
    var skipped by remember(entry) { mutableStateOf(entry.status == "SKIPPED") }
    var confirmUndo by remember { mutableStateOf(false) }
    val local = date.atTime(time / 60, time % 60)
    val shifted = if (date == actual.toLocalDate() && time == actual.hour * 60 + actual.minute) entry.actualAt else
        local.atZone(zone).toInstant().toEpochMilli()
    val valid = shifted <= System.currentTimeMillis() && zone.rules.getValidOffsets(local).isNotEmpty() &&
        date >= LocalDate.parse(entry.date)
    val status = ScheduleRules.status(entry.plannedAt, shifted, skipped)
    if (confirmUndo) AlertDialog(onDismissRequest = { confirmUndo = false }, title = { Text("Undo task log?") },
        text = { Text("This will remove the recorded completion or skip. Your progress will be recalculated.") },
        confirmButton = { TextButton(onClick = onUndo) { Text("Undo log") } },
        dismissButton = { TextButton(onClick = { confirmUndo = false }) { Text("Cancel") } })
    else AlertDialog(onDismissRequest = onDismiss, title = { Text("Correct task log") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(entry.taskName, fontWeight = FontWeight.SemiBold)
            Text("Occurrence: ${entry.date} • planned ${calendarTime(entry.plannedAt, zone)}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !skipped, onClick = { skipped = false }, label = { Text("Done") })
                FilterChip(selected = skipped, onClick = { skipped = true }, label = { Text("Skipped") })
            }
            DateChoice("Actual date", date, LocalDate.parse(entry.date), LocalDate.now(zone), { date = it }, Modifier.fillMaxWidth())
            TimeChoice("Actual time", time, { time = it }, Modifier.fillMaxWidth())
            Text("Status: ${when (status) { "ON_TIME" -> "On time"; "LATE" -> "Late"; else -> "Skipped" }}")
            if (!valid) Text("Choose an existing local time, not in the future.", color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { confirmUndo = true }) { Text("Undo this log") }
        }
    }, confirmButton = { Button(enabled = valid, onClick = {
        onSave(entry.copy(actualAt = shifted, status = status, zoneId = zone.id, reason = if (status == entry.status) entry.reason else null,
            note = if (status == entry.status) entry.note else null, reasonPending = status != "ON_TIME" &&
                (status != entry.status || entry.reasonPending || entry.reason == null)))
    }) { Text("Save correction") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
