package com.asido21.dailyroutine

import android.app.TimePickerDialog
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.withTransaction
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class GrowthPage(val label: String) { HOME("Growth"), FOCUS("Focus"), HABITS("Habits"), GOALS("Goals"), JOURNAL("Journal"), PROGRESS("Insights"), MOTIVATION("Motivation") }

@Composable
fun growthState(app: RoutineApp): GrowthBackup {
    val d = app.growthDao
    val timer by remember(d) { d.observeTimer() }.collectAsStateWithLifecycle(null)
    val sessions by remember(d) { d.observeSessions() }.collectAsStateWithLifecycle(emptyList())
    val habits by remember(d) { d.observeHabits() }.collectAsStateWithLifecycle(emptyList())
    val versions by remember(d) { d.observeVersions() }.collectAsStateWithLifecycle(emptyList())
    val habitLogs by remember(d) { d.observeHabitLogs() }.collectAsStateWithLifecycle(emptyList())
    val goals by remember(d) { d.observeGoals() }.collectAsStateWithLifecycle(emptyList())
    val goalLogs by remember(d) { d.observeGoalLogs() }.collectAsStateWithLifecycle(emptyList())
    val journal by remember(d) { d.observeJournal() }.collectAsStateWithLifecycle(emptyList())
    val motivation by remember(d) { d.observeMotivation() }.collectAsStateWithLifecycle(null)
    val recovery by remember(d) { d.observeRecovery() }.collectAsStateWithLifecycle(emptyList())
    return GrowthBackup(timer ?: FocusTimer(), sessions, habits, versions, habitLogs, goals, goalLogs, journal,
        motivation ?: MotivationSettings(), recovery)
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}
@Composable
private fun Heading(title: String, detail: String? = null) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}
@Composable
private fun ProgressLine(value: Long, target: Long) {
    val fraction by animateFloatAsState((value.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1f), label = "progress")
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(8.dp))
}
private fun pretty(value: String) = value.lowercase(Locale.ROOT).replace('_', ' ').replaceFirstChar { it.uppercase() }
private fun duration(ms: Long): String {
    val mins = ms / 60_000
    return if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
}
@Composable
private fun Confirm(title: String, detail: String, close: () -> Unit, action: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text(title) }, text = { Text(detail) },
        confirmButton = { TextButton(onClick = { close(); action() }) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } })
}

