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
            LinearProgressIndicator(progress = { logged.size / 5f }, modifier = Modifier.fillMaxWidth().height(7.dp), color = accentTint(1))
            PrayerRules.dailyKinds(date).chunked(2).forEach { kinds ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    kinds.forEach { kind ->
                        val entry = logged[kind]
                        val tint = if (entry != null) accentTint(1) else accentTint(2)
                        Surface(onClick = { if (entry == null) onLog(kind) else onEdit(entry) }, enabled = !isSaving(kind),
                            modifier = Modifier.weight(1f).heightIn(min = 76.dp), shape = RoundedCornerShape(16.dp),
                            color = tint.copy(alpha = .12f)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(kind.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (entry != null) Icon(Icons.Default.Check, contentDescription = "Logged", tint = tint, modifier = Modifier.size(18.dp))
                                    else Text("+", color = tint, style = MaterialTheme.typography.titleMedium)
                                }
                                Text(entry?.let { activityTime(it) } ?: "Set time", color = tint, style = MaterialTheme.typography.labelLarge)
                                timetable?.let { plan -> PrayerTimetable.label(plan, kind, java.time.ZoneId.systemDefault())?.let {
                                    Text("Starts $it", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                } }
                            }
                        }
                    }
                    if (kinds.size == 1) Spacer(Modifier.weight(1f))
                }
            }

        }
    }
}
