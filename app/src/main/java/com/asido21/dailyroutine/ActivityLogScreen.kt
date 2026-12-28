package com.asido21.dailyroutine

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val primaryKinds = listOf(LogKind.WAKE, LogKind.BRUSH, LogKind.MEAL)
private val mealKinds = listOf(LogKind.BREAKFAST, LogKind.LUNCH, LogKind.DINNER, LogKind.SNACK)
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val dateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())

internal fun activityTime(entry: ActivityEntry): String =
    Instant.ofEpochMilli(entry.occurredAt).atZone(ActivityRules.zoneFor(entry)).format(timeFormatter)

private fun ActivityEntry.label(): String = LogKind.fromStored(kind)?.label ?: "Activity"

@Composable
internal fun QuickLogOverview(
    todayEntries: List<ActivityEntry>,
    onLog: (LogKind) -> Unit,
    onOpenLog: (() -> Unit)?,
    isSaving: (LogKind) -> Boolean
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Quick log", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (onOpenLog != null) {
                    TextButton(onClick = onOpenLog, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("View log")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                primaryKinds.forEach { kind ->
                    val latest = todayEntries.firstOrNull {
                        if (kind == LogKind.MEAL) LogKind.fromStored(it.kind)?.isMeal == true
                        else it.kind == kind.name
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledTonalButton(
                            onClick = { onLog(kind) }, enabled = !isSaving(kind),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 12.dp)
                        ) { Text(kind.shortLabel) }
                        Text(latest?.let { "Last ${activityTime(it)}" } ?: "Not logged",
                            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActivityLogScreen(
    today: LocalDate,
    dao: ActivityDao,
    onLog: (LogKind) -> Unit,
    onEdit: (ActivityEntry) -> Unit,
    onDelete: (ActivityEntry) -> Unit,
    isSaving: (LogKind) -> Boolean,
    timetable: PrayerPlan? = null,
    onPrayerSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background == Color.Black
    var selection by rememberSaveable { mutableStateOf(today.toString()) }
    val selectedDate = LocalDate.parse(selection).coerceAtMost(today)
    val date = selectedDate.toString()
    val flow = remember(dao, date) { dao.observeDate(date) }
    val records by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val entries = records.filter { it.localDate == date }
    val knownMeals = entries.count { LogKind.fromStored(it.kind)?.isMeal == true && it.caloriesKcal != null }
    val unknownMeals = entries.count { LogKind.fromStored(it.kind)?.isMeal == true && it.caloriesKcal == null }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Activity log", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Record real events as they happen.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selection = selectedDate.minusDays(1).toString() }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Previous date")
                }
                OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    onClick = {
                        DatePickerDialog(
                            context,
                            if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert,
                            { _, year, month, day ->
                                selection = minOf(LocalDate.of(year, month + 1, day), today).toString()
                            },
                            selectedDate.year, selectedDate.monthValue - 1, selectedDate.dayOfMonth
                        ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                    }
                ) { Text(if (selectedDate == today) "Today • ${today.dayOfMonth} ${today.format(DateTimeFormatter.ofPattern("MMM"))}"
                    else selectedDate.format(dateFormatter), maxLines = 1) }
                IconButton(onClick = { selection = selectedDate.plusDays(1).toString() }, enabled = selectedDate.isBefore(today)) {
                    Icon(Icons.Default.ArrowForward, contentDescription = "Next date")
                }
            }
            if (selectedDate != today) {
                TextButton(onClick = { selection = today.toString() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Return to today")
                }
            }
        }
        if (selectedDate == today) {
            item {
                QuickLogOverview(entries, onLog, onOpenLog = null, isSaving = isSaving)
            }
            item { PrayerLog(today, entries, onLog, onEdit, isSaving, timetable, onPrayerSettings) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Meal types", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    mealKinds.chunked(2).forEach { rowKinds ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowKinds.forEach { kind ->
                                OutlinedButton(
                                    onClick = { onLog(kind) }, enabled = !isSaving(kind),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
                                ) { Text(kind.label) }
                            }
                        }
                    }
                }
            }
        }
        if (knownMeals + unknownMeals > 0) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Food log", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (knownMeals > 0) Text("${ActivityRules.loggedCalories(entries)} kcal recorded",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    else Text("No calories recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${knownMeals + unknownMeals} meal entries • $unknownMeals without calorie values",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Timeline", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                Text("${entries.size} entries", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        if (entries.isEmpty()) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(18.dp)) {
                    Text("No activities logged", fontWeight = FontWeight.SemiBold)
                    Text(if (selectedDate == today) "Tap an activity above to record the current time."
                         else "There are no activity entries for this date.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(entries, key = { it.id }) { entry ->
            ActivityEntryCard(entry, onEdit = { onEdit(entry) }, onDelete = { onDelete(entry) })
        }
    }
}