@Composable
fun GrowthScreen(page: GrowthPage, onPage: (GrowthPage) -> Unit, data: GrowthBackup, today: LocalDate,
    history: List<Completion>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as RoutineApp
    val scope = rememberCoroutineScope()
    val d = app.growthDao
    BackHandler(page != GrowthPage.HOME) { onPage(GrowthPage.HOME) }
    key(page) {
        Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (page != GrowthPage.HOME) TextButton(onClick = { onPage(GrowthPage.HOME) }) { Text("‹  Growth") }
            when (page) {
                GrowthPage.HOME -> {
                    Heading("Growth", "Build a routine that lasts.")
                    val m = remember(data, history, today) { GrowthRules.motivation(data, history, today) }
                    if (data.motivation.enabled) Panel {
                        Text("Level ${m.level} · ${m.xp} XP", style = MaterialTheme.typography.titleLarge)
                        ProgressLine(m.xp % 100, 100)
                        Text("${m.streak} day activity streak · ${m.activeDays} active days")
                    }
                    Panel {
                        Text(if (data.timer.phase == "IDLE") "Focus for today" else "Focus timer · ${pretty(data.timer.phase)}",
                            style = MaterialTheme.typography.titleLarge)
                        Text(duration(data.sessions.filter { it.localDate == today.toString() }.sumOf { it.focusedMs }) + " studied today")
                        Button(onClick = { onPage(GrowthPage.FOCUS) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (data.timer.phase == "IDLE") "Start a focus session" else "Open timer")
                        }
                    }
                    for (p in GrowthPage.entries.filter { it != GrowthPage.HOME && it != GrowthPage.FOCUS }) {
                        OutlinedCard(onClick = { onPage(p) }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.label, style = MaterialTheme.typography.titleMedium)
                                    Text(when (p) {
                                        GrowthPage.HABITS -> "${GrowthRules.habitsDone(today, data)} completed today"
                                        GrowthPage.GOALS -> "Daily, weekly and monthly targets"
                                        GrowthPage.JOURNAL -> "Private daily reflection"
                                        GrowthPage.PROGRESS -> "Study and habit activity calendar"
                                        else -> "Challenges, records and preferences"
                                    }, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                }
                                Text("›", fontSize = 24.sp)
                            }
                        }
                    }
                }
                GrowthPage.FOCUS -> FocusPage(app, data, today)
                GrowthPage.HABITS -> HabitsPage(app, data, today)
                GrowthPage.GOALS -> GoalsPage(app, data, today, history)
                GrowthPage.JOURNAL -> JournalPage(app, data, today)
                GrowthPage.PROGRESS -> GrowthInsights(data, today)
                GrowthPage.MOTIVATION -> {
                    Heading("Motivation", "Progress, not perfection.")
                    val settings = data.motivation
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("XP, levels and challenges", Modifier.weight(1f))
                            Switch(settings.enabled, { scope.launch { d.saveMotivation(settings.copy(enabled = it)); GrowthAlarms.scheduleNudge(context) } })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Daily check-in notification", Modifier.weight(1f))
                            Switch(settings.nudgeEnabled, { scope.launch { d.saveMotivation(settings.copy(nudgeEnabled = it)); GrowthAlarms.scheduleNudge(context) } }, enabled = settings.enabled)
                        }
                        OutlinedButton(onClick = {
                            TimePickerDialog(context, { _, h, m -> scope.launch {
                                d.saveMotivation(settings.copy(nudgeMinute = h * 60 + m)); GrowthAlarms.scheduleNudge(context)
                            } }, settings.nudgeMinute / 60, settings.nudgeMinute % 60, true).show()
                        }, enabled = settings.enabled && settings.nudgeEnabled) { Text("Check-in time: %02d:%02d".format(settings.nudgeMinute / 60, settings.nudgeMinute % 60)) }
                        Text("Optional, once daily. No alerts on planned rest days.", style = MaterialTheme.typography.bodySmall)
                    }
                    if (settings.enabled) {
                        val m = remember(data, history, today) { GrowthRules.motivation(data, history, today) }
                        Panel {
                            Heading("Level ${m.level}", "${m.xp} total XP · ${100 - m.xp % 100} XP to next level")
                            ProgressLine(m.xp % 100, 100)
                            Text("Activity streak: ${m.streak} days · Best: ${m.best} days")
                            if (m.canRecover) OutlinedButton(onClick = { scope.launch {
                                app.database.withTransaction {
                                    if (GrowthRules.motivation(d.snapshot(), app.dao.allCompletions(), today).canRecover)
                                        d.saveRecovery(RecoveryDay(today.minusDays(1).toString(), System.currentTimeMillis()))
                                }
                            } }) { Text("Recover yesterday’s activity streak") }
                            Text("One recovery per seven days. Recovery preserves the activity streak but earns no XP and never changes your task or prayer history.", style = MaterialTheme.typography.bodySmall)
                        }
                        Panel {
                            Heading("Challenges")
                            Text(if (m.todayActive) "✓ Daily: take one meaningful step" else "Daily: finish a task, habit or study minute")
                            Text("Weekly: ${m.weekDays.coerceAtMost(3)}/3 active days")
                            ProgressLine(m.weekDays.toLong(), 3)
                            Text("Weekly: ${m.weekBlocks.coerceAtMost(3)}/3 completed focus blocks")
                            ProgressLine(m.weekBlocks.toLong(), 3)
                        }
                        Panel {
                            Heading("Personal records")
                            Text("Best study day: ${m.bestFocus} min")
                            Text("Active days: ${m.activeDays}")
                            val minutes = data.sessions.sumOf { it.focusedMs } / 60_000
                            Text(if (minutes >= 60) "✓ First study hour" else "First study hour · ${minutes}/60 min")
                            Text(if (m.activeDays >= 7) "✓ Seven active days" else "Seven active days · ${m.activeDays}/7")
                            Text(if (m.best >= 7) "✓ Seven-day streak" else "Seven-day streak · ${m.best}/7")
                            Text("XP rewards completed tasks, habit targets and focus minutes, capped daily by category. Prayer, meals and private journal entries remain unscored.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FocusPage(app: RoutineApp, data: GrowthBackup, today: LocalDate) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val timer = data.timer
    var busy by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var manual by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<StudySession?>(null) }
    var sessionDay by remember(today) { mutableStateOf(today) }
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer.phase, timer.token, timer.deadlineElapsed) {
        while (timer.phase == "RUNNING") {
            clock = System.currentTimeMillis()
            if (GrowthRules.remaining(timer, clock, SystemClock.elapsedRealtime(), GrowthAlarms.boot(context)) <= 0L) {
                GrowthAlarms.timerAction(context); break
            }
            delay(500)
        }
    }
    val left = GrowthRules.remaining(timer, clock, SystemClock.elapsedRealtime(), GrowthAlarms.boot(context))
    val seconds = (left + 999) / 1000
    fun action(name: String, settings: FocusTimer? = null) {
        if (!busy) {
            busy = true
            scope.launch { try { GrowthAlarms.timerAction(context, name, settings) } finally { busy = false } }
        }
    }
    Heading("Focus", "Set a subject, work in blocks, then rest.")
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            GrowthRules.modes.forEach { mode ->
                FilterChip(selected = timer.mode == mode, onClick = { action("SETTINGS", timer.copy(mode = mode)) },
                    label = { Text(pretty(mode)) }, enabled = timer.phase == "IDLE" && !busy)
            }
        }
        Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
            val total = if (timer.phase == "IDLE") GrowthRules.minutes(timer) * 60_000L else timer.durationMs
            CircularProgressIndicator(progress = { (left.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.size(180.dp), strokeWidth = 8.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%02d:%02d".format(seconds / 60, seconds % 60), fontSize = 42.sp, fontWeight = FontWeight.SemiBold)
                Text(pretty(timer.phase), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(if (timer.subject.isBlank()) "General" else timer.subject, style = MaterialTheme.typography.titleMedium)
        Text("${timer.cycles} completed focus blocks")
        Button(onClick = { action(if (timer.phase == "RUNNING") "PAUSE" else "START") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(when (timer.phase) { "RUNNING" -> "Pause"; "PAUSED" -> "Resume"; else -> "Start ${pretty(timer.mode).lowercase()}" })
        }
        if (timer.phase != "IDLE") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { confirm = "END" }, modifier = Modifier.weight(1f)) { Text("Finish early") }
                OutlinedButton(onClick = { confirm = "DISCARD" }, modifier = Modifier.weight(1f)) { Text("Discard") }
            }
        } else OutlinedButton(onClick = { config = true }, modifier = Modifier.fillMaxWidth()) { Text("Subject & timer settings") }
        Text("After each block, start the next when ready. Timer notifications require notification permission; exact alarms improve timing.", style = MaterialTheme.typography.bodySmall)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Study sessions", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = { manual = true }) { Text("+ Log session") }
    }
    DateChoice("Session date", sessionDay, today.minusYears(10), today, { sessionDay = it })
    val daySessions = data.sessions.filter { it.localDate == sessionDay.toString() }
    if (daySessions.isEmpty()) Text("No sessions logged for this date.")
    daySessions.forEach { s ->
        Panel {
            Text(s.subject, style = MaterialTheme.typography.titleMedium)
            Text("${s.localDate} · ${duration(s.focusedMs)} · ${pretty(s.status)}")
            TextButton(onClick = { deleting = s }) { Text("Remove") }
        }
    }
    if (config) {
        var subject by remember { mutableStateOf(timer.subject) }
        var focus by remember { mutableStateOf(timer.focusMinutes.toString()) }
        var short by remember { mutableStateOf(timer.shortMinutes.toString()) }
        var long by remember { mutableStateOf(timer.longMinutes.toString()) }
        var every by remember { mutableStateOf(timer.longEvery.toString()) }
        val valid = (focus.toIntOrNull() ?: 0) in 1..180 && (short.toIntOrNull() ?: 0) in 1..60 && (long.toIntOrNull() ?: 0) in 1..90 && (every.toIntOrNull() ?: 0) in 1..12
        AlertDialog(onDismissRequest = { config = false }, title = { Text("Timer settings") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(subject, { subject = it.take(80) }, label = { Text("Subject") }, singleLine = true)
                NumberField(focus, { focus = it }, "Focus minutes (1–180)")
                NumberField(short, { short = it }, "Short break (1–60)")
                NumberField(long, { long = it }, "Long break (1–90)")
                NumberField(every, { every = it }, "Long break after blocks (1–12)")
            }
        }, confirmButton = { TextButton(enabled = valid, onClick = {
            config = false; action("SETTINGS", timer.copy(subject = subject.trim(), focusMinutes = focus.toInt(),
                shortMinutes = short.toInt(), longMinutes = long.toInt(), longEvery = every.toInt()))
        }) { Text("Save") } }, dismissButton = { TextButton(onClick = { config = false }) { Text("Cancel") } })
    }
    confirm?.let { kind -> Confirm(if (kind == "END") "Finish this block?" else "Discard this block?",
        if (kind == "END") "Focused time so far will be saved. Breaks are not logged." else "This block will not be saved.",
        { confirm = null }, { action(kind) }) }
    deleting?.let { s -> Confirm("Remove study session?", "This also updates goals and activity progress.", { deleting = null }, {
        scope.launch { app.growthDao.deleteSession(s.id); RoutineWidgets.refresh(context) }
    }) }
    if (manual) {
        var subject by remember { mutableStateOf(timer.subject) }
        var mins by remember { mutableStateOf("") }
        var date by remember { mutableStateOf(today) }
        AlertDialog(onDismissRequest = { manual = false }, title = { Text("Log completed study") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(subject, { subject = it.take(80) }, label = { Text("Subject") })
                NumberField(mins, { mins = it }, "Minutes (1–720)")
                DateChoice("Date", date, today.minusYears(10), today, { date = it })
            }
        }, confirmButton = { TextButton(enabled = (mins.toIntOrNull() ?: 0) in 1..720, onClick = {
            val zone = ZoneId.systemDefault()
            val end = if (date == today) System.currentTimeMillis() else date.atTime(23, 59).atZone(zone).toInstant().toEpochMilli()
            val ms = mins.toLong() * 60_000
            val row = StudySession(UUID.randomUUID().toString(), subject.trim().ifBlank { "General" }, end - ms, end, ms, "MANUAL", date.toString(), zone.id)
            manual = false; sessionDay = date; scope.launch { app.growthDao.saveSession(row); RoutineWidgets.refresh(context) }
        }) { Text("Log") } }, dismissButton = { TextButton(onClick = { manual = false }) { Text("Cancel") } })
    }
}

