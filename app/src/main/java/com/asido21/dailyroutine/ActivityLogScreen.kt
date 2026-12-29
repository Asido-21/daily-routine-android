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
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily log", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (onOpenLog != null) TextButton(onClick = onOpenLog) { Text("History ›") }
            }
            listOf(LogKind.WAKE, LogKind.BRUSH, LogKind.BREAKFAST, LogKind.LUNCH, LogKind.DINNER, LogKind.SNACK).chunked(2).forEach { kinds ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    kinds.forEach { kind ->
                        val latest = todayEntries.firstOrNull { it.kind == kind.name }
                        ActivityTile(kind, latest, { onLog(kind) }, !isSaving(kind), Modifier.weight(1f))
                    }
                }
            }
            TextButton(onClick = { onLog(LogKind.MEAL) }, enabled = !isSaving(LogKind.MEAL),
                contentPadding = PaddingValues(horizontal = 4.dp)) { Text("+ Other meal") }
        }
    }
}
@Composable
internal fun ActivityLogScreen(
    today: LocalDate,
    dao: ActivityDao,
    onLog: (LogKind, LocalDate) -> Unit,
    onEdit: (ActivityEntry) -> Unit,
    onDelete: (ActivityEntry) -> Unit,
    isSaving: (LogKind) -> Boolean,
    timetable: PrayerPlan? = null,
    onPrayerSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.background.isDarkSurface()
    var selection by rememberSaveable { mutableStateOf(today.toString()) }
    val selectedDate = LocalDate.parse(selection).coerceAtMost(today)
    val date = selectedDate.toString()
    val flow = remember(dao, date) { dao.observeDate(date) }
    val records by flow.collectAsStateWithLifecycle(initialValue = emptyList())
    val entries = remember(records, date) { records.filter { it.localDate == date } }
    val totals = remember(entries) { NutritionRules.totals(entries) }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Activity log", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Your actual day, at your pace.", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        item { QuickLogOverview(entries, { onLog(it, selectedDate) }, onOpenLog = null, isSaving = isSaving) }
        item { PrayerLog(selectedDate, entries, { onLog(it, selectedDate) }, onEdit, isSaving,
            timetable.takeIf { selectedDate == today }, onPrayerSettings) }
        if (totals.meals > 0) item { NutritionSummaryCard(totals) }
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
                    Text(if (selectedDate == today) "Choose an activity above, then confirm the time."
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
                    if (isMeal) Text(nutritionLine(entry),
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
            if (isMeal && entry.nutritionSource in listOf("GEMINI_ESTIMATE", "EDITED_ESTIMATE")) Text("Estimated • editable", style = MaterialTheme.typography.labelSmall, color = colors.primary)
            entry.note?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp))
            }
            if (isMeal) {
                TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(if (entry.caloriesKcal == null) "Add meal details" else "View or edit nutrition")
                }
            }
        }
    }
}