@Composable
private fun ActivityEntryCard(entry: ActivityEntry, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val isMeal = LogKind.fromStored(entry.kind)?.isMeal == true
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(entry.label(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (isMeal) Text(entry.caloriesKcal?.let { "$it kcal" } ?: "Calories not recorded",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Text(activityTime(entry), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options for ${entry.label()}")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit entry") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Delete entry") }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            entry.note?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp))
            }
            if (isMeal && entry.caloriesKcal == null) {
                TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text("Add optional calories")
                }
            }
        }
    }
}

@Composable
internal fun ActivityEntryEditor(entry: ActivityEntry, onDismiss: () -> Unit, onSave: (ActivityEntry) -> Unit) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background == Color.Black
    val pickerTheme = if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
    val original = Instant.ofEpochMilli(entry.occurredAt).atZone(ActivityRules.zoneFor(entry))
    var kind by remember(entry) { mutableStateOf(LogKind.fromStored(entry.kind) ?: LogKind.MEAL) }
    var date by remember(entry) { mutableStateOf(original.toLocalDate()) }
    var hour by remember(entry) { mutableIntStateOf(original.hour) }
    var minute by remember(entry) { mutableIntStateOf(original.minute) }
    var calories by remember(entry) { mutableStateOf(entry.caloriesKcal?.toString().orEmpty()) }
    var note by remember(entry) { mutableStateOf(entry.note.orEmpty()) }
    var showKinds by remember { mutableStateOf(false) }
    val validCalories = !kind.isMeal || ActivityRules.validCalories(calories)
    val updated = if (validCalories) runCatching {
        ActivityRules.edit(entry, kind, date, hour, minute, calories, note)
    }.getOrNull() else null
    val future = updated?.occurredAt?.let { it > System.currentTimeMillis() } == true

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit activity") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Activity", style = MaterialTheme.typography.labelMedium)
                Box {
                    OutlinedButton(onClick = { showKinds = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(kind.label)
                    }
                    DropdownMenu(expanded = showKinds, onDismissRequest = { showKinds = false }) {
                        LogKind.entries.filter { !it.isPrayer || it in PrayerRules.dailyKinds(date) }.forEach { option ->
                            DropdownMenuItem(text = { Text(option.label) },
                                onClick = { kind = option; showKinds = false })
                        }
                    }
                }
                Text("Activity date and time", style = MaterialTheme.typography.labelMedium)
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        DatePickerDialog(context, pickerTheme, { _, year, month, day ->
                            date = LocalDate.of(year, month + 1, day)
                            kind = PrayerRules.kindForDate(kind, date)
                        }, date.year, date.monthValue - 1, date.dayOfMonth)
                            .apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                    }
                ) { Text(date.format(dateFormatter)) }
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    TimePickerDialog(context, pickerTheme,
                        { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                }) { Text(String.format(Locale.ROOT, "%02d:%02d", hour, minute)) }
                if (updated == null && validCalories) Text("This local time is unavailable. Choose a different time.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (future) Text("Activity time cannot be in the future.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (kind.isMeal) {
                    OutlinedTextField(
                        value = calories,
                        onValueChange = { if (it.length <= 6) calories = it },
                        label = { Text("Calories (optional)") },
                        suffix = { Text("kcal") },
                        isError = !validCalories,
                        supportingText = { Text(if (validCalories) "Leave blank if unknown." else "Enter a whole, non-negative number.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = note, onValueChange = { if (it.length <= ActivityRules.MAX_NOTE) note = it },
                    label = { Text(if (kind.isMeal) "Meal details (optional)" else "Note (optional)") },
                    minLines = 2, maxLines = 3, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(enabled = updated != null && !future, onClick = { updated?.let(onSave) }) { Text("Save changes") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