@Composable
private fun NumberField(value: String, update: (String) -> Unit, label: String) {
    OutlinedTextField(value, { if (it.length <= 6 && it.all(Char::isDigit)) update(it) }, label = { Text(label) },
        singleLine = true, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
}

@Composable
private fun HabitsPage(app: RoutineApp, data: GrowthBackup, today: LocalDate) {
    val scope = rememberCoroutineScope()
    val d = app.growthDao
    var date by remember(today) { mutableStateOf(today) }
    var editor by remember { mutableStateOf<Habit?>(null) }
    var editOpen by remember { mutableStateOf(false) }
    var archive by remember { mutableStateOf<Habit?>(null) }
    var amount by remember { mutableStateOf<Habit?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun write(h: Habit, delta: Int? = null, absolute: Int? = null) {
        if (busy) return
        busy = true
        val day = date
        scope.launch {
            try {
                app.database.withTransaction {
                    val value = (absolute ?: (GrowthRules.habitValue(h.id, day, d.habitLogs()) + (delta ?: 0))).coerceIn(0, 100000)
                    if (value == 0) d.deleteHabitLog(h.id, day.toString())
                    else d.saveHabitLog(HabitLog(h.id, day.toString(), value, System.currentTimeMillis()))
                }
                RoutineWidgets.refresh(app)
            } finally { busy = false }
        }
    }
    Heading("Habits", "Small repeatable actions, on your own schedule.")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DateChoice("Date", date, today.minusYears(10), today, { date = it }, Modifier.weight(1f))
        Button(onClick = { editor = null; editOpen = true }) { Text("+ Habit") }
    }
    val due = data.habits.mapNotNull { h -> GrowthRules.habitVersion(h, date, data.versions)?.let { h to it } }
    if (due.isEmpty()) Text("No habits scheduled for this date.")
    due.forEach { (h, v) ->
        val value = GrowthRules.habitValue(h.id, date, data.habitLogs)
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(h.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (value >= v.target) Text("✓ Complete", color = MaterialTheme.colorScheme.primary)
            }
            Text("$value / ${v.target} ${v.unit}")
            ProgressLine(value.toLong(), v.target.toLong())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { write(h, -1) }, enabled = value > 0 && !busy) { Text("−1") }
                Button(onClick = { write(h, 1) }, enabled = !busy) { Text("+1") }
                TextButton(onClick = { amount = h }, enabled = !busy) { Text("Set amount") }
            }
            if (date == today && h.archivedDate == null) Row {
                TextButton(onClick = { editor = h; editOpen = true }) { Text("Edit target") }
                TextButton(onClick = { archive = h }) { Text("Archive") }
            }
        }
    }
    if (date == today) {
        val other = data.habits.filter { it.archivedDate == null && due.none { (h, _) -> h.id == it.id } }
        if (other.isNotEmpty()) {
            Text("Not scheduled today", style = MaterialTheme.typography.titleMedium)
            other.forEach { h -> Panel {
                Text(h.name)
                Row {
                    TextButton(onClick = { editor = h; editOpen = true }) { Text("Edit target") }
                    TextButton(onClick = { archive = h }) { Text("Archive") }
                }
            } }
        }
    }
    amount?.let { h ->
        var value by remember { mutableStateOf(GrowthRules.habitValue(h.id, date, data.habitLogs).toString()) }
        AlertDialog(onDismissRequest = { amount = null }, title = { Text(h.name) },
            text = { NumberField(value, { value = it }, "Amount (0–100,000)") },
            confirmButton = { TextButton(enabled = (value.toIntOrNull() ?: -1) in 0..100000, onClick = { write(h, absolute = value.toInt()); amount = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { amount = null }) { Text("Cancel") } })
    }
    if (editOpen) {
        val existing = editor
        val version = data.versions.filter { it.habitId == existing?.id }.maxByOrNull { it.effectiveFrom }
        var name by remember { mutableStateOf(existing?.name.orEmpty()) }
        var target by remember { mutableStateOf((version?.target ?: 1).toString()) }
        var unit by remember { mutableStateOf(version?.unit ?: "times") }
        var mask by remember { mutableIntStateOf(version?.dayMask ?: 127) }
        AlertDialog(onDismissRequest = { editOpen = false }, title = { Text(if (existing == null) "New habit" else "Edit habit target") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Habit name") }, enabled = existing == null)
                NumberField(target, { target = it }, "Daily target (1–100,000)")
                OutlinedTextField(unit, { unit = it.take(24) }, label = { Text("Unit (e.g. pages, times)") })
                Text("Repeat on")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("M", "T", "W", "Th", "F", "Sa", "Su").forEachIndexed { i, label ->
                        FilterChip(mask and (1 shl i) != 0, { mask = mask xor (1 shl i) }, label = { Text(label) })
                    }
                }
                if (existing != null) Text("Changes apply from tomorrow, preserving earlier progress.", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { TextButton(enabled = name.isNotBlank() && unit.isNotBlank() && (target.toIntOrNull() ?: 0) in 1..100000 && mask != 0, onClick = {
            editOpen = false
            scope.launch {
                app.database.withTransaction {
                    val id = existing?.id ?: d.addHabit(Habit(name = name.trim(), createdDate = today.toString()))
                    d.saveVersion(HabitVersion(id, (if (existing == null) today else today.plusDays(1)).toString(), target.toInt(), unit.trim(), mask))
                }
                RoutineWidgets.refresh(app)
            }
        }) { Text("Save") } }, dismissButton = { TextButton(onClick = { editOpen = false }) { Text("Cancel") } })
    }
    archive?.let { h -> Confirm("Archive ${h.name}?", "It stops being scheduled tomorrow. Your past logs remain.", { archive = null }, {
        scope.launch { d.saveHabit(h.copy(archivedDate = today.plusDays(1).toString())); RoutineWidgets.refresh(app) }
    }) }
}

@Composable
private fun GoalsPage(app: RoutineApp, data: GrowthBackup, today: LocalDate, history: List<Completion>) {
    val scope = rememberCoroutineScope()
    val d = app.growthDao
    var date by remember(today) { mutableStateOf(today) }
    var add by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf<GrowthGoal?>(null) }
    var archive by remember { mutableStateOf<GrowthGoal?>(null) }
    Heading("Goals", "A clear target for each day, week or month.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        DateChoice("Through", date, today.minusYears(10), today, { date = it }, Modifier.weight(1f))
        Button(onClick = { add = true }) { Text("+ Goal") }
    }
    val goals = data.goals.filter { it.createdDate <= date.toString() && (it.archivedDate == null || it.archivedDate > date.toString()) }
    if (goals.isEmpty()) Text("Create a goal to track progress automatically or manually.")
    goals.forEach { g ->
        val value = GrowthRules.goalProgress(g, date, data, history)
        Panel {
            Text(g.name, style = MaterialTheme.typography.titleMedium)
            Text("${pretty(g.period)} · ${pretty(g.kind)} · since ${GrowthRules.periodStart(date, g.period)}")
            Text("$value / ${g.target} ${g.unit}" + if (value >= g.target) " · ✓ Reached" else "")
            ProgressLine(value, g.target.toLong())
            Row {
                if (g.kind == "MANUAL") TextButton(onClick = { manual = g }) { Text("Log amount") }
                if (date == today && g.archivedDate == null) TextButton(onClick = { archive = g }) { Text("Archive") }
            }
        }
    }
    if (add) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var period by remember { mutableStateOf("WEEKLY") }
        var kind by remember { mutableStateOf("FOCUS_MINUTES") }
        var unit by remember { mutableStateOf("items") }
        AlertDialog(onDismissRequest = { add = false }, title = { Text("New goal") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Goal name") })
                Text("Period")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GrowthRules.periods.forEach { p -> FilterChip(period == p, { period = p }, label = { Text(pretty(p)) }) }
                }
                Text("Measure")
                GrowthRules.kinds.forEach { k -> Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(kind == k, onClick = { kind = k }); Text(pretty(k), Modifier.clickable { kind = k })
                } }
                NumberField(target, { target = it }, "Target (1–100,000)")
                if (kind == "MANUAL") OutlinedTextField(unit, { unit = it.take(24) }, label = { Text("Unit") })
                Text("Progress starts today, including today’s existing records.", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { TextButton(enabled = name.isNotBlank() && (target.toIntOrNull() ?: 0) in 1..100000 && (kind != "MANUAL" || unit.isNotBlank()),
            onClick = {
                val g = GrowthGoal(name = name.trim(), period = period, kind = kind, target = target.toInt(), unit = when (kind) {
                    "FOCUS_MINUTES" -> "min"; "TASKS_DONE" -> "tasks"; "HABITS_DONE" -> "habits"; else -> unit.trim()
                }, createdDate = today.toString())
                add = false; scope.launch { d.addGoal(g) }
            }) { Text("Create") } }, dismissButton = { TextButton(onClick = { add = false }) { Text("Cancel") } })
    }
    manual?.let { g ->
        var value by remember { mutableStateOf((data.goalLogs.firstOrNull { it.goalId == g.id && it.date == date.toString() }?.value ?: 0).toString()) }
        AlertDialog(onDismissRequest = { manual = null }, title = { Text("Log for $date") }, text = { NumberField(value, { value = it }, "Amount for this day") },
            confirmButton = { TextButton(enabled = (value.toIntOrNull() ?: -1) in 0..100000, onClick = {
                val day = date.toString(); val amount = value.toInt(); manual = null
                scope.launch { if (amount == 0) d.deleteGoalLog(g.id, day) else d.saveGoalLog(GoalLog(g.id, day, amount)) }
            }) { Text("Save") } }, dismissButton = { TextButton(onClick = { manual = null }) { Text("Cancel") } })
    }
    archive?.let { g -> Confirm("Archive ${g.name}?", "This goal will stop tomorrow. Past progress remains available.", { archive = null }, {
        scope.launch { d.saveGoal(g.copy(archivedDate = today.plusDays(1).toString())) }
    }) }
}

