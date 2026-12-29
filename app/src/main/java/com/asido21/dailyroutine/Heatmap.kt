package com.asido21.dailyroutine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
internal fun heatColor(level: Int, accent: Color): Color = when (level) {
    0 -> MaterialTheme.colorScheme.surfaceContainerHigh
    1 -> accent.copy(alpha = .13f)
    2 -> accent.copy(alpha = .35f)
    3 -> accent.copy(alpha = .62f)
    else -> accent
}

@Composable
internal fun ActivityHeatmap(weeks: List<HeatWeek>, selected: LocalDate, onSelect: (LocalDate) -> Unit,
                             accent: Color, modifier: Modifier = Modifier) {
    // A fixed-size lazy week strip: only visible week columns are composed.
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = (weeks.size - 5).coerceAtLeast(0))
    LaunchedEffect(weeks.firstOrNull()?.start, weeks.size) {
        if (weeks.isNotEmpty()) scroll.scrollToItem((weeks.size - 1).coerceAtLeast(0))
    }
    val selectedState = rememberUpdatedState(selected)
    val callback = rememberUpdatedState(onSelect)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Column(Modifier.padding(top = 24.dp)) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { day ->
                Box(Modifier.width(16.dp).height(48.dp), contentAlignment = Alignment.Center) {
                    Text(day, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        LazyRow(Modifier.weight(1f).height(360.dp), state = scroll, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
            items(weeks, key = { it.start.toString() }, contentType = { "week" }) { week ->
                Column {
                    Box(Modifier.width(48.dp).height(24.dp), contentAlignment = Alignment.Center) {
                        Text(week.month, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    week.cells.forEach { cell ->
                        val selectedCell = selectedState.value == cell.date
                        if (cell.available) {
                            Box(Modifier.size(48.dp).selectable(selected = selectedCell, role = Role.Button,
                                onClick = { callback.value(cell.date) }).semantics { contentDescription = cell.description },
                                contentAlignment = Alignment.Center) {
                                val shape = RoundedCornerShape(11.dp)
                                val fill = if (cell.rest) MaterialTheme.colorScheme.secondaryContainer else heatColor(cell.level, accent)
                                Box(Modifier.size(42.dp).clip(shape).background(fill)
                                    .then(if (selectedCell) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, shape) else Modifier),
                                    contentAlignment = Alignment.Center) {
                                    // For dark themes stronger colors are generally light; dark text on strong fill.
                                    val textColor = if (!cell.rest && cell.level == 4)
                                        if (accent.isDarkSurface()) Color.White else Color(0xFF171717)
                                    else MaterialTheme.colorScheme.onSurface
                                    Text(if (cell.rest) "R" else cell.date.dayOfMonth.toString(), color = textColor,
                                        style = MaterialTheme.typography.labelMedium, fontWeight = if (selectedCell) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        } else Spacer(Modifier.size(48.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun HeatLegend(labels: List<String>, accent: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        labels.forEachIndexed { i, label ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(heatColor(i, accent)))
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
