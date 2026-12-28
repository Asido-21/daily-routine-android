package com.asido21.dailyroutine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

@Composable
private fun progressColor(level: Int): Color {
    val c = MaterialTheme.colorScheme
    return when (level) {
        0 -> c.surfaceContainerHigh
        1 -> c.secondaryContainer
        2 -> c.primary.copy(alpha = .28f)
        3 -> c.primary.copy(alpha = .60f)
        else -> c.primary
    }
}

private fun displayTime(epoch: Long): String =
    Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

@Composable
internal fun ProgressScreen(
    today: LocalDate,
    summary: StreakSummary,
    tasks: List<DailyTask>,
    history: List<Completion>,
    postponements: List<TaskPostponement>,
    schedules: List<TaskSchedule>,
    rest: Set<String>,
    activityDao: ActivityDao,
    onReason: (Completion) -> Unit,
    onCorrect: (Completion) -> Unit,
    onAllHistory: () -> Unit,
    onAnalytics: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedText by rememberSaveable { mutableStateOf(today.toString()) }
    var yearView by rememberSaveable { mutableStateOf(false) }
    var prayerView by rememberSaveable { mutableStateOf(false) }
    val prayerFlow = remember(activityDao) { activityDao.observeKinds(PrayerRules.allKinds.map { it.name }) }
    val prayers by prayerFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val prayerCounts = remember(prayers) {
        prayers.groupBy { it.localDate }.mapNotNull { (date, entries) ->
            runCatching { LocalDate.parse(date) }.getOrNull()?.let { it to PrayerRules.logged(it, entries).size }
        }.toMap()
    }
    val prayerStart = prayerCounts.keys.minOrNull()
    fun prayerCount(date: LocalDate): Int? = if (prayerStart == null || date.isBefore(prayerStart)) null
        else prayerCounts[date] ?: 0
    val selected = minOf(LocalDate.parse(selectedText), today)
    val days = remember(summary.days) { summary.days.associateBy { it.date } }
    val current = days[selected]
    val selectedLogs = history.filter { it.date == selected.toString() }
    val eligible = StreakRules.eligibleTasks(tasks, history, selected, schedules, rest)
    val activityFlow = remember(selected) { activityDao.observeDate(selected.toString()) }
    val loadedActivities by activityFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val entries = loadedActivities.filter { it.localDate == selected.toString() }
    val lastWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val count = if (yearView) 53 else 13
    val first = lastWeek.minusWeeks((count - 1).toLong())
    val weeks = remember(first, count) { List(count) { first.plusWeeks(it.toLong()) } }
    val periodStart = first
    val periodDays = summary.days.filter { !it.date.isBefore(periodStart) && !it.date.isAfter(today) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, weeks.size - 5))
    val scope = rememberCoroutineScope()
    LaunchedEffect(yearView, lastWeek) { listState.scrollToItem(weeks.lastIndex) }
    val total = periodDays.sumOf { it.required }
    val onTime = periodDays.sumOf { it.onTime }
    val percent = if (total > 0) onTime * 100 / total else null
    val periodPrayerCounts = remember(prayerCounts, first, today, prayerStart) {
        generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }
            .mapNotNull { prayerCount(it) }.toList()
    }
    val prayerPercent = if (periodPrayerCounts.isEmpty()) null else
        periodPrayerCounts.sum() * 100 / (periodPrayerCounts.size * 5)
    val prayerStreak = remember(prayerCounts, today) {
        val start = if ((prayerCounts[today] ?: 0) < 5) today.minusDays(1) else today
        generateSequence(start) { it.minusDays(1) }.takeWhile { prayerCounts[it] == 5 }.count()
    }

    LazyColumn(
        modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Progress", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onAnalytics) { Text("Analytics") }
                OutlinedButton(onClick = onAllHistory) { Text("All history") }
            }
        }
        item {
            Card(shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !prayerView, onClick = { prayerView = false }, label = { Text("Tasks") })
                        FilterChip(selected = prayerView, onClick = { prayerView = true }, label = { Text("Prayers") })
                    }
                    if (prayerView) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MetricBlock(prayerPercent?.let { "$it%" } ?: "—", "Prayers logged", Modifier.weight(1f))
                            MetricBlock(periodPrayerCounts.count { it == 5 }.toString(), "5/5 days", Modifier.weight(1f))
                            MetricBlock(prayerStreak.toString(), "Day streak", Modifier.weight(1f))
                        }
                    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricBlock(percent?.let { "$it%" } ?: "—", "Of planned on time", Modifier.weight(1f))
                        MetricBlock(periodDays.count { it.perfect }.toString(), "Perfect days", Modifier.weight(1f))
                        MetricBlock(summary.punctuality.toString(), "Day streak", Modifier.weight(1f))
                    }
                    Text(if (prayerView) "Prayer calendar" else "Punctuality calendar", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = !yearView, onClick = { yearView = false; selectedText = today.toString() },
                            label = { Text("13 weeks") })
                        FilterChip(selected = yearView, onClick = { yearView = true; selectedText = today.toString() },
                            label = { Text("1 year") })
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { selectedText = today.toString(); scope.launch { listState.animateScrollToItem(weeks.lastIndex) } }) { Text("Today") }
                    }
                    Text(if (prayerView) "Select a date; scroll sideways for earlier weeks." else "Select a date; scroll sideways. R = planned rest.", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    // A horizontally scrollable calendar allows larger targets on a phone
                    // instead of copying a dense desktop contribution chart.
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                                Box(Modifier.size(width = 18.dp, height = 48.dp), contentAlignment = Alignment.Center) {
                                    Text(it, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        key(yearView, today) {
                            LazyRow(Modifier.weight(1f), state = listState, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(weeks, key = { it.toString() }) { week ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        val monthDate = (0L..6L).map { week.plusDays(it) }.firstOrNull { it.dayOfMonth == 1 }
                                        Box(Modifier.width(48.dp).height(18.dp), contentAlignment = Alignment.CenterStart) {
                                            Text(monthDate?.format(DateTimeFormatter.ofPattern("MMM")) ?: "",
                                                style = MaterialTheme.typography.labelSmall)
                                        }
                                        for (offset in 0L..6L) {
                                            val date = week.plusDays(offset)
                                            if (date.isAfter(today)) {
                                                Spacer(Modifier.size(48.dp))
                                                continue
                                            }
                                            val info = days[date]
                                            val level = if (prayerView) PrayerRules.level(prayerCount(date)) else progressLevel(info)
                                            val restDay = !prayerView && date.toString() in rest
                                            val shape = RoundedCornerShape(8.dp)
                                            val isSelected = date == selected
                                            val description = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")) +
                                                if (prayerView) prayerCount(date)?.let { ", $it of 5 prayers logged" } ?: ", not tracked"
                                                else if (date.toString() in rest) ", planned rest"
                                                else if (info == null || info.required == 0) ", no tracked tasks" else
                                                    ", ${info.onTime} of ${info.required} on time"
                                            Box(
                                                Modifier.size(48.dp).clip(shape).background(if (restDay) MaterialTheme.colorScheme.secondaryContainer else progressColor(level))
                                                    .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape) else Modifier)
                                                    .selectable(selected = isSelected, role = Role.Button, onClick = { selectedText = date.toString() })
                                                    .semantics { contentDescription = description },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(if (restDay) "R" else date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (level == 4) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        (0..4).forEach { level ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(progressColor(level)))
                                Text((if (prayerView) listOf("No data","0/5","1–2","3–4","5/5") else listOf("No plan","0%","<50%","50%+","Perfect"))[level],
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy")),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (prayerView) {
                val logged = PrayerRules.logged(selected, entries)
                Text("${logged.size}/5 prayers logged", color = MaterialTheme.colorScheme.onSurfaceVariant)
                PrayerRules.dailyKinds(selected).forEach { kind ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                        Text(logged[kind]?.let { activityTime(it) } ?: "Not logged",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (selected.toString() in rest) Text("Planned rest day • streak paused", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (current == null || current.required == 0) Text("No scheduled tasks tracked for this date.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricBlock(current.onTime.toString(), "On time", Modifier.weight(1f))
                    MetricBlock((current.done - current.onTime).toString(), "Late", Modifier.weight(1f))
                    MetricBlock(current.skipped.toString(), "Skipped", Modifier.weight(1f))
                    MetricBlock(current.unresolved.toString(), if (selected == today) "Unlogged" else "Missed", Modifier.weight(1f))
                }
            }
        }
        val logByTask = selectedLogs.associateBy { it.taskId }
        if (!prayerView && (eligible.isNotEmpty() || selectedLogs.isNotEmpty())) item {
            Text("Scheduled tasks", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
        }
        items(if (prayerView) emptyList() else eligible, key = { "task-${it.id}" }) { task ->
            val log = logByTask[task.id]
            val postponed = postponements.find { it.taskId == task.id && it.date == selected.toString() }
            val planned = RoutinePlanner.plan(task, selected, ZoneId.systemDefault(), RoutinePlanner.scheduleAt(task, selected, schedules), postponed)
            ProgressTaskRow(task.name, log, selected == today, onReason, onCorrect, planned, postponed?.originalPlannedAt)
        }
        items(if (prayerView) emptyList() else selectedLogs.filter { log -> eligible.none { it.id == log.taskId } }, key = { "old-${it.taskId}" }) { log ->
            ProgressTaskRow(log.taskName, log, selected == today, onReason, onCorrect)
        }
        item { Text("Activity log", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        if (entries.isEmpty()) item {
            Text("No activity entries on this date.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(entries, key = { "activity-${it.id}" }) { entry ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(LogKind.fromStored(entry.kind)?.label ?: "Activity", fontWeight = FontWeight.SemiBold)
                        val details = listOfNotNull(entry.caloriesKcal?.let { "$it kcal" }, entry.note)
                        if (details.isNotEmpty()) Text(details.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(activityTime(entry), fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun MetricBlock(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 6.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProgressTaskRow(name: String, log: Completion?, isToday: Boolean, onReason: (Completion) -> Unit, onCorrect: (Completion) -> Unit,
                            planned: Long? = null, originalPlan: Long? = null) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(log?.taskName ?: name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                val status = when (log?.status) {
                    "ON_TIME" -> "On time"
                    "LATE" -> "Late"
                    "SKIPPED" -> "Skipped"
                    else -> if (isToday) "Not logged" else "Missed"
                }
                Text(status, style = MaterialTheme.typography.labelMedium,
                    color = if (log?.status == "ON_TIME") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (log == null && planned != null) {
                val original = originalPlan?.let { "Original ${displayTime(it)} • " }.orEmpty()
                Text("${original}Planned ${displayTime(planned)}", style = MaterialTheme.typography.bodySmall)
            }
            if (log != null) {
                val zone = completionZone(log)
                val original = log.originalPlannedAt?.let { "Original ${calendarTime(it, zone)} • " }.orEmpty()
                Text("${original}Planned ${calendarTime(log.plannedAt, zone)} • Logged ${calendarTime(log.actualAt, zone)}",
                    style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { onCorrect(log) }, contentPadding = PaddingValues(0.dp)) { Text("Correct or undo log") }
                if (log.status != "ON_TIME") {
                    log.reason?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    log.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    TextButton(onClick = { onReason(log) }) { Text(if (log.reason == null) "Add reason" else "Edit reason") }
                }
            }
        }
    }
}
