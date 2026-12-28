package com.asido21.dailyroutine

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.room.withTransaction
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ThemeMode(val label: String, val detail: String) {
    SYSTEM("Follow device", "Automatically match Android's theme"),
    LIGHT("Light", "Clean, neutral surface"),
    AMOLED("AMOLED dark", "True black background")
}

private enum class Screen { TODAY, LOG, GROWTH, HISTORY, ROUTINES, SETTINGS }

class MainActivity : ComponentActivity() {
    private var reasonTarget by mutableStateOf<Pair<Long, String>?>(null)
    private var growthTarget by mutableStateOf<String?>(null)
    private var conflictTarget by mutableStateOf<ConflictRequest?>(null)

    private fun readReasonTarget(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "routine") return
        if (uri.host == "growth" || uri.host == "today") { growthTarget = if (uri.host == "today") "today" else uri.pathSegments.firstOrNull() ?: "home"; return }
        if (uri.host !in listOf("reason", "conflict")) return
        val parts = uri.pathSegments
        val id = parts.getOrNull(0)?.toLongOrNull() ?: return
        val date = parts.getOrNull(1) ?: return
        if (uri.host == "reason") reasonTarget = id to date
        else conflictTarget = ConflictRequest(id, date)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readReasonTarget(intent)
        val preferences = getSharedPreferences("routine_ui", MODE_PRIVATE)
        setContent {
            var themeMode by remember {
                mutableStateOf(runCatching {
                    ThemeMode.valueOf(preferences.getString("theme", ThemeMode.SYSTEM.name)!!)
                }.getOrDefault(ThemeMode.SYSTEM))
            }
            val dark = themeMode == ThemeMode.AMOLED ||
                (themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme())
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            RoutineTheme(dark) {
                RoutineScreen(
                    themeMode = themeMode,
                    onThemeChange = {
                        themeMode = it
                        preferences.edit().putString("theme", it.name).apply()
                    },
                    reasonTarget = reasonTarget,
                    onReasonTargetHandled = { reasonTarget = null },
                    conflictTarget = conflictTarget,
                    onConflictTargetHandled = { conflictTarget = null }, growthTarget = growthTarget, onGrowthTargetHandled = { growthTarget = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readReasonTarget(intent)
    }
}

@Composable
private fun RoutineTheme(dark: Boolean, content: @Composable () -> Unit) {
    val palette = if (dark) darkColorScheme(
        primary = Color(0xFFA7E6BD), onPrimary = Color(0xFF073B25),
        primaryContainer = Color(0xFF122D20), onPrimaryContainer = Color(0xFFB7E8C7),
        secondary = Color(0xFFE3BE7D), secondaryContainer = Color(0xFF352B1B),
        onSecondaryContainer = Color(0xFFF5D49A),
        background = Color.Black, surface = Color.Black,
        surfaceContainer = Color(0xFF121613), surfaceContainerHigh = Color(0xFF1C221E),
        onSurface = Color(0xFFE8EDE9), onSurfaceVariant = Color(0xFFA3B0A7),
        outlineVariant = Color(0xFF303C34)
    ) else lightColorScheme(
        primary = Color(0xFF21694A), onPrimary = Color.White,
        primaryContainer = Color(0xFFD5EFDE), onPrimaryContainer = Color(0xFF113C28),
        secondary = Color(0xFF815612), secondaryContainer = Color(0xFFFFE6BA),
        onSecondaryContainer = Color(0xFF5A3A09),
        background = Color(0xFFF7F8F5), surface = Color(0xFFF7F8F5),
        surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFE8EDE8),
        onSurface = Color(0xFF17231B), onSurfaceVariant = Color(0xFF536357),
        outlineVariant = Color(0xFFD5E0D7)
    )
    MaterialTheme(colorScheme = palette, content = content)
}

private fun formatTime(hour: Int, minute: Int) = String.format(Locale.ROOT, "%02d:%02d", hour, minute)
private fun formatActual(epoch: Long): String =
    Instant.ofEpochMilli(epoch).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

private fun remaining(ms: Long): String {
    val minutes = (maxOf(ms, 0) + 59_999L) / 60_000L
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}

@Composable
private fun RoutineScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    reasonTarget: Pair<Long, String>?,
    onReasonTargetHandled: () -> Unit,
    conflictTarget: ConflictRequest?,
    onConflictTargetHandled: () -> Unit,
    growthTarget: String?, onGrowthTargetHandled: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as RoutineApp
    val dao = app.dao
    val activityDao = app.activityDao
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val allTasks by dao.observeAllTasks().collectAsStateWithLifecycle(initialValue = emptyList())
    val history by dao.observeHistory().collectAsStateWithLifecycle(initialValue = emptyList())
    val postponements by dao.observePostponements().collectAsStateWithLifecycle(initialValue = emptyList())
    val schedules by dao.observeSchedules().collectAsStateWithLifecycle(initialValue = emptyList())
    val restDays by dao.observeRestDays().collectAsStateWithLifecycle(initialValue = emptyList())
    val restSet = remember(restDays) { restDays.map { it.date }.toSet() }
    val storedPrayer by dao.observePrayerSettings().collectAsStateWithLifecycle(initialValue = null)
    val prayerSettings = storedPrayer ?: PrayerSettings()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val zone = ZoneId.systemDefault()
    val today = ScheduleRules.localDate(now, zone)
    val date = today.toString()
    val todayActivityFlow = remember(date) { activityDao.observeDate(date) }
    val loadedTodayActivities by todayActivityFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val todayActivities = loadedTodayActivities.filter { it.localDate == date }
    val byTask = history.filter { it.date == date }.associateBy { it.taskId }
    val todayPostponements = postponements.filter { it.date == date }.associateBy { it.taskId }
    val tasks = StreakRules.eligibleTasks(allTasks, history, today, schedules, restSet)
        .filter { it.active || byTask.containsKey(it.id) }
        .sortedWith(compareBy<DailyTask> { CalendarRules.effectivePlan(it, today, zone, todayPostponements[it.id]) }
            .thenByDescending { RoutinePlanner.scheduleAt(it, today, schedules).priority })
    val prayerPlan = remember(prayerSettings, today, zone) {
        if (prayerSettings.mode == "OFF") null else PrayerTimetable.calculate(prayerSettings, today, zone)
    }
    val streak = remember(allTasks, history, postponements, today, now, zone, schedules, restSet) {
        StreakRules.summarize(allTasks, history, today, now, zone, postponements, schedules, restSet)
    }
    val progress = streak.days.last()
    val pendingReasons = history.filter { it.reasonPending }
    var screen by remember { mutableStateOf(Screen.TODAY) }
    var growthPage by remember { mutableStateOf(GrowthPage.HOME) }
    val growth = growthState(app)
    val growthHolder = rememberSaveableStateHolder()
    LaunchedEffect(growthTarget) {
        if (growthTarget != null) {
            screen = if (growthTarget == "today") Screen.TODAY else Screen.GROWTH
            growthPage = if (growthTarget == "focus") GrowthPage.FOCUS else GrowthPage.HOME
            onGrowthTargetHandled()
        }
    }
    LaunchedEffect(history, todayActivities, schedules, allTasks, restDays, date) { RoutineWidgets.refresh(context) }
    BackHandler(screen == Screen.LOG) { screen = Screen.TODAY }
    var showAllHistory by remember { mutableStateOf(false) }
    var showAnalytics by remember { mutableStateOf(false) }
    var showPrayerSettings by remember { mutableStateOf(false) }
    var correction by remember { mutableStateOf<Completion?>(null) }
    var planningRest by remember { mutableStateOf(false) }
    var removeRest by remember { mutableStateOf<RestDay?>(null) }
    var clearRest by remember { mutableStateOf(false) }
    var busyTransfer by remember { mutableStateOf(false) }
    var restorePreview by remember { mutableStateOf<RoutineBackup?>(null) }
    BackHandler(enabled = showAllHistory && screen == Screen.HISTORY || showAnalytics && screen == Screen.HISTORY ||
        showPrayerSettings && screen == Screen.SETTINGS) {
        showAllHistory = false; showAnalytics = false; showPrayerSettings = false
    }
    var calendarEnabled by remember { mutableStateOf(CalendarAccess.enabled(context)) }
    var calendarGranted by remember { mutableStateOf(CalendarAccess.hasPermission(context)) }
    var calendarRead by remember { mutableStateOf(CalendarRead()) }
    var conflictDialog by remember { mutableStateOf<ConflictRequest?>(null) }
    val conflictEvents = if (calendarEnabled) calendarRead.events else emptyList()
    val conflicts = remember(tasks, todayPostponements, conflictEvents, today, byTask, zone) {
        tasks.filter { byTask[it.id] == null }.associate { task ->
            task.id to CalendarRules.conflicts(CalendarRules.effectivePlan(task, today, zone, todayPostponements[task.id]), conflictEvents)
        }.filterValues { it.isNotEmpty() }
    }
    var editor by remember { mutableStateOf<DailyTask?>(null) }
    var archive by remember { mutableStateOf<DailyTask?>(null) }
    var reasonEditor by remember { mutableStateOf<Completion?>(null) }
    var activityEditor by remember { mutableStateOf<ActivityEntry?>(null) }
    var activityDelete by remember { mutableStateOf<ActivityEntry?>(null) }
    val savingKinds = remember { mutableStateListOf<LogKind>() }
    val lastQuickTap = remember { mutableMapOf<LogKind, Long>() }
    var didAutoPrompt by remember { mutableStateOf(false) }
    val savingTasks = remember { mutableStateListOf<Long>() }
    var exact by remember { mutableStateOf(AlarmScheduler.permitted(context)) }
    var notifications by remember { mutableStateOf(ReminderNotifications.permitted(context)) }
    var graceWarning by remember { mutableStateOf(ReminderPreferences.graceWarning(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbar = remember { SnackbarHostState() }
    fun transferExport(uri: Uri?, json: Boolean) {
        if (uri == null) return
        scope.launch {
            busyTransfer = true
            val result = try {
                DataTransfer.export(context, uri, json)
                "Export saved"
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { "Could not write export. Try a different file location." }
            finally { busyTransfer = false }
            snackbar.showSnackbar(result)
        }
    }
    val csvExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { transferExport(it, false) }
    val jsonExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { transferExport(it, true) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busyTransfer = true
            val error = try { restorePreview = DataTransfer.read(context, uri); null }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { "Backup not accepted: ${e.message?.take(100) ?: "invalid file"}" }
            finally { busyTransfer = false }
            if (error != null) snackbar.showSnackbar(error)
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifications = ReminderNotifications.permitted(context)
        scope.launch { AlarmScheduler.rescheduleAll(context) }
    }

    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        calendarGranted = granted
        CalendarAccess.setEnabled(context, granted)
        calendarEnabled = granted
        if (!granted) scope.launch { snackbar.showSnackbar("Calendar access not granted. Normal reminders still work.") }
    }
    fun toggleCalendar(enabled: Boolean) {
        if (enabled && !CalendarAccess.hasPermission(context)) {
            calendarPermission.launch(Manifest.permission.READ_CALENDAR)
        } else {
            CalendarAccess.setEnabled(context, enabled)
            calendarGranted = CalendarAccess.hasPermission(context)
            calendarEnabled = CalendarAccess.enabled(context)
        }
    }

    fun notificationSettings() {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
    }

    fun exactSettings() {
        if (Build.VERSION.SDK_INT >= 31) {
            context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}")))
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000L)
        }
    }
    LaunchedEffect(calendarEnabled, today, zone, lifecycle) {
        if (!calendarEnabled) {
            calendarRead = CalendarRead()
        } else {
            calendarRead = CalendarRead()
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    calendarRead = CalendarAccess.day(context, today, zone)
                    delay(30_000L)
                }
            }
        }
    }
    LaunchedEffect(conflictDialog, tasks, byTask, date) {
        val target = conflictDialog
        if (target != null && (target.date != date || byTask[target.taskId] != null ||
                tasks.none { it.id == target.taskId })) conflictDialog = null
    }
    LaunchedEffect(conflictTarget, tasks, byTask, date, reasonEditor, activityEditor, activityDelete, editor, archive) {
        val target = conflictTarget
        if (target != null && reasonEditor == null && activityEditor == null && activityDelete == null && editor == null && archive == null) {
            if (target.date != date || byTask[target.taskId] != null) {
                onConflictTargetHandled()
                snackbar.showSnackbar("This task is no longer pending today.")
            } else if (tasks.any { it.id == target.taskId }) {
                screen = Screen.TODAY
                conflictDialog = target
                onConflictTargetHandled()
            } else {
                val fresh = dao.task(target.taskId)
                val version = fresh?.let { RoutinePlanner.scheduleAt(it, today, dao.schedulesFor(it.id)) }
                if (fresh == null || !fresh.active || version == null || !RoutinePlanner.occurs(fresh, today, version, dao.isRestDay(date))) {
                    onConflictTargetHandled()
                    snackbar.showSnackbar("Task is no longer scheduled today.")
                }
            }
        }
    }
    LaunchedEffect(history, reasonTarget, reasonEditor, activityEditor, activityDelete, editor, archive, conflictDialog, conflictTarget,
        correction, planningRest, removeRest, clearRest, busyTransfer, restorePreview) {
        if (correction == null && !planningRest && removeRest == null && !clearRest && !busyTransfer && restorePreview == null && reasonEditor == null && activityEditor == null && activityDelete == null && editor == null && archive == null && conflictDialog == null && conflictTarget == null) {
            val target = reasonTarget
            val requested = if (target == null) null else history.find {
                it.taskId == target.first && it.date == target.second && it.status != "ON_TIME"
            }
            if (requested != null) {
                reasonEditor = requested
                didAutoPrompt = true
                onReasonTargetHandled()
            } else if (!didAutoPrompt && pendingReasons.isNotEmpty() && target == null) {
                reasonEditor = pendingReasons.first()
                didAutoPrompt = true
            }
        }
    }
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exact = AlarmScheduler.permitted(context)
                notifications = ReminderNotifications.permitted(context)
                calendarGranted = CalendarAccess.hasPermission(context)
                calendarEnabled = CalendarAccess.enabled(context)
                now = System.currentTimeMillis()
                scope.launch { AlarmScheduler.rescheduleAll(context) }
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    fun record(task: DailyTask, skipped: Boolean, presetReason: String? = null) {
        if (savingTasks.contains(task.id)) return
        savingTasks.add(task.id)
        scope.launch {
            try {
                val stamp = LocalDate.now()
                val latest = dao.task(task.id) ?: return@launch
                val planVersion = RoutinePlanner.scheduleAt(latest, stamp, dao.schedulesFor(task.id))
                val planned = RoutinePlanner.plan(latest, stamp, ZoneId.systemDefault(), planVersion,
                    dao.postponement(task.id, stamp.toString()))
                val saved = recordCompletion(context, task, stamp.toString(), planned, skipped)
                if (saved != null) {
                    if (saved.reasonPending) {
                        didAutoPrompt = true
                        reasonEditor = if (presetReason != null) saved.copy(reason = presetReason) else saved
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        snackbar.showSnackbar("Task completed on time")
                    }
                } else snackbar.showSnackbar("Task already logged or schedule changed. Refresh and try again.")
            } finally {
                savingTasks.remove(task.id)
            }
        }
    }

