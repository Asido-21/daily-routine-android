package com.asido21.dailyroutine

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

fun nutritionLine(entry: ActivityEntry): String = listOfNotNull(
    entry.caloriesKcal?.let { "$it kcal" }, entry.proteinG?.let { "P $it g" },
    entry.carbsG?.let { "C $it g" }, entry.fatG?.let { "F $it g" }
).joinToString(" · ").ifBlank { "Nutrition not recorded" }

@Composable
internal fun NutritionSummaryCard(t: NutritionTotals) {
    val colors = MaterialTheme.colorScheme
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Nutrition summary", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("${t.meals} meals", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            Text(if (t.withCalories > 0) "${t.calories} kcal" else "— kcal", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("${t.withCalories} of ${t.meals} meals have calorie values", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NutritionMetric("Protein", t.protein, t.withProtein, t.meals, accentTint(1), Modifier.weight(1f))
                NutritionMetric("Carbs", t.carbs, t.withCarbs, t.meals, accentTint(2), Modifier.weight(1f))
                NutritionMetric("Fat", t.fat, t.withFat, t.meals, accentTint(3), Modifier.weight(1f))
            }
            Text("Recorded totals only. Values may be incomplete or estimated.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun NutritionMetric(label: String, grams: Long, count: Int, meals: Int, tint: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Surface(modifier, color = tint.copy(alpha = .12f), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(if (count > 0) "$grams g" else "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("$count/$meals meals", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun GeminiSettingsCard() {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var setup by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var enabled by remember(refresh) { mutableStateOf(GeminiNutrition.enabled(context)) }
    val hasKey = remember(refresh) { GeminiNutrition.hasKey(context) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Gemini meal estimates", style = MaterialTheme.typography.titleMedium)
                    Text(if (enabled) "Available on request" else "Off · manual logging available", style = MaterialTheme.typography.bodySmall)
                }
                Switch(enabled, { value -> if (value && !hasKey) setup = true else {
                    GeminiNutrition.setEnabled(context, value); enabled = GeminiNutrition.enabled(context)
                } })
            }
            Text("Only food text you explicitly submit is sent to Google. Estimates are editable, not measurements. API usage may incur charges.", style = MaterialTheme.typography.bodySmall)
            if (hasKey) Text("Model: ${GeminiNutrition.model(context)}", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { setup = true }) { Text(if (hasKey) "Configure" else "Add API key") }
                if (hasKey) TextButton(onClick = { scope.launch { GeminiNutrition.forget(context); refresh++ } }) { Text("Remove key") }
            }
        }
    }
    if (setup) GeminiSetupDialog({ setup = false }, { setup = false; refresh++ })
}

