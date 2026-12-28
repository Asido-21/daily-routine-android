package com.asido21.dailyroutine

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
internal fun PrayerLog(
    date: LocalDate, entries: List<ActivityEntry>, onLog: (LogKind) -> Unit,
    onEdit: (ActivityEntry) -> Unit, isSaving: (LogKind) -> Boolean,
    timetable: PrayerPlan? = null, onConfigure: (() -> Unit)? = null
) {
    val logged = PrayerRules.logged(date, entries)
    val colors = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily prayers", fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${logged.size}/5 logged", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
            if (timetable?.unavailable == true) Text("Timetable unavailable for today. Check settings.",
                style = MaterialTheme.typography.bodySmall, color = colors.error)
            if (onConfigure != null) TextButton(onClick = onConfigure, contentPadding = PaddingValues(0.dp)) {
                Text(if (timetable == null || timetable.times.isEmpty()) "Set prayer times" else "Prayer settings")
            }
            LinearProgressIndicator(progress = { logged.size / 5f }, modifier = Modifier.fillMaxWidth())
            PrayerRules.dailyKinds(date).chunked(3).forEach { kinds ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                    kinds.forEach { kind ->
                        val entry = logged[kind]
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledTonalButton(
                                onClick = { if (entry == null) onLog(kind) else onEdit(entry) },
                                enabled = !isSaving(kind), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                colors = if (entry != null) ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer
                                ) else ButtonDefaults.filledTonalButtonColors()
                            ) {
                                if (entry != null) {
                                    Icon(Icons.Default.Check, contentDescription = "Logged", modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(3.dp))
                                }
                                Text(kind.label, style = MaterialTheme.typography.labelLarge)
                            }
                            Text(entry?.let { "Logged ${activityTime(it)}" } ?: "Not logged",
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            timetable?.let { plan ->
                                PrayerTimetable.label(plan, kind, java.time.ZoneId.systemDefault())?.let {
                                    Text("Start $it", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    repeat(3 - kinds.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