    suspend fun prayerDuplicate(entry: ActivityEntry): Boolean {
        val kind = LogKind.fromStored(entry.kind)?.takeIf { it.isPrayer } ?: return false
        val day = LocalDate.parse(entry.localDate)
        val entries = activityDao.entriesOfKinds(entry.localDate, PrayerRules.allKinds.map { it.name })
        return entries.any { it.id != entry.id &&
            LogKind.fromStored(it.kind)?.let { PrayerRules.kindForDate(it, day) } == kind }
    }

    fun logActivity(kind: LogKind) {
        val tapClock = SystemClock.elapsedRealtime()
        val previousTap = lastQuickTap[kind]
        if (savingKinds.contains(kind) || (previousTap != null && tapClock - previousTap < 1000L)) return
        lastQuickTap[kind] = tapClock
        savingKinds.add(kind)
        // Capture the timestamp on the tap, before asynchronous database work begins.
        val entry = ActivityRules.makeEntry(kind, System.currentTimeMillis(), ZoneId.systemDefault())
        scope.launch {
            val id = try {
                app.database.withTransaction {
                    if (prayerDuplicate(entry)) null else activityDao.insert(entry)
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar("Couldn't save activity. Try again.")
                return@launch
            } finally {
                savingKinds.remove(kind)
            }
            if (id == null) {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar("This prayer is already logged for today.")
                return@launch
            }
            val saved = entry.copy(id = id)
            if (kind.isPrayer) {
                LogKind.fromStored(saved.kind)?.let { PrayerAlarmScheduler.cancelNotification(context, it) }
                PrayerAlarmScheduler.reschedule(context)
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = "${LogKind.fromStored(entry.kind)?.label ?: kind.label} logged at ${activityTime(saved)}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                activityDao.delete(id)
                if (kind.isPrayer) PrayerAlarmScheduler.reschedule(context)
                snackbar.showSnackbar("Activity log undone", duration = SnackbarDuration.Short)
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                NavigationBarItem(selected = screen == Screen.TODAY || screen == Screen.LOG, onClick = { screen = Screen.TODAY },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) }, label = { Text("Today") })
                NavigationBarItem(selected = screen == Screen.GROWTH, onClick = { screen = Screen.GROWTH; growthPage = GrowthPage.HOME },
                    icon = { Icon(Icons.Default.List, contentDescription = null) }, label = { Text("Growth") })
                NavigationBarItem(selected = screen == Screen.HISTORY, onClick = { screen = Screen.HISTORY; showAllHistory = false; showAnalytics = false },
                    icon = { Icon(Icons.Default.DateRange, contentDescription = null) }, label = { Text("Progress") })
                NavigationBarItem(selected = screen == Screen.ROUTINES, onClick = { screen = Screen.ROUTINES },
                    icon = { Icon(Icons.Default.Check, contentDescription = null) }, label = { Text("Routines") })
                NavigationBarItem(selected = screen == Screen.SETTINGS, onClick = { screen = Screen.SETTINGS; showPrayerSettings = false },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) }, label = { Text("Settings") })
            }
        },
        floatingActionButton = {
            if (screen == Screen.TODAY || screen == Screen.ROUTINES) ExtendedFloatingActionButton(
                onClick = {
                    val time = java.time.LocalTime.now().plusMinutes(2)
                    editor = DailyTask(name = "", hour = time.hour, minute = time.minute)
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add task") }
            )
        }
    ) { padding ->
        when (screen) {
            Screen.TODAY -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Today", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                }
                item { StreakCard(streak, progress, today) }
                item {
                    OutlinedButton(onClick = { growthPage = GrowthPage.FOCUS; screen = Screen.GROWTH }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (growth.timer.phase == "IDLE") "Focus timer" else "Return to focus timer")
                    }
                }
                item { QuickLogOverview(todayActivities, ::logActivity, onOpenLog = { screen = Screen.LOG },
                    isSaving = { savingKinds.contains(it) }) }
                item { PrayerLog(today, todayActivities, ::logActivity, { activityEditor = it },
                    { savingKinds.contains(it) }, prayerPlan,
                    { screen = Screen.SETTINGS; showPrayerSettings = true }) }
                if (!exact || !notifications) item {
                    PermissionCard(exact, notifications, ::notificationSettings, ::exactSettings)
                }
                if (pendingReasons.isNotEmpty()) item {
                    ElevatedCard(onClick = { reasonEditor = pendingReasons.first() }) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Add context", fontWeight = FontWeight.SemiBold)
                                Text("${pendingReasons.size} skipped or late task${if (pendingReasons.size == 1) "" else "s"} need a reason",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Review", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (calendarEnabled && calendarRead.unavailable) item {
                    Text("Device calendar is temporarily unavailable. Normal reminders still work.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                if (conflicts.isNotEmpty()) item {
                    ElevatedCard(onClick = {
                        val task = tasks.first { conflicts.containsKey(it.id) }
                        conflictDialog = ConflictRequest(task.id, date)
                    }) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Calendar conflict", fontWeight = FontWeight.SemiBold)
                                Text("${conflicts.size} task${if (conflicts.size == 1) "" else "s"} overlap your device calendar.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Text("Review", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                item { NextTask(tasks, byTask, now, today, todayPostponements) }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Your routine", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f))
                        Text("${progress.logged}/${progress.required} logged", style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (tasks.isEmpty()) item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.padding(20.dp)) {
                            Text(if (date in restSet) "Planned rest day" else "No tasks planned today", style = MaterialTheme.typography.titleMedium)
                            Text(if (date in restSet) "Task reminders and the task streak are paused." else "Manage your schedule in Routines or add a new task.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(tasks, key = { it.id }) { task ->
                    TaskCard(task, byTask[task.id], now, today, savingTasks.contains(task.id),
                        CalendarRules.effectivePlan(task, today, zone, todayPostponements[task.id]),
                        todayPostponements[task.id], conflicts.containsKey(task.id), RoutinePlanner.scheduleAt(task, today, schedules),
                        onConflict = { conflictDialog = ConflictRequest(task.id, date) },
                        onEdit = { editor = task },
                        onArchive = { archive = task },
                        onRecord = { record(task, it) },
                        onReason = { byTask[task.id]?.let { reasonEditor = it } },
                        onCorrect = { byTask[task.id]?.let { correction = it } }
                    )
                }
            }
            Screen.GROWTH -> growthHolder.SaveableStateProvider(growthPage.name) {
                GrowthScreen(growthPage, { growthPage = it }, growth, today, history, Modifier.padding(padding))
            }
            Screen.LOG -> ActivityLogScreen(today = today, dao = activityDao, onLog = ::logActivity,
                onEdit = { activityEditor = it }, onDelete = { activityDelete = it },
                isSaving = { savingKinds.contains(it) }, timetable = prayerPlan,
                onPrayerSettings = { screen = Screen.SETTINGS; showPrayerSettings = true },
                modifier = Modifier.padding(padding))
            Screen.HISTORY -> when {
                showAnalytics -> AnalyticsScreen(today, now, allTasks, schedules, history, restSet, postponements, activityDao,
                    onBack = { showAnalytics = false }, modifier = Modifier.padding(padding))
                showAllHistory -> HistoryScreen(history, onReason = { reasonEditor = it }, onCorrect = { correction = it },
                    onBackToProgress = { showAllHistory = false }, modifier = Modifier.padding(padding))
                else -> ProgressScreen(today, streak, allTasks, history, postponements, schedules, restSet, activityDao,
                    onReason = { reasonEditor = it }, onCorrect = { correction = it },
                    onAllHistory = { showAllHistory = true }, onAnalytics = { showAnalytics = true }, modifier = Modifier.padding(padding))
            }
            Screen.ROUTINES -> RoutinesScreen(allTasks, schedules, restDays, today, onEdit = { editor = it },
                onArchive = { archive = it }, onPlanRest = { planningRest = true }, onRemoveRest = { removeRest = it },
                onClearRest = { clearRest = true }, modifier = Modifier.padding(padding))
            Screen.SETTINGS -> if (showPrayerSettings) PrayerSettingsScreen(prayerSettings, today,
                onBack = { showPrayerSettings = false }, onSave = { changed ->
                    showPrayerSettings = false
                    scope.launch {
                        dao.savePrayerSettings(changed)
                        PrayerAlarmScheduler.cancelAll(context)
                        PrayerAlarmScheduler.reschedule(context)
                        snackbar.showSnackbar("Prayer settings saved")
                    }
                }, modifier = Modifier.padding(padding))
            else SettingsScreen(themeMode, onThemeChange, exact, notifications,
                ::exactSettings, ::notificationSettings, graceWarning, { enabled ->
                    graceWarning = enabled
                    ReminderPreferences.setGraceWarning(context, enabled)
                    scope.launch { AlarmScheduler.rescheduleAll(context) }
                }, calendarEnabled, calendarGranted, ::toggleCalendar,
                onPrayerSettings = { showPrayerSettings = true },
                onCsv = { csvExport.launch("daily-routine-$today.csv") },
                onBackup = { jsonExport.launch("daily-routine-backup-$today.json") },
                onRestore = { openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.padding(padding))
        }
    }

    conflictDialog?.let { request ->
        val task = tasks.find { it.id == request.taskId }
        if (task != null && request.date == date && byTask[task.id] == null) {
            val planned = CalendarRules.effectivePlan(task, today, zone, todayPostponements[task.id])
            CalendarConflictDialog(task, planned, today, conflictEvents, now, zone,
                onDismiss = { conflictDialog = null },
                onSkip = { conflictDialog = null; record(task, true, "Calendar conflict") },
                onPostpone = { chosen ->
                    conflictDialog = null
                    scope.launch {
                        val refreshed = CalendarAccess.day(context, today, zone)
                        if (CalendarRules.conflicts(chosen, refreshed.events).isNotEmpty()) {
                            snackbar.showSnackbar("That time now overlaps a calendar event. Choose another time.")
                            return@launch
                        }
                        val accepted = app.database.withTransaction {
                            val stamp = LocalDate.now()
                            val latest = dao.task(task.id)?.takeIf { it.active } ?: return@withTransaction false
                            if (stamp.toString() != request.date || dao.completion(task.id, request.date) != null)
                                return@withTransaction false
                            val existing = dao.postponement(task.id, request.date)
                            val version = RoutinePlanner.scheduleAt(latest, stamp, dao.schedulesFor(task.id))
                            if (!RoutinePlanner.occurs(latest, stamp, version, dao.isRestDay(request.date))) return@withTransaction false
                            val current = RoutinePlanner.plan(latest, stamp, ZoneId.systemDefault(), version, existing)
                            if (current != planned || !CalendarRules.validPostpone(current, chosen, System.currentTimeMillis(),
                                    stamp, ZoneId.systemDefault())) return@withTransaction false
                            dao.putPostponement(CalendarRules.toPostponement(task, stamp,
                                existing?.originalPlannedAt ?: current, chosen, ZoneId.systemDefault()))
                            true
                        }
                        if (accepted) {
                            ReminderNotifications.cancel(context, task.id, request.date)
                            AlarmScheduler.schedule(context, task.id)
                            snackbar.showSnackbar("Today only: moved to ${calendarTime(chosen)}")
                        } else snackbar.showSnackbar("Schedule changed. Try again.")
                    }
                }
            )
        }
    }
    editor?.let { initial ->
        val previous = schedules.filter { it.taskId == initial.id }.maxByOrNull { it.effectiveFrom }
            ?: RoutinePlanner.defaultSchedule(initial)
        RoutineEditor(initial, previous, today, onDismiss = { editor = null }, onSave = { changed, schedule ->
            editor = null
            scope.launch {
                val stamp = LocalDate.now()
                val result = app.database.withTransaction {
                    if (changed.id == 0L) {
                        val id = dao.add(changed.copy(createdDate = stamp.toString()))
                        dao.saveSchedule(schedule.copy(taskId = id, effectiveFrom = stamp.toString()))
                        id to stamp
                    } else {
                        val current = dao.task(changed.id) ?: return@withTransaction null
                        val old = RoutinePlanner.scheduleAt(current, stamp, dao.schedulesFor(current.id))
                        val override = dao.postponement(current.id, stamp.toString())
                        val due = RoutinePlanner.occurs(current, stamp, old, dao.isRestDay(stamp.toString())) &&
                            System.currentTimeMillis() >= RoutinePlanner.plan(current, stamp, ZoneId.systemDefault(), old, override)
                        val effective = if (due || override != null || dao.completion(current.id, stamp.toString()) != null)
                            stamp.plusDays(1) else stamp
                        dao.update(changed.copy(active = current.active, createdDate = current.createdDate, archivedDate = current.archivedDate))
                        dao.clearFutureSchedules(current.id, effective.minusDays(1).toString())
                        dao.saveSchedule(schedule.copy(taskId = current.id, effectiveFrom = effective.toString()))
                        current.id to effective
                    }
                }
                if (result != null) {
                    if (result.second == stamp) ReminderNotifications.cancel(context, result.first, stamp.toString())
                    AlarmScheduler.schedule(context, result.first)
                    snackbar.showSnackbar(if (result.second == stamp) "Routine saved" else "Schedule changes start tomorrow")
                }
            }
        })
    }
    if (planningRest) RestDayEditor(today, onDismiss = { planningRest = false }, onSave = { days ->
        planningRest = false
        scope.launch {
            dao.saveRestDays(days)
            if (days.any { it.date == date }) allTasks.forEach { ReminderNotifications.cancel(context, it.id, date) }
            AlarmScheduler.rescheduleAll(context)
            snackbar.showSnackbar("Rest days planned")
        }
    })
    removeRest?.let { day ->
        AlertDialog(onDismissRequest = { removeRest = null }, title = { Text("Resume tasks on ${day.date}?") },
            text = { Text("Scheduled tasks and reminders will count again on this date.") },
            confirmButton = { TextButton(onClick = {
                removeRest = null
                scope.launch {
                    if (day.date >= LocalDate.now().toString()) {
                        dao.deleteRestDay(day.date); AlarmScheduler.rescheduleAll(context); snackbar.showSnackbar("Rest day removed")
                    } else snackbar.showSnackbar("Past rest days are kept in history.")
                }
            }) { Text("Resume tasks") } }, dismissButton = { TextButton(onClick = { removeRest = null }) { Text("Cancel") } })
    }
    if (clearRest) AlertDialog(onDismissRequest = { clearRest = false }, title = { Text("End planned rest?") },
        text = { Text("All remaining rest days, including today, will be removed. Past rest days stay in history.") },
        confirmButton = { TextButton(onClick = {
            clearRest = false
            scope.launch {
                dao.clearRestDaysFrom(LocalDate.now().toString()); AlarmScheduler.rescheduleAll(context)
                snackbar.showSnackbar("Upcoming rest days cleared")
            }
        }) { Text("Resume routines") } }, dismissButton = { TextButton(onClick = { clearRest = false }) { Text("Cancel") } })
    correction?.let { entry ->
        CompletionEditor(entry, onDismiss = { correction = null }, onSave = { changed ->
            correction = null
            scope.launch {
                if (dao.updateCompletion(changed) == 1) {
                    if (changed.reasonPending) reasonEditor = changed
                    else snackbar.showSnackbar("Task log corrected")
                }
            }
        }, onUndo = {
            correction = null
            scope.launch {
                app.database.withTransaction {
                    dao.deleteCompletion(entry.taskId, entry.date)
                    if (entry.date == LocalDate.now().toString()) {
                        dao.clearReminder(entry.taskId, entry.plannedAt)
                        dao.clearGraceReminder(entry.taskId, entry.plannedAt)
                    }
                }
                ReminderNotifications.cancel(context, entry.taskId, entry.date)
                AlarmScheduler.schedule(context, entry.taskId)
                snackbar.showSnackbar("Task log undone")
            }
        })
    }
    if (busyTransfer) AlertDialog(onDismissRequest = {}, title = { Text("Working with local files…") },
        text = { LinearProgressIndicator(Modifier.fillMaxWidth()) }, confirmButton = {})
    restorePreview?.let { data ->
        AlertDialog(onDismissRequest = { restorePreview = null }, title = { Text("Replace local data?") }, text = {
            Text("Backup contains ${data.tasks.size} tasks, ${data.completions.size} task logs, and ${data.activities.size} activities. " +
                "Restoring replaces all current routines, logs, growth records (including journal), rest days and prayer settings. Active focus timers reset. Older backups contain no growth records. Export a JSON backup first if you need to keep them.")
        }, confirmButton = { Button(onClick = {
            restorePreview = null
            scope.launch {
                busyTransfer = true
                val message = try {
                    val refreshed = DataTransfer.restore(context, data)
                    growthHolder.removeState(GrowthPage.JOURNAL.name)
                    if (refreshed) "Backup restored" else "Backup restored. Reopen the app to refresh reminders."
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { "Restore failed. Your existing data was not replaced." }
                finally { busyTransfer = false }
                snackbar.showSnackbar(message)
            }
        }) { Text("Replace and restore") } }, dismissButton = { TextButton(onClick = { restorePreview = null }) { Text("Cancel") } })
    }
    archive?.let { task ->
        AlertDialog(
            onDismissRequest = { archive = null },
            title = { Text("Remove daily task?") },
            text = { Text("Future reminders will stop. Previous logs are kept, and an already-due task still counts toward today's streak.") },
            confirmButton = {
                TextButton(onClick = {
                    archive = null
                    scope.launch {
                        val stamp = LocalDate.now()
                        val version = RoutinePlanner.scheduleAt(task, stamp, dao.schedulesFor(task.id))
                        val planned = RoutinePlanner.plan(task, stamp, ZoneId.systemDefault(), version, dao.postponement(task.id, stamp.toString()))
                        val effectiveDate = if (RoutinePlanner.occurs(task, stamp, version, dao.isRestDay(stamp.toString())) &&
                            System.currentTimeMillis() >= planned) stamp.plusDays(1) else stamp
                        dao.archive(task.id, effectiveDate.toString())
                        AlarmScheduler.schedule(context, task.id)
                        ReminderNotifications.cancel(context, task.id, stamp.toString())
                        snackbar.showSnackbar("Task removed")
                    }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { archive = null }) { Text("Cancel") } }
        )
    }
    reasonEditor?.let { completion ->
        ReasonEditor(completion, onDismiss = { reasonEditor = null }, onSave = { reason, note ->
            reasonEditor = null
            scope.launch {
                dao.saveReason(completion.taskId, completion.date, reason, note)
                ReminderNotifications.cancel(context, completion.taskId, completion.date)
                snackbar.showSnackbar("Reason saved")
            }
        })
    }
    activityEditor?.let { entry ->
        ActivityEntryEditor(entry, onDismiss = { activityEditor = null }, onSave = { changed ->
            activityEditor = null
            scope.launch {
                val result = app.database.withTransaction {
                    if (prayerDuplicate(changed)) -1 else activityDao.update(changed)
                }
                if (result == 1) PrayerAlarmScheduler.reschedule(context)
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(when (result) {
                    1 -> "Activity updated"
                    -1 -> "That prayer is already logged on this date."
                    else -> "Entry no longer exists."
                })
            }
        })
    }
    activityDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { activityDelete = null },
            title = { Text("Delete this activity?") },
            text = {
                val label = LogKind.fromStored(entry.kind)?.label ?: "Activity"
                Text("$label at ${activityTime(entry)} will be removed from your log.")
            },
            dismissButton = { TextButton(onClick = { activityDelete = null }) { Text("Cancel") } },
            confirmButton = { TextButton(onClick = {
                activityDelete = null
                scope.launch {
                    if (activityDao.delete(entry.id) == 1) {
                        if (LogKind.fromStored(entry.kind)?.isPrayer == true) PrayerAlarmScheduler.reschedule(context)
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar("Activity deleted", actionLabel = "Undo",
                            duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) {
                            val restored = app.database.withTransaction {
                                if (prayerDuplicate(entry)) false
                                else { activityDao.insert(entry); true }
                            }
                            if (restored && LogKind.fromStored(entry.kind)?.isPrayer == true) PrayerAlarmScheduler.reschedule(context)
                            snackbar.showSnackbar(if (restored) "Activity restored" else "That prayer was already logged again.")
                        }
                    }
                }
            }) { Text("Delete") } }
        )
    }
}

@Composable
private fun StreakCard(streak: StreakSummary, progress: DayProgress, today: LocalDate) {
    val colors = MaterialTheme.colorScheme
    val fraction by animateFloatAsState(
        targetValue = if (progress.required == 0) 0f else progress.onTime.toFloat() / progress.required,
        animationSpec = tween(500), label = "daily progress"
    )
    Card(shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("PUNCTUALITY STREAK", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${streak.punctuality}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
                        Text(if (streak.punctuality == 1) " day" else " days", modifier = Modifier.padding(bottom = 8.dp),
                            style = MaterialTheme.typography.titleMedium)
                    }
                    Text("Best: ${streak.bestPunctuality} days", style = MaterialTheme.typography.bodySmall)
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(76.dp)) {
                    CircularProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxSize(),
                        strokeWidth = 7.dp, color = colors.primary, trackColor = colors.onPrimaryContainer.copy(alpha = 0.13f))
                    Text("${(fraction * 100).toInt()}%", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            val message = when {
                progress.perfect -> "Perfect day. Keep the momentum tomorrow."
                progress.required == 0 -> "No scheduled tasks today. Your streak is paused."
                !progress.punctualityStillPossible -> "A fresh punctuality streak starts tomorrow."
                progress.unresolved > 0 -> "${progress.onTime}/${progress.required} on time. Your streak is still in reach."
                else -> "Keep going."
            }
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(7) { index ->
                    val day = today.minusDays((6 - index).toLong())
                    val info = streak.days.find { it.date == day }
                    val perfect = info?.perfect == true
                    val partial = info?.logged?.let { it > 0 } == true
                    val dotColor = when {
                        perfect -> colors.primary
                        partial -> colors.secondary
                        else -> colors.onPrimaryContainer.copy(alpha = .14f)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(day.format(DateTimeFormatter.ofPattern("EEEEE")), style = MaterialTheme.typography.labelSmall)
                        Box(Modifier.size(30.dp).background(dotColor, CircleShape), contentAlignment = Alignment.Center) {
                            if (perfect) Icon(Icons.Default.Check, contentDescription = "Perfect day",
                                tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                            else Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall,
                                color = if (partial) colors.onSecondary else colors.onPrimaryContainer)
                        }
                    }
                }
            }
            HorizontalDivider(color = colors.onPrimaryContainer.copy(alpha = .14f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Completion streak", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                Text("${streak.consistency} days", fontWeight = FontWeight.SemiBold)
                Text("  •  Best ${streak.bestConsistency}", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun NextTask(tasks: List<DailyTask>, completed: Map<Long, Completion>, now: Long, date: LocalDate,
                     postponements: Map<Long, TaskPostponement>) {
    val zone = ZoneId.systemDefault()
    val plans = tasks.filter { completed[it.id] == null }.map {
        it to CalendarRules.effectivePlan(it, date, zone, postponements[it.id])
    }.sortedBy { it.second }
    val next = plans.firstOrNull { now <= it.second + ScheduleRules.GRACE_MS } ?: plans.firstOrNull()
    if (next != null) {
        val (task, time) = next
        val due = now >= time && now <= time + ScheduleRules.GRACE_MS
        val overdue = now > time + ScheduleRules.GRACE_MS
        val palette = MaterialTheme.colorScheme
        val accent = if (due) palette.secondaryContainer else palette.surfaceContainer
        Card(colors = CardDefaults.cardColors(containerColor = accent), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (due) "DUE NOW" else if (overdue) "NEEDS ATTENTION" else "NEXT TASK",
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(task.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(calendarTime(time, zone), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(if (due) "${remaining(time + ScheduleRules.GRACE_MS - now)} left"
                        else if (overdue) "Late by ${remaining(now - time)}" else "In ${remaining(time - now)}",
                        color = if (overdue) palette.error else palette.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun TaskCard(
    task: DailyTask, completion: Completion?, now: Long, date: LocalDate, saving: Boolean,
    planned: Long, postponement: TaskPostponement?, hasConflict: Boolean, schedule: TaskSchedule, onConflict: () -> Unit,
    onEdit: () -> Unit, onArchive: () -> Unit, onRecord: (Boolean) -> Unit, onReason: () -> Unit, onCorrect: () -> Unit
) {
    val due = completion == null && now >= planned && now <= planned + ScheduleRules.GRACE_MS
    val overdue = completion == null && now > planned + ScheduleRules.GRACE_MS
    val palette = MaterialTheme.colorScheme
    val cardColor by animateColorAsState(
        if (completion?.status == "ON_TIME") palette.primaryContainer.copy(alpha = .65f) else palette.surfaceContainer,
        animationSpec = tween(300), label = "completion"
    )
    val status = if (completion != null) {
        when (completion.status) {
            "ON_TIME" -> "On time"
            "LATE" -> "Done late"
            "SKIPPED" -> "Skipped"
            else -> "Logged"
        } + " at ${calendarTime(completion.actualAt, completionZone(completion))}"
    } else when {
        due -> "${remaining(planned + ScheduleRules.GRACE_MS - now)} grace remaining"
        overdue -> "Overdue"
        else -> "Upcoming"
    }
    var menu by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = cardColor), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().animateContentSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.Start, modifier = Modifier.width(66.dp)) {
                    Text(calendarTime(completion?.plannedAt ?: planned, completion?.let(::completionZone) ?: ZoneId.systemDefault()), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(if (postponement != null) "Today only" else if (schedule.oneTimeDate != null) "Once" else "Routine", color = palette.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
                Box(Modifier.height(40.dp).width(2.dp).background(
                    if (overdue) palette.error else if (due) palette.secondary else palette.primary.copy(alpha = .55f)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(task.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (schedule.category.isNotBlank() || schedule.priority == 2) Text(
                        listOfNotNull(schedule.category.takeIf { it.isNotBlank() }, "High priority".takeIf { schedule.priority == 2 }).joinToString(" • "),
                        color = palette.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    Text(status, color = if (overdue) palette.error else palette.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Task options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (task.active) DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
                        if (completion != null) DropdownMenuItem(text = { Text("Correct or undo log") }, onClick = { menu = false; onCorrect() })
                        if (task.active) DropdownMenuItem(text = { Text("Remove") }, onClick = { menu = false; onArchive() })
                    }
                }
            }
            if (postponement != null) Text("Originally ${calendarTime(postponement.originalPlannedAt)}", style = MaterialTheme.typography.bodySmall)
            if (completion == null && hasConflict) {
                OutlinedButton(onClick = onConflict, modifier = Modifier.fillMaxWidth()) { Text("Resolve calendar conflict") }
            }
            if (completion == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { onRecord(false) }, enabled = !saving, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("Done")
                    }
                    OutlinedButton(onClick = { onRecord(true) }, enabled = !saving, modifier = Modifier.weight(.65f)) { Text("Skip") }
                }
            } else if (completion.status != "ON_TIME") {
                TextButton(onClick = onReason, contentPadding = PaddingValues(0.dp)) {
                    Text(completion.reason?.let { "Reason: $it" } ?: "Add reason")
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(exact: Boolean, notifications: Boolean, onNotifications: () -> Unit, onExact: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Reminder permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(if (notifications) "Notifications enabled" else "Notifications are off", style = MaterialTheme.typography.bodyMedium)
            if (!notifications) OutlinedButton(onClick = onNotifications) { Text("Enable notifications") }
            Text(if (exact) "Exact alarms enabled" else "Exact alarms are off", style = MaterialTheme.typography.bodyMedium)
            if (!exact) OutlinedButton(onClick = onExact) { Text("Enable exact alarms") }
        }
    }
}

@Composable
private fun SettingsScreen(
    themeMode: ThemeMode, onThemeChange: (ThemeMode) -> Unit, exact: Boolean, notifications: Boolean,
    onExact: () -> Unit, onNotifications: () -> Unit, graceWarning: Boolean,
    onGraceWarningChange: (Boolean) -> Unit, calendarEnabled: Boolean, calendarGranted: Boolean,
    onCalendarToggle: (Boolean) -> Unit, onPrayerSettings: () -> Unit, onCsv: () -> Unit,
    onBackup: () -> Unit, onRestore: () -> Unit, modifier: Modifier = Modifier
) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Text("Settings", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold) }
        item {
            Text("Appearance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                ThemeMode.entries.forEach { option ->
                    Row(Modifier.fillMaxWidth().selectable(selected = themeMode == option, role = Role.RadioButton,
                        onClick = { onThemeChange(option) }).padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = themeMode == option, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(option.label, fontWeight = FontWeight.SemiBold)
                            Text(option.detail, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (option != ThemeMode.AMOLED) HorizontalDivider()
                }
            }
        }
        item { PermissionCard(exact, notifications, onNotifications, onExact) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Protect my streak", fontWeight = FontWeight.SemiBold)
                        Text("One reminder 5 minutes before the grace period ends.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = graceWarning, onCheckedChange = onGraceWarningChange)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Device calendar", fontWeight = FontWeight.SemiBold)
                            Text(if (calendarEnabled) "Read-only access enabled" else if (calendarGranted) "Calendar checking off" else "Permission not granted",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = calendarEnabled, onCheckedChange = onCalendarToggle)
                    }
                    Text("Find busy events that overlap your task. Events stay in your calendar; the app cannot edit them.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Card(onClick = onPrayerSettings, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Prayer timetable", fontWeight = FontWeight.SemiBold)
                    Text("Offline calculations, manual times, Friday and reminders", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onPrayerSettings) { Text("Configure") }
                }
            }
        }
        item {
            Text("Your data", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text("Stored locally on your phone. No account, analytics, or internet permission.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Export & backup", fontWeight = FontWeight.SemiBold)
                    Text("Files include private task, activity, prayer and growth data, including journal text in the JSON backup. Choose a local folder and store backups securely.",
                        style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = onCsv, modifier = Modifier.fillMaxWidth()) { Text("Export CSV") }
                    OutlinedButton(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Text("Export JSON backup") }
                    OutlinedButton(onClick = onRestore, modifier = Modifier.fillMaxWidth()) { Text("Restore JSON backup") }
                }
            }
        }
        item { Text("Daily Routine • 0.9.0", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun HistoryScreen(history: List<Completion>, onReason: (Completion) -> Unit, onCorrect: (Completion) -> Unit,
                          onBackToProgress: () -> Unit, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            TextButton(onClick = onBackToProgress) { Text("Back to progress") }
            Text("History", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Scheduled tasks, completion times, and reasons.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (history.isEmpty()) item {
            Text("No tasks logged yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        history.groupBy { it.date }.forEach { (date, records) ->
            item(key = "date-$date") {
                Text(LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(records, key = { "${it.taskId}-${it.date}" }) { record ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(record.taskName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.SemiBold)
                            val label = when (record.status) {
                                "ON_TIME" -> "On time"
                                "LATE" -> "Late"
                                else -> "Skipped"
                            }
                            Text(label, color = if (record.status == "ON_TIME") MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.SemiBold)
                        }
                        val recordZone = completionZone(record)
                        record.originalPlannedAt?.let { Text("Originally ${calendarTime(it, recordZone)}", style = MaterialTheme.typography.bodySmall) }
                        Text("Planned ${calendarTime(record.plannedAt, recordZone)}  •  Logged ${calendarTime(record.actualAt, recordZone)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { onCorrect(record) }, contentPadding = PaddingValues(0.dp)) { Text("Correct or undo log") }
                        if (record.status != "ON_TIME") {
                            record.reason?.let { Text("Reason: $it") }
                            record.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            TextButton(onClick = { onReason(record) }, contentPadding = PaddingValues(0.dp)) {
                                Text(if (record.reason == null) "Add reason" else "Edit reason")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReasonEditor(completion: Completion, onDismiss: () -> Unit, onSave: (String, String?) -> Unit) {
    val presets = listOf("Forgot", "Busy", "Overslept", "Calendar conflict", "Low energy", "Unexpected issue",
        "Other", "Prefer not to say")
    var reason by remember(completion) { mutableStateOf(completion.reason) }
    var note by remember(completion) { mutableStateOf(completion.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (completion.status == "SKIPPED") "Why did you skip?" else "What caused the delay?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(completion.taskName, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    presets.forEach { preset ->
                        FilterChip(selected = reason == preset, onClick = { reason = preset }, label = { Text(preset) })
                    }
                }
                OutlinedTextField(value = note, onValueChange = { if (it.length <= 250) note = it },
                    label = { Text("Optional note") }, minLines = 2, maxLines = 3, modifier = Modifier.fillMaxWidth())
                Text("Your reason helps you spot patterns, not judge yourself.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(enabled = reason != null, onClick = { onSave(reason!!, note.trim().takeIf { it.isNotBlank() }) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Later") } }
    )
}