@Composable
private fun JournalPage(app: RoutineApp, data: GrowthBackup, today: LocalDate) {
    val scope = rememberCoroutineScope()
    var dateText by rememberSaveable { mutableStateOf(today.toString()) }
    val date = LocalDate.parse(dateText)
    val entry = data.journal.firstOrNull { it.date == date.toString() }
    var note by rememberSaveable(date, entry) { mutableStateOf(entry?.note.orEmpty()) }
    var win by rememberSaveable(date, entry) { mutableStateOf(entry?.win.orEmpty()) }
    var tomorrow by rememberSaveable(date, entry) { mutableStateOf(entry?.tomorrow.orEmpty()) }
    val changed = note != entry?.note.orEmpty() || win != entry?.win.orEmpty() || tomorrow != entry?.tomorrow.orEmpty()
    var delete by remember { mutableStateOf(false) }
    var nextDate by remember { mutableStateOf<LocalDate?>(null) }
    var saved by remember(date) { mutableStateOf(false) }
    // Draft survives switching tabs or returning to the hub. Only saved text enters backups.
    Heading("Journal", "Only on this device. Included in plaintext backups.")
    DateChoice("Date", date, today.minusYears(10), today, { if (changed) nextDate = it else dateText = it.toString() })
    if (changed) Text("Unsaved draft · Save to keep in your journal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    OutlinedTextField(note, { note = it.take(10000); saved = false }, modifier = Modifier.fillMaxWidth(),
        label = { Text("How was today?") }, minLines = 5)
    OutlinedTextField(win, { win = it.take(2000); saved = false }, modifier = Modifier.fillMaxWidth(),
        label = { Text("One thing that went well") }, minLines = 2)
    OutlinedTextField(tomorrow, { tomorrow = it.take(2000); saved = false }, modifier = Modifier.fillMaxWidth(),
        label = { Text("One thing to try tomorrow") }, minLines = 2)
    Button(onClick = { val row = JournalEntry(date.toString(), note, win, tomorrow, System.currentTimeMillis());
        scope.launch { app.growthDao.saveJournal(row); saved = true } }, enabled = changed && (note.isNotBlank() || win.isNotBlank() || tomorrow.isNotBlank()),
        modifier = Modifier.fillMaxWidth()) { Text(if (saved && !changed) "Saved" else "Save reflection") }
    if (entry != null) TextButton(onClick = { delete = true }) { Text("Delete reflection") }
    if (data.journal.isNotEmpty()) {
        Text("Previous dates", style = MaterialTheme.typography.titleMedium)
        data.journal.take(20).forEach { j -> TextButton(onClick = { val target = LocalDate.parse(j.date); if (changed) nextDate = target else dateText = target.toString() }) { Text(j.date) } }
    }
    if (delete) Confirm("Delete reflection?", "This permanently removes the selected day's entry.", { delete = false }, {
        val day = date.toString(); scope.launch { app.growthDao.deleteJournal(day) }; note = ""; win = ""; tomorrow = ""
    })
    nextDate?.let { target -> Confirm("Discard unsaved changes?", "Your saved reflection will stay unchanged.", { nextDate = null }, { dateText = target.toString() }) }
}

