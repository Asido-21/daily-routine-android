package com.asido21.dailyroutine

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId

@Composable
private fun <T> ChoiceMenu(label: String, current: T, options: Map<T, String>, onChange: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(options[current] ?: current.toString())
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { (key, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { expanded = false; onChange(key) }) }
            }
        }
    }
}

@Composable
internal fun PrayerSettingsScreen(initial: PrayerSettings, today: LocalDate, onBack: () -> Unit,
                                  onSave: (PrayerSettings) -> Unit, modifier: Modifier = Modifier) {
    var settings by remember(initial) { mutableStateOf(initial) }
    var lat by remember(initial) { mutableStateOf(if (initial.mode == "OFF" && initial.latitude == 0.0) "" else initial.latitude.toString()) }
    var lon by remember(initial) { mutableStateOf(if (initial.mode == "OFF" && initial.longitude == 0.0) "" else initial.longitude.toString()) }
    val latitude = lat.toDoubleOrNull()
    val longitude = lon.toDoubleOrNull()
    val coordinatesValid = latitude != null && latitude.isFinite() && latitude in -90.0..90.0 &&
        longitude != null && longitude.isFinite() && longitude in -180.0..180.0
    val draft = settings.copy(latitude = latitude ?: settings.latitude, longitude = longitude ?: settings.longitude)
    val zone = ZoneId.systemDefault()
    val preview = remember(draft, today, zone, coordinatesValid) {
        if (draft.mode == "CALCULATED" && !coordinatesValid) PrayerPlan(today, emptyMap(), true)
        else PrayerTimetable.calculate(draft, today, zone)
    }
    val manualOrdered = PrayerTimetable.manualOrdered(draft)
    val valid = PrayerTimetable.valid(draft) && (draft.mode != "CALCULATED" || coordinatesValid) &&
        (draft.mode != "MANUAL" || manualOrdered)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = onBack) { Text("Back to settings") }
            Text("Prayer timetable", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("All calculations run on your phone. No GPS, account or internet access.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            ChoiceMenu("Timetable mode", settings.mode, linkedMapOf("OFF" to "Logging only", "CALCULATED" to "Calculate offline", "MANUAL" to "Manual local timetable")) {
                settings = settings.copy(mode = it)
            }
        }
        if (settings.mode == "CALCULATED") {
            item {
                Text("Location and method", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Enter approximate city coordinates. Use the phone’s local time zone: ${zone.id}. Update coordinates after travelling.")
                OutlinedTextField(value = lat, onValueChange = { if (it.length <= 14) lat = it }, label = { Text("Latitude (−90…90)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text), singleLine = true,
                    isError = lat.isNotBlank() && (latitude == null || latitude !in -90.0..90.0), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = lon, onValueChange = { if (it.length <= 14) lon = it }, label = { Text("Longitude (−180…180)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text), singleLine = true,
                    isError = lon.isNotBlank() && (longitude == null || longitude !in -180.0..180.0), modifier = Modifier.fillMaxWidth())
            }
            item { ChoiceMenu("Calculation method", settings.method, PrayerTimetable.methods) { settings = settings.copy(method = it) } }
            item { ChoiceMenu("Asr shadow convention", settings.asr, linkedMapOf("HANAFI" to "Hanafi (later Asr)", "SHAFI" to "Standard / Shafi (earlier Asr)")) { settings = settings.copy(asr = it) } }
            item { ChoiceMenu("High-latitude twilight", settings.highLatitude, PrayerTimetable.highLatitudeRules) { settings = settings.copy(highLatitude = it) } }
            item {
                Text("Minute adjustments", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Compare with your local mosque timetable. Adjust each start time if needed.")
                OffsetRow("Fajr", settings.fajrOffset) { settings = settings.copy(fajrOffset = it) }
                OffsetRow("Dhuhr", settings.dhuhrOffset) { settings = settings.copy(dhuhrOffset = it) }
                OffsetRow("Asr", settings.asrOffset) { settings = settings.copy(asrOffset = it) }
                OffsetRow("Maghrib", settings.maghribOffset) { settings = settings.copy(maghribOffset = it) }
                OffsetRow("Isha", settings.ishaOffset) { settings = settings.copy(ishaOffset = it) }
            }
        }
        if (settings.mode == "MANUAL") item {
            Text("Set prayer start times", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("These repeat each local day. Update them to match your mosque timetable; defaults are placeholders.")
            TimeChoice("Fajr", settings.manualFajr, { settings = settings.copy(manualFajr = it) }, Modifier.fillMaxWidth())
            TimeChoice("Dhuhr", settings.manualDhuhr, { settings = settings.copy(manualDhuhr = it) }, Modifier.fillMaxWidth())
            TimeChoice("Asr", settings.manualAsr, { settings = settings.copy(manualAsr = it) }, Modifier.fillMaxWidth())
            TimeChoice("Maghrib", settings.manualMaghrib, { settings = settings.copy(manualMaghrib = it) }, Modifier.fillMaxWidth())
            TimeChoice(if (settings.manualIsha < settings.manualFajr) "Isha (next day)" else "Isha", settings.manualIsha, { settings = settings.copy(manualIsha = it) }, Modifier.fillMaxWidth())
            Text("For an Isha time after midnight, choose a time earlier than Fajr.", style = MaterialTheme.typography.bodySmall)
            if (!manualOrdered) Text("Choose times in daily prayer order.", color = MaterialTheme.colorScheme.error)
        }
        if (settings.mode != "OFF") {
            item {
                HorizontalDivider()
                Text("Friday · Jumu’ah", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Set the actual congregation time yourself; it cannot be calculated from the sun.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Use custom Friday time", Modifier.weight(1f))
                    Switch(checked = settings.jummahMinute != null, onCheckedChange = {
                        settings = settings.copy(jummahMinute = if (it) settings.manualDhuhr else null)
                    })
                }
                settings.jummahMinute?.let { TimeChoice("Jumu’ah", it, { value -> settings = settings.copy(jummahMinute = value) }, Modifier.fillMaxWidth()) }
            }
            item {
                Text("Preview · $today", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (preview.unavailable) Text("A valid timetable could not be calculated for these settings/date. Use a locally verified manual timetable if necessary.",
                    color = MaterialTheme.colorScheme.error)
                PrayerRules.dailyKinds(today).forEach { kind ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.label, Modifier.weight(1f))
                        Text(PrayerTimetable.label(preview, kind, zone) ?: if (kind == LogKind.JUMMAH) "Set Friday time" else "Unavailable")
                    }
                }
            }
            item {
                Text("Individual reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                PrayerRules.allKinds.forEachIndexed { index, kind ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.label, Modifier.weight(1f))
                        Switch(checked = settings.enabledMask and (1 shl index) != 0,
                            enabled = kind != LogKind.JUMMAH || settings.jummahMinute != null,
                            onCheckedChange = { settings = settings.copy(enabledMask = settings.enabledMask xor (1 shl index)) })
                    }
                }
                Text("Calculated starts are estimates, not definitive religious guidance. Verify the chosen timetable with your mosque, especially at high latitudes.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Button(enabled = valid, onClick = { onSave(draft) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Save prayer settings") } }
    }
}

@Composable
private fun OffsetRow(name: String, value: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        OutlinedButton(onClick = { onChange(value - 1) }, enabled = value > -60) { Text("−") }
        Text(if (value > 0) "+$value min" else "$value min", Modifier.padding(horizontal = 12.dp))
        OutlinedButton(onClick = { onChange(value + 1) }, enabled = value < 60) { Text("+") }
    }
}
