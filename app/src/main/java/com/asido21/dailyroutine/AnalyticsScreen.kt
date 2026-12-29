package com.asido21.dailyroutine

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

private fun delayLabel(value: Double?) = value?.let { String.format(Locale.getDefault(), "%.1f min", it) } ?: "—"

@Composable
internal fun AnalyticsScreen(today: LocalDate, now: Long, tasks: List<DailyTask>, schedules: List<TaskSchedule>,
                             history: List<Completion>, rest: Set<String>, postponements: List<TaskPostponement>,
                             activityDao: ActivityDao, onBack: () -> Unit, modifier: Modifier = Modifier) {
    var period by rememberSaveable { mutableIntStateOf(7) }
    var showFullTrend by rememberSaveable { mutableStateOf(false) }
    val from = today.minusDays(period.toLong() - 1)
    val rows by produceState(emptyList<ReportOccurrence>(), from, today, now, tasks, schedules, history, rest, postponements) {
        value = withContext(Dispatchers.Default) {
            AnalyticsRules.occurrences(tasks, history, schedules, rest, postponements, from, today, now, ZoneId.systemDefault())
        }
    }
    val metrics = remember(rows) { AnalyticsRules.metrics(rows) }
    val daily = remember(rows) { rows.groupBy { it.date }.mapValues { (_, v) -> AnalyticsRules.metrics(v) } }
    val perTask = remember(rows) { rows.filter { it.tracked }.groupBy { it.taskId }.values.map {
        it.last().name to AnalyticsRules.metrics(it)
    }.sortedByDescending { (_, m) -> m.missed + m.skipped + m.late } }
    val prayerFlow = remember(activityDao) { activityDao.observeKinds(PrayerRules.allKinds.map { it.name }) }
    val prayerLogs by prayerFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val prayerStart = remember(prayerLogs) { prayerLogs.minOfOrNull { it.localDate }?.let(LocalDate::parse) }
    val prayerByDay = remember(prayerLogs) { prayerLogs.groupBy { it.localDate } }
    val prayerDates = generateSequence(maxOf(from, prayerStart ?: today.plusDays(1))) { it.plusDays(1) }.takeWhile { it <= today }.toList()
    val prayerCounts = prayerDates.associateWith { PrayerRules.logged(it, prayerByDay[it.toString()].orEmpty()) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = onBack) { Text("Back to progress") }
            Text("Analytics", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = period == 7, onClick = { period = 7; showFullTrend = false }, label = { Text("Last 7 days") })
                FilterChip(selected = period == 30, onClick = { period = 30; showFullTrend = false }, label = { Text("Last 30 days") })
            }
            Text("$from – $today", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Task punctuality", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(metrics.onTimePercent?.let { "$it%" } ?: "—", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                    Text("${metrics.onTime} on time / ${metrics.resolved} resolved or missed • ${metrics.pending} pending")
                    metrics.onTimePercent?.let { LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth()) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(delayLabel(metrics.averageDelayMinutes), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Avg delay (completed)", style = MaterialTheme.typography.labelSmall)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("${metrics.completed}/${metrics.planned}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text("Completed / planned", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text("${metrics.late} late • ${metrics.skipped} skipped • ${metrics.missed} missed")
                    Text("Early completions have zero delay. Upcoming tasks and rest days do not reduce the on-time rate.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Text("Daily trend", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
        items(((if (showFullTrend) 0 else maxOf(0, period - 7)) until period).map { from.plusDays(it.toLong()) }, key = { "trend-$it" }) { date ->
            val m = daily[date]
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(date.toString().substring(5), style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(50.dp))
                LinearProgressIndicator(progress = { (m?.onTimePercent ?: 0) / 100f }, modifier = Modifier.weight(1f).height(8.dp))
                Text(m?.onTimePercent?.let { "$it%" } ?: if (date.toString() in rest) "Rest" else "—", modifier = Modifier.width(42.dp),
                    style = MaterialTheme.typography.labelMedium)
            }
        }
        if (period > 7) item { TextButton(onClick = { showFullTrend = !showFullTrend }) {
            Text(if (showFullTrend) "Show latest 7 days" else "Show all 30 days")
        } }
        item { Text("Most common reasons", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
        if (metrics.reasons.isEmpty()) item { Text("No saved late or skip reasons for this period.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(metrics.reasons.take(8), key = { "reason-${it.first}" }) { (reason, count) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(reason, Modifier.weight(1f)); Text("$count", fontWeight = FontWeight.Bold)
            }
        }
        item { Text("Individual tasks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold) }
        if (perTask.isEmpty()) item { Text("No tracked tasks in this period.") }
        items(perTask) { (name, m) ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text(m.onTimePercent?.let { "$it%" } ?: "—", fontWeight = FontWeight.Bold)
                    }
                    Text("${m.onTime} on time • ${m.late} late • ${m.skipped} skipped • ${m.missed} missed",
                        style = MaterialTheme.typography.bodySmall)
                    Text("Avg delay ${delayLabel(m.averageDelayMinutes)} • ${m.pending} pending", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        item {
            Text("Prayer completion", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (prayerDates.isEmpty()) Text("Log your first prayer to start this report.")
            else {
                Text("${prayerCounts.values.sumOf { it.size }} / ${prayerDates.size * 5} prayers logged")
                Text("${prayerCounts.values.count { it.size == 5 }} full days • ${prayerDates.size} tracked days")
                PrayerRules.allKinds.forEach { kind ->
                    val possible = prayerDates.count { kind in PrayerRules.dailyKinds(it) }
                    val done = prayerCounts.values.count { kind in it }
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.label, Modifier.weight(1f)); Text("$done/$possible")
                    }
                }
                Text("Prayer tracking is independent of routine punctuality; today’s prayers may still be pending.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