@Composable
private fun GrowthInsights(data: GrowthBackup, today: LocalDate) {
    var study by remember { mutableStateOf(true) }
    var selected by remember(today) { mutableStateOf(today) }
    var end by remember(today) { mutableStateOf(today) }
    Heading("Activity insights", "Tap a day to see the records behind it.")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(study, { study = true }, label = { Text("Study") })
        FilterChip(!study, { study = false }, label = { Text("Habits") })
    }
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { end = end.minusWeeks(13); selected = end }) { Text("‹ Older") }
            Text("${end.minusDays(90)} – $end", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { end = minOf(today, end.plusWeeks(13)); selected = end }, enabled = end < today) { Text("Newer ›") }
        }
        val start = end.minusDays(90).with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeks = ((java.time.temporal.ChronoUnit.DAYS.between(start, end) / 7) + 1).toInt()
        val earliest = if (study) data.sessions.minOfOrNull { it.localDate } else data.habits.minOfOrNull { it.createdDate }
        val gridScroll = rememberScrollState()
        LaunchedEffect(end, gridScroll.maxValue) { if (gridScroll.maxValue != Int.MAX_VALUE) gridScroll.scrollTo(gridScroll.maxValue) }
        Row(Modifier.horizontalScroll(gridScroll), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { label ->
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Text(label, style = MaterialTheme.typography.labelSmall) }
                }
            }
            repeat(weeks) { week ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(7) { weekday ->
                        val day = start.plusDays(week * 7L + weekday)
                        val recorded = earliest != null && day.toString() >= earliest && day <= end
                        val minutes = data.sessions.filter { it.localDate == day.toString() }.sumOf { it.focusedMs } / 60_000
                        val due = if (study) 0 else data.habits.count { GrowthRules.habitVersion(it, day, data.versions) != null }
                        val ratio = if (study) (minutes / 90f).coerceIn(0f, 1f)
                            else if (due == 0) 0f else GrowthRules.habitsDone(day, data).toFloat() / due
                        val tracked = recorded && (study || due > 0)
                        val color = if (!tracked) MaterialTheme.colorScheme.surfaceContainerHigh
                            else MaterialTheme.colorScheme.primary.copy(alpha = if (ratio == 0f) .12f else .25f + .75f * ratio)
                        Box(Modifier.size(48.dp).background(color, RoundedCornerShape(5.dp)).semantics {
                            contentDescription = if (!tracked) "$day, not tracked" else if (study) "$day, $minutes study minutes" else "$day, ${GrowthRules.habitsDone(day, data)} of $due habits complete"
                            stateDescription = if (selected == day) "Selected" else "Not selected"
                        }
                            .then(if (day <= end) Modifier.clickable {
                                selected = day
                            } else Modifier), contentAlignment = Alignment.Center) {
                            if (selected == day) Text("•", color = if (ratio > .5f) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        Text(if (study) "Light → dark: 0–90+ study minutes" else "Light → dark: 0–100% scheduled habits complete", style = MaterialTheme.typography.bodySmall)
        Text("Grey: no tracking or no habit scheduled.", style = MaterialTheme.typography.bodySmall)
    }
    Panel {
        Heading(selected.format(DateTimeFormatter.ofPattern("EEEE, d MMM yyyy")))
        if (study) {
            val sessions = data.sessions.filter { it.localDate == selected.toString() }
            Text("${duration(sessions.sumOf { it.focusedMs })} · ${sessions.size} sessions")
            sessions.groupBy { it.subject }.toList().sortedByDescending { (_, s) -> s.sumOf { it.focusedMs } }.forEach { (name, rows) ->
                Text("$name · ${duration(rows.sumOf { it.focusedMs })}")
            }
        } else {
            val due = data.habits.mapNotNull { h -> GrowthRules.habitVersion(h, selected, data.versions)?.let { h to it } }
            Text("${GrowthRules.habitsDone(selected, data)} / ${due.size} complete")
            due.forEach { (h, v) -> Text("${h.name} · ${GrowthRules.habitValue(h.id, selected, data.habitLogs)}/${v.target} ${v.unit}") }
        }
    }
    if (study) Panel {
        Heading("By subject · last 30 days")
        val rows = data.sessions.filter { it.localDate >= today.minusDays(29).toString() && it.localDate <= today.toString() }
        if (rows.isEmpty()) Text("No sessions logged yet.")
        rows.groupBy { it.subject }.toList().sortedByDescending { (_, s) -> s.sumOf { it.focusedMs } }.forEach { (name, sessions) ->
            Text("$name · ${duration(sessions.sumOf { it.focusedMs })}")
        }
    }
}
