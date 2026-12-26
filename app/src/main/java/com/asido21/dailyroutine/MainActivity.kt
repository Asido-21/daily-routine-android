package com.asido21.dailyroutine

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { RoutineTheme { RoutineScreen() } }
    }
}

@Composable
private fun RoutineTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) darkColorScheme(
        primary = Color(0xFF9AE1BB), onPrimary = Color(0xFF003822),
        background = Color.Black, surface = Color.Black,
        surfaceContainer = Color(0xFF131A15), surfaceContainerHigh = Color(0xFF202722),
        onSurface = Color(0xFFE4EBE4), onSurfaceVariant = Color(0xFFB9C6BB)
    ) else lightColorScheme(
        primary = Color(0xFF176B4F), onPrimary = Color.White,
        background = Color(0xFFF7F9F6), surface = Color(0xFFF7F9F6),
        surfaceContainer = Color(0xFFE7EEE8), surfaceContainerHigh = Color(0xFFDDE7DD),
        onSurface = Color(0xFF17231B), onSurfaceVariant = Color(0xFF536357)
    )
    MaterialTheme(colorScheme = palette, content = content)
}

private fun formatTime(hour: Int, minute: Int) = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
private fun formatActual(epoch: Long): String =
    Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

@Composable
private fun RoutineScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as RoutineApp
    val dao = app.dao
    val scope = rememberCoroutineScope()
    val tasks by dao.observeTasks().collectAsStateWithLifecycle(initialValue = emptyList())
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val today = ScheduleRules.localDate(now, ZoneId.systemDefault())
    val date = today.toString()
    val completionFlow = remember(date) { dao.observeCompletions(date) }
    val completions by completionFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val byTask = completions.filter { it.date == date }.associateBy { it.taskId }
    var editor by remember { mutableStateOf<DailyTask?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var archive by remember { mutableStateOf<DailyTask?>(null) }
    var exact by remember { mutableStateOf(AlarmScheduler.permitted(context)) }
    var notifications by remember { mutableStateOf(ReminderNotifications.permitted(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbar = remember { SnackbarHostState() }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = ReminderNotifications.permitted(context)
        scope.launch { AlarmScheduler.rescheduleAll(context) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000L)
        }
    }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exact = AlarmScheduler.permitted(context)
                notifications = ReminderNotifications.permitted(context)
                now = System.currentTimeMillis()
                scope.launch { AlarmScheduler.rescheduleAll(context) }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { snackbar.showSnackbar(it); statusMessage = null }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    val time = java.time.LocalTime.now().plusMinutes(2)
                    editor = DailyTask(name = "", hour = time.hour, minute = time.minute)
                },
                text = { Text("Add task") },
                icon = { Text("+", style = MaterialTheme.typography.headlineSmall) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(5.dp))
                Text("Daily Routine", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                val handled = tasks.count { byTask[it.id] != null }
                Text("$handled of ${tasks.size} tasks logged today",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { if (tasks.isEmpty()) 0f else handled.toFloat() / tasks.size },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!exact || !notifications) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Enable reminders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (!notifications) {
                                Text("Allow notifications so reminders appear on time.")
                                OutlinedButton(onClick = {
                                    if (Build.VERSION.SDK_INT >= 33 &&
                                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                                    }
                                }) { Text("Notification settings") }
                            }
                            if (!exact && Build.VERSION.SDK_INT >= 31) {
                                Text("Allow exact alarms for precisely timed reminders.")
                                OutlinedButton(onClick = {
                                    context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        Uri.parse("package:${context.packageName}")))
                                }) { Text("Exact alarm settings") }
                            }
                        }
                    }
                }
            }
            item {
                Text("Today's tasks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            if (tasks.isEmpty()) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(20.dp)) {
                        Text("No tasks yet", style = MaterialTheme.typography.titleMedium)
                        Text("Add a repeating task for any time of day.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            items(tasks, key = { it.id }) { task ->
                val completed = byTask[task.id]
                TaskCard(task, completed, now, today,
                    onEdit = { editor = task },
                    onArchive = { archive = task },
                    onRecord = { skipped ->
                        scope.launch {
                            val stamp = LocalDate.now()
                            val planned = ScheduleRules.plannedAt(stamp, task.hour, task.minute, ZoneId.systemDefault())
                            recordCompletion(context, task, stamp.toString(), planned, skipped)
                            statusMessage = if (skipped) "Task skipped" else "Task logged"
                        }
                    }
                )
            }
            item {
                Text("Daily tasks • 30-minute grace period • Data stays on this device",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    editor?.let { initial ->
        TaskEditor(initial, onDismiss = { editor = null }, onSave = { changed ->
            editor = null
            scope.launch {
                val id = if (changed.id == 0L) dao.add(changed) else {
                    dao.update(changed)
                    ReminderNotifications.cancel(context, changed.id, LocalDate.now().toString())
                    changed.id
                }
                AlarmScheduler.schedule(context, id)
                statusMessage = "Daily task saved"
            }
        })
    }
    archive?.let { task ->
        AlertDialog(
            onDismissRequest = { archive = null },
            title = { Text("Remove daily task?") },
            text = { Text("Future reminders for ${task.name} will stop. Previous completion records will be kept.") },
            confirmButton = {
                TextButton(onClick = {
                    archive = null
                    scope.launch {
                        dao.archive(task.id)
                        AlarmScheduler.schedule(context, task.id)
                        ReminderNotifications.cancel(context, task.id, LocalDate.now().toString())
                        statusMessage = "Task removed"
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { archive = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TaskCard(
    task: DailyTask,
    completion: Completion?,
    now: Long,
    date: LocalDate,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onRecord: (Boolean) -> Unit
) {
    val planned = ScheduleRules.plannedAt(date, task.hour, task.minute, ZoneId.systemDefault())
    val status = if (completion != null) {
        val recorded = when (completion.status) {
            "ON_TIME" -> "Done on time"
            "LATE" -> "Done late"
            "SKIPPED" -> "Skipped"
            else -> "Logged"
        }
        "$recorded • ${formatActual(completion.actualAt)}"
    } else when {
        now < planned -> "Upcoming"
        now <= planned + ScheduleRules.GRACE_MS -> "Due now • within grace period"
        else -> "Overdue"
    }
    val isOverdue = completion == null && now > planned + ScheduleRules.GRACE_MS
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(task.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(status, color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium)
                }
                Text(formatTime(task.hour, task.minute), style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            if (completion == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onRecord(false) }, modifier = Modifier.weight(1f)) { Text("Done") }
                    OutlinedButton(onClick = { onRecord(true) }, modifier = Modifier.weight(1f)) { Text("Skip") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onArchive) { Text("Remove") }
            }
        }
    }
}

@Composable
private fun TaskEditor(initial: DailyTask, onDismiss: () -> Unit, onSave: (DailyTask) -> Unit) {
    val context = LocalContext.current
    var title by remember(initial) { mutableStateOf(initial.name) }
    var hour by remember(initial) { mutableIntStateOf(initial.hour) }
    var minute by remember(initial) { mutableIntStateOf(initial.minute) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New daily task" else "Edit daily task") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(value = title, onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Task name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = {
                    TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                }, modifier = Modifier.fillMaxWidth()) { Text("Time: ${formatTime(hour, minute)}") }
                Text("Repeats daily. Done before or within 30 minutes after the planned time counts as on time.",
                    style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank(), onClick = {
                onSave(initial.copy(name = title.trim(), hour = hour, minute = minute))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