@Composable
private fun GeminiSetupDialog(onDismiss: () -> Unit, onConfigured: () -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var apiKey by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(GeminiNutrition.model(c)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text("Connect Gemini") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Use your own Gemini API key for this personal app. It stays encrypted on this phone and is excluded from exports. No automatic requests.")
            TextButton(onClick = { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }) { Text("Create an API key in Google AI Studio ↗") }
            OutlinedTextField(apiKey, { apiKey = it.take(512) }, modifier = Modifier.fillMaxWidth(),
                label = { Text(if (GeminiNutrition.hasKey(c)) "New key (optional)" else "API key") },
                visualTransformation = PasswordVisualTransformation(), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            OutlinedTextField(model, { model = it.take(88) }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Gemini model") }, singleLine = true)
            Text("Use a key restricted to Gemini with a suitable quota. Direct mobile access is intended only for your personal sideloaded app.", style = MaterialTheme.typography.bodySmall)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = { Button(enabled = !busy && NutritionRules.validModel(model) && (apiKey.isNotBlank() || GeminiNutrition.hasKey(c)), onClick = {
        busy = true
        scope.launch {
            try { GeminiNutrition.configure(c, apiKey, model); GeminiNutrition.setEnabled(c, true); apiKey = ""; onConfigured() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Couldn't store this key. Check the key format and try again." }
            finally { busy = false }
        }
    }) { Text(if (busy) "Saving…" else "Save & enable") } }, dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } })
}

@Composable
internal fun ActivityEntryEditor(entry: ActivityEntry, saving: Boolean = false, saveError: String? = null, onDismiss: () -> Unit, onSave: (ActivityEntry) -> Unit) {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = MaterialTheme.colorScheme.background.luminance() < .3f
    val picker = if (dark) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
    val original = remember(entry) { Instant.ofEpochMilli(entry.occurredAt).atZone(ActivityRules.zoneFor(entry)) }
    var kind by remember(entry) { mutableStateOf(LogKind.fromStored(entry.kind) ?: LogKind.MEAL) }
    var date by remember(entry) { mutableStateOf(original.toLocalDate()) }
    var hour by remember(entry) { mutableIntStateOf(original.hour) }
    var minute by remember(entry) { mutableIntStateOf(original.minute) }
    var calories by remember(entry) { mutableStateOf(entry.caloriesKcal?.toString().orEmpty()) }
    var protein by remember(entry) { mutableStateOf(entry.proteinG?.toString().orEmpty()) }
    var carbs by remember(entry) { mutableStateOf(entry.carbsG?.toString().orEmpty()) }
    var fat by remember(entry) { mutableStateOf(entry.fatG?.toString().orEmpty()) }
    var note by remember(entry) { mutableStateOf(entry.note.orEmpty()) }
    var source by remember(entry) { mutableStateOf(entry.nutritionSource) }
    var assumptions by remember(entry) { mutableStateOf(entry.estimateNote) }
    var aiBusy by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var confirmAI by remember { mutableStateOf(false) }
    var setup by remember { mutableStateOf(false) }
    var aiEnabled by remember { mutableStateOf(GeminiNutrition.enabled(c)) }
    var showKinds by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    val valid = !kind.isMeal || (ActivityRules.validCalories(calories) && listOf(protein, carbs, fat).all(ActivityRules::validMacro))
    val edited = remember(entry, kind, date, hour, minute, calories, protein, carbs, fat, note, source, assumptions, valid) {
        if (!valid) null else runCatching {
            ActivityRules.edit(entry, kind, date, hour, minute, calories, note, protein, carbs, fat,
                source ?: if (kind.isMeal && listOf(calories, protein, carbs, fat).any { it.isNotBlank() }) "MANUAL" else null, assumptions)
        }.getOrNull()
    }
    val future = edited?.occurredAt?.let { it > System.currentTimeMillis() } == true
    val changed = edited != null && edited != entry || note != entry.note.orEmpty() ||
        listOf(calories, protein, carbs, fat) != listOf(entry.caloriesKcal, entry.proteinG, entry.carbsG, entry.fatG).map { it?.toString().orEmpty() }
    fun dismiss() { if (!saving) { if (changed || aiBusy) discard = true else onDismiss() } }
    fun manualChange() { source = if (source in listOf("GEMINI_ESTIMATE", "EDITED_ESTIMATE")) "EDITED_ESTIMATE" else "MANUAL" }
    Dialog(onDismissRequest = ::dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = ::dismiss, enabled = !saving) { Text("Cancel") }
                    Text(if (entry.id == 0L) "Log ${kind.label.lowercase()}" else "Edit ${kind.label.lowercase()}", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("When?", style = MaterialTheme.typography.titleLarge)
                    if (entry.localDate != original.toLocalDate().toString() && kind.isPrayer) Text("Prayer recorded for ${entry.localDate}; actual time shown below.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            DatePickerDialog(c, picker, { _, y, m, d -> date = LocalDate.of(y, m+1, d); kind = PrayerRules.kindForDate(kind, date) },
                                date.year, date.monthValue-1, date.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                        }, modifier = Modifier.weight(1f).heightIn(min = 56.dp), enabled = !saving && !aiBusy) {
                            Text(date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")))
                        }
                        FilledTonalButton(onClick = {
                            TimePickerDialog(c, picker, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                        }, modifier = Modifier.weight(.65f).heightIn(min = 56.dp), enabled = !saving && !aiBusy) {
                            Text(String.format(Locale.ROOT, "%02d:%02d", hour, minute), style = MaterialTheme.typography.titleLarge)
                        }
                    }
                    if (future || edited == null && valid) Text(if (future) "Choose a time that has already occurred." else "Choose a valid local time.", color = MaterialTheme.colorScheme.error)
                    Box {
                        OutlinedButton(onClick = { showKinds = true }, enabled = !saving && !aiBusy, modifier = Modifier.fillMaxWidth()) { Text("${kind.label}  ▾") }
                        DropdownMenu(showKinds, { showKinds = false }) {
                            LogKind.entries.filter { !it.isPrayer || it in PrayerRules.dailyKinds(date) }.forEach { option ->
                                DropdownMenuItem(text = { Text(option.label) }, onClick = { kind = option; showKinds = false })
                            }
                        }
                    }
                    OutlinedTextField(note, { value ->
                        note = value.take(ActivityRules.MAX_NOTE)
                        if (source == "GEMINI_ESTIMATE") source = "EDITED_ESTIMATE"
                    }, enabled = !aiBusy && !saving, modifier = Modifier.fillMaxWidth(),
                        label = { Text(if (kind.isMeal) "What did you eat?" else "Note (optional)") },
                        placeholder = { Text(if (kind.isMeal) "e.g. 2 eggs, 1 slice of toast, milk tea" else "Add context") },
                        minLines = 3, maxLines = 6)
                    if (kind.isMeal) {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("✦ Estimate nutrition", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("Add portions and ingredients above for a more useful estimate. You can always enter values yourself.", style = MaterialTheme.typography.bodySmall)
                                if (aiBusy) {
                                    LinearProgressIndicator(Modifier.fillMaxWidth())
                                    Text("Estimating…", style = MaterialTheme.typography.labelMedium)
                                } else if (aiEnabled) Button(onClick = { confirmAI = true }, enabled = note.isNotBlank() && !saving,
                                    modifier = Modifier.fillMaxWidth()) { Text("Estimate with Gemini") }
                                else OutlinedButton(onClick = { setup = true }, modifier = Modifier.fillMaxWidth(), enabled = !saving) { Text("Set up Gemini (optional)") }
                                aiError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                        Text("Nutrition · optional", style = MaterialTheme.typography.titleLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NutrientField(calories, { calories = it; manualChange() }, "Energy", "kcal", ActivityRules::validCalories, !aiBusy && !saving, Modifier.weight(1f))
                            NutrientField(protein, { protein = it; manualChange() }, "Protein", "g", ActivityRules::validMacro, !aiBusy && !saving, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NutrientField(carbs, { carbs = it; manualChange() }, "Carbs", "g", ActivityRules::validMacro, !aiBusy && !saving, Modifier.weight(1f))
                            NutrientField(fat, { fat = it; manualChange() }, "Fat", "g", ActivityRules::validMacro, !aiBusy && !saving, Modifier.weight(1f))
                        }
                        if (source in listOf("GEMINI_ESTIMATE", "EDITED_ESTIMATE")) {
                            Text(if (source == "EDITED_ESTIMATE") "Edited estimate · review values before saving" else "AI estimate · approximate, not measured", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            assumptions?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        } else Text("Leave unknown values blank.", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
                    Column {
                    saveError?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                    Button(onClick = { edited?.let(onSave) }, enabled = !saving && !aiBusy && edited != null && !future,
                        modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp)) {
                        Text(if (saving) "Saving…" else if (entry.id == 0L) "Save activity" else "Save changes")
                    }
                    }
                }
            }
        }
    }
    if (setup) GeminiSetupDialog({ setup = false }, { setup = false; aiEnabled = GeminiNutrition.enabled(c) })
    if (confirmAI) AlertDialog(onDismissRequest = { confirmAI = false }, title = { Text("Send food description to Gemini?") },
        text = { Text("Only the food text below is sent to Google. No date, journal or routine history is shared. API usage may incur charges.\n\n$note") },
        confirmButton = { Button(onClick = {
            confirmAI = false; aiBusy = true; aiError = null
            val description = note
            scope.launch {
                try {
                    val estimate = GeminiNutrition.estimate(c, description)
                    calories = estimate.calories.toString(); protein = estimate.protein.toString()
                    carbs = estimate.carbs.toString(); fat = estimate.fat.toString(); assumptions = estimate.assumptions
                    source = "GEMINI_ESTIMATE"
                } catch (e: CancellationException) { throw e }
                catch (e: IllegalStateException) { aiError = e.message?.take(180) ?: "Estimate unavailable. Enter values manually." }
                catch (_: Exception) { aiError = "No estimate received. Check your connection or enter values manually." }
                finally { aiBusy = false }
            }
        }) { Text("Send & estimate") } }, dismissButton = { TextButton(onClick = { confirmAI = false }) { Text("Cancel") } })
    if (discard) AlertDialog(onDismissRequest = { discard = false }, title = { Text("Discard unsaved changes?") },
        text = { Text(if (aiBusy) "The estimate will not be used or saved." else "Your existing entry, if any, is unchanged.") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Discard") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep editing") } })
}

@Composable
private fun NutrientField(value: String, update: (String) -> Unit, label: String, unit: String, valid: (String) -> Boolean, enabled: Boolean, modifier: Modifier) {
    OutlinedTextField(value, { if (it.length <= 6) update(it) }, label = { Text(label) }, suffix = { Text(unit) },
        singleLine = true, enabled = enabled, isError = !valid(value), modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}
