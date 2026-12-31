package com.magd.malarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AppState
import com.magd.malarm.ui.GradientBackground
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.screens.AboutScreen
import com.magd.malarm.ui.screens.AchievementsScreen
import com.magd.malarm.ui.screens.AlarmEditorScreen
import com.magd.malarm.ui.screens.AlarmsScreen
import com.magd.malarm.ui.screens.SettingsScreen
import com.magd.malarm.ui.screens.StatisticsScreen
import com.magd.malarm.ui.screens.TimerFinishedDialog
import com.magd.malarm.ui.screens.ToolsScreen
import com.magd.malarm.tools.StopwatchState
import com.magd.malarm.tools.TimerState
import com.magd.malarm.ui.theme.LocalPalette
import com.magd.malarm.ui.theme.MAlarmTheme
import kotlinx.coroutines.delay
import java.util.Calendar

private enum class MainTab(val icon: ImageVector) {
    ALARMS(Icons.Filled.Alarm),
    TOOLS(Icons.Filled.Timer),
    STATISTICS(Icons.Filled.BarChart),
    ACHIEVEMENTS(Icons.Filled.EmojiEvents),
    SETTINGS(Icons.Filled.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MAlarmApp

        setContent {
            val state by app.repository.state.collectAsStateWithLifecycle()
            MAlarmTheme(settings = state.settings) {
                MainContent(app = app, state = state)
            }
        }
    }
}

@Composable
private fun MainContent(app: MAlarmApp, state: AppState) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val context = LocalContext.current
    val alarmHistory by app.repository.history.collectAsStateWithLifecycle()
    val view = LocalView.current

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(15_000)
        }
    }

    var tab by rememberSaveable { mutableStateOf(MainTab.ALARMS) }
    var editorOpen by app::editorOpen
    var editorIsNew by app::editorIsNew
    var editorAlarm by app::editorAlarm
    var quickOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }

    // Tool state lives in the application so stopwatch/timer survive both tab switches and
    // portrait/landscape activity recreation.
    val stopwatch = app.stopwatch
    val timer = app.timer
    // System timer (Phase 3): arm/cancel the AlarmManager-backed timer with the UI timer.
    SideEffect {
        timer.systemTimerHook = { running, remainingMs ->
            if (running && remainingMs > 0L) {
                com.magd.malarm.alarm.SystemTimer.schedule(
                    context,
                    System.currentTimeMillis() + remainingMs,
                    remainingMs
                )
            } else if (remainingMs > 0L) {
                // User paused/reset with time left: cancel and forget the schedule.
                com.magd.malarm.alarm.SystemTimer.cancel(context)
            } else if (com.magd.malarm.alarm.TimerAlertPolicy.uiOwnsAlert(app.appInForeground)) {
                // Foreground completion: the in-app dialog owns the alert; cancel the armed alarm
                // and consume the pending system finish so no duplicate notification is posted.
                // When backgrounded we DO NOT consume it: the system notification is the alert.
                com.magd.malarm.alarm.SystemTimer.cancel(context)
                com.magd.malarm.alarm.SystemTimer.consumeSystemFinished(context)
            }
        }
    }
    // If the system timer fired while the app was away, surface the finished state on return.
    LaunchedEffect(Unit) {
        // Restore an armed countdown after process death (finding A4); a pending finish event is
        // consumed exactly once and a schedule that expired while away becomes terminal (no
        // stale AlarmManager delivery can re-notify afterwards).
        val snapshot = com.magd.malarm.alarm.SystemTimer.restoreSnapshot(context)
        if (snapshot.finishPending) {
            if (com.magd.malarm.alarm.SystemTimer.consumeSystemFinished(context)) {
                timer.markFinishedFromSystem()
            }
        } else {
            val endAt = snapshot.endAtWallMs
            if (endAt != null && !timer.running && !timer.finished) {
                if (endAt <= System.currentTimeMillis()) {
                    com.magd.malarm.alarm.SystemTimer.cancel(context)
                    timer.markFinishedFromSystem()
                } else {
                    timer.restoreFromSystem(
                        endAtWallMs = endAt,
                        totalDurationMs = snapshot.durationMs
                    )
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            timer.tick()
            delay(100)
        }
    }

    var permRefresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    app.appInForeground = true
                    // A system finish that arrived while the app was in the background: the
                    // dialog state is already terminal via tick(), so just clear the one-shot
                    // flag to avoid replaying it on a later recreation.
                    if (app.timer.finished) {
                        com.magd.malarm.alarm.SystemTimer.consumeSystemFinished(context)
                    }
                }
                Lifecycle.Event.ON_STOP -> app.appInForeground = false
                Lifecycle.Event.ON_RESUME -> permRefresh++
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            app.appInForeground = false
        }
    }

    val showPermissionBanner = remember(permRefresh, state.settings.language) {
        needsPermissionFix(context)
    }

    // One-shot recovery notices (audit A2/A6): each is persisted by the service/repository and
    // consumed here on resume so it survives process death but is shown exactly once.
    var recoveryMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(permRefresh) {
        val messages = mutableListOf<String>()
        val fallbackLabel = app.repository.consumeRingtoneFallback()
        if (fallbackLabel != null) messages += s.ringtoneFallbackNotice(fallbackLabel)
        if (app.repository.consumeRingStartFailed()) messages += s.ringMissedNotice
        if (app.repository.consumeRecoveredFromBackup()) messages += s.dataRecoveredNotice
        recoveryMessage = messages.joinToString("\n").takeIf { messages.isNotEmpty() }
    }
    LaunchedEffect(recoveryMessage) {
        recoveryMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            recoveryMessage = null
        }
    }

    SideEffect {
        val window = (view.context as? ComponentActivity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !p.dark
        controller.isAppearanceLightNavigationBars = !p.dark
    }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    /** Confirms an alarm was created and tells the user when it will ring next. */
    fun toastAlarmSet(alarm: Alarm) {
        val now = System.currentTimeMillis()
        val trigger = com.magd.malarm.alarm.AlarmScheduler.computeNextTrigger(alarm, now)
        if (trigger != null) {
            toast(s.alarmSetAfter(com.magd.malarm.data.TimeUtils.formatCountdown(trigger - now, s.arabic)))
        } else {
            toast(s.savedAlarm)
        }
    }

    fun closeEditor() {
        editorOpen = false
        editorAlarm = null
    }

    fun openNewAlarmAt(hour: Int, minute: Int, st: com.magd.malarm.data.AppSettings) {
        editorAlarm = Alarm(
            hour = hour,
            minute = minute,
            challenge = st.defaultChallengeType,
            difficulty = st.defaultDifficultyLevel,
            snoozeMinutes = st.defaultSnoozeMinutes,
            snoozeEnabled = true,
            vibrationEnabled = true,
            enabled = true,
            profileId = st.activeProfileId
        )
        editorIsNew = true
        editorOpen = true
    }

    fun openNewAlarm() {
        val st = app.repository.state.value.settings
        val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        openNewAlarmAt(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), st)
    }

    fun saveDraft(draft: Alarm) {
        val toSave = if (editorIsNew) draft.copy(enabled = true, skipNext = false) else draft.copy(skipNext = false)
        val saved = app.repository.saveAlarm(toSave)
        if (saved.enabled) app.scheduler.schedule(saved) else app.scheduler.cancel(saved.id)
        closeEditor()
        if (editorIsNew && saved.enabled) toastAlarmSet(saved) else toast(s.savedAlarm)
    }

    fun duplicateDraft(draft: Alarm) {
        val copy = draft.copy(
            id = 0,
            label = draft.label.trim(),
            skipNext = false,
            enabled = true,
            createdAt = System.currentTimeMillis()
        )
        val saved = app.repository.saveAlarm(copy)
        app.scheduler.schedule(saved)
        closeEditor()
        toastAlarmSet(saved)
    }

    fun duplicateExisting(id: Int) {
        val original = app.repository.getAlarm(id) ?: return
        val copy = original.copy(
            id = 0,
            skipNext = false,
            enabled = true,
            createdAt = System.currentTimeMillis()
        )
        val saved = app.repository.saveAlarm(copy)
        app.scheduler.schedule(saved)
        toastAlarmSet(saved)
    }

    fun deleteAlarm(id: Int) {
        app.repository.deleteAlarm(id)
        app.scheduler.cancel(id)
        closeEditor()
        toast(s.alarmDeleted)
    }

    fun toggleAlarm(id: Int, enabled: Boolean) {
        val updated = app.repository.setAlarmEnabled(id, enabled) ?: return
        if (updated.enabled) app.scheduler.schedule(updated) else app.scheduler.cancel(updated.id)
    }

    fun skipNext(id: Int) {
        val alarm = app.repository.getAlarm(id) ?: return
        app.repository.updateAlarm(alarm.copy(skipNext = true))
        // The widget's "next alarm" changed (finding 6): refresh it immediately.
        com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
    }

    fun createQuickAlarm(minutesFromNow: Int) {
        val st = app.repository.state.value.settings
        val cal = Calendar.getInstance().apply {
            add(Calendar.MINUTE, minutesFromNow)
            // Round up to the next minute boundary (Phase 2, finding 16): the scheduler drops
            // seconds, so without this a quick alarm could ring up to 59s early.
            if (get(Calendar.SECOND) > 0 || get(Calendar.MILLISECOND) > 0) add(Calendar.MINUTE, 1)
        }
        val alarm = Alarm(
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            challenge = st.defaultChallengeType,
            difficulty = st.defaultDifficultyLevel,
            snoozeMinutes = st.defaultSnoozeMinutes,
            snoozeEnabled = true,
            vibrationEnabled = true,
            enabled = true,
            profileId = st.activeProfileId
        )
        val saved = app.repository.saveAlarm(alarm)
        app.scheduler.schedule(saved)
        toastAlarmSet(saved)
    }

    BackHandler(enabled = editorOpen) { closeEditor() }
    BackHandler(enabled = !editorOpen && aboutOpen) { aboutOpen = false }
    BackHandler(enabled = !editorOpen && !aboutOpen && tab != MainTab.ALARMS) { tab = MainTab.ALARMS }

    GradientBackground {
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp)) {
                    when (tab) {
                        MainTab.ALARMS -> AlarmsScreen(
                            state = state,
                            now = now,
                            showPermissionBanner = showPermissionBanner,
                            onNewAlarm = { openNewAlarm() },
                            onEditAlarm = { id ->
                                val alarm = app.repository.getAlarm(id)
                                if (alarm != null) {
                                    editorAlarm = alarm
                                    editorIsNew = false
                                    editorOpen = true
                                }
                            },
                            onToggleAlarm = { id, enabled -> toggleAlarm(id, enabled) },
                            onDuplicateAlarm = { id -> duplicateExisting(id) },
                            onSkipNext = { id -> skipNext(id) },
                            onDeleteAlarm = { id -> deleteAlarm(id) },
                            onOpenSettings = { tab = MainTab.SETTINGS },
                            onCreateFromTemplate = { template ->
                                val saved = app.repository.saveAlarm(
                                    template.toAlarm(app.repository.state.value.settings)
                                )
                                app.scheduler.schedule(saved)
                                toastAlarmSet(saved)
                            }
                        )
                        MainTab.TOOLS -> ToolsScreen(
                            stopwatch = stopwatch,
                            timer = timer,
                            settings = state.settings,
                            onCreateAlarmAt = { hour, minute ->
                                openNewAlarmAt(hour, minute, app.repository.state.value.settings)
                            }
                        )
                        MainTab.STATISTICS -> StatisticsScreen(state = state, now = now, history = alarmHistory)
                        MainTab.ACHIEVEMENTS -> AchievementsScreen(state = state, now = now)
                        MainTab.SETTINGS -> SettingsScreen(
                            state = state,
                            onUpdateSettings = { settings ->
                                val previousProfile = app.repository.state.value.settings.activeProfileId
                                app.repository.updateSettings(settings)
                                // Phase 3: switching the active routine profile re-arms only its alarms.
                                if (settings.activeProfileId != previousProfile) {
                                    app.scheduler.rescheduleAll()
                                }
                                // Widget mirrors app settings (finding A5): language, theme and
                                // 12/24h changes must show on the widget immediately.
                                com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
                            },
                            onAddProfile = { name -> app.repository.addProfile(name) },
                            onDeleteProfile = { id ->
                                app.repository.deleteProfile(id)
                                app.scheduler.rescheduleAll()
                                com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
                            },
                            onClearStats = { app.repository.clearStatistics() },
                            onOpenAbout = { aboutOpen = true },
                            onExportJson = { app.repository.exportStateJson() },
                            onImportJson = { json ->
                                val ok = app.repository.importStateJson(json)
                                if (ok) app.scheduler.rescheduleAll()
                                ok
                            }
                        )
                    }
                    }
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    BottomNavBar(
                        current = tab,
                        onSelect = { tab = it },
                        modifier = Modifier.widthIn(max = 980.dp)
                    )
                }
            }

            if (tab == MainTab.ALARMS && !editorOpen && !aboutOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 980.dp)
                            .fillMaxWidth()
                            .padding(end = 18.dp, bottom = 92.dp),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        AddAlarmFab(
                            onClick = { openNewAlarm() },
                            onLongClick = { quickOpen = true }
                        )
                    }
                }
            }

            if (editorOpen) {
                val draft = editorAlarm
                if (draft != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(p.bgMid)
                    ) {
                        GradientBackground {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing)
                                    .imePadding()
                            ) {
                                AlarmEditorScreen(
                                    initial = draft,
                                    isNew = editorIsNew,
                                    settings = state.settings,
                                    onClose = { closeEditor() },
                                    onSave = { saveDraft(it) },
                                    onDelete = if (!editorIsNew) ({ deleteAlarm(draft.id) }) else null,
                                    onDuplicate = if (!editorIsNew) ({ duplicateDraft(draft) }) else null,
                                    profiles = state.profiles
                                )
                            }
                        }
                    }
                }
            }

            if (aboutOpen && !editorOpen) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(p.bgMid)
                ) {
                    GradientBackground {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            AboutScreen(onBack = { aboutOpen = false })
                        }
                    }
                }
            }
        }
    }

    if (quickOpen) {
        QuickAlarmDialog(
            onDismiss = { quickOpen = false },
            onPick = { minutes ->
                quickOpen = false
                createQuickAlarm(minutes)
            }
        )
    }

    if (timer.finished) {
        TimerFinishedDialog(onDismiss = { timer.dismissFinished() })
    }
}

@Composable
private fun BottomNavBar(current: MainTab, onSelect: (MainTab) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(p.navSurface.copy(alpha = if (p.dark) 0.94f else 0.98f))
            .border(1.dp, p.border, RoundedCornerShape(26.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        MainTab.entries.forEach { item ->
            val selected = item == current
            val label = when (item) {
                MainTab.ALARMS -> s.tabAlarms
                MainTab.TOOLS -> s.tabTools
                MainTab.STATISTICS -> s.tabStatistics
                MainTab.ACHIEVEMENTS -> s.tabAchievements
                MainTab.SETTINGS -> s.tabSettings
            }
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1.18f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "tabScale"
            )
            val indicatorWidth by animateFloatAsState(
                targetValue = if (selected) 18f else 0f,
                animationSpec = tween(220, easing = FastOutSlowInEasing),
                label = "tabIndicator"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (selected) p.accentSoft else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = label,
                    tint = if (selected) p.accent else p.textMuted,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) p.accent else p.textMuted,
                    maxLines = 1
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .width(indicatorWidth.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(50))
                        .background(p.accent)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddAlarmFab(onClick: () -> Unit, onLongClick: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val infiniteTransition = rememberInfiniteTransition(label = "fab")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation =  tween(1600, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "pulse"
    )
    Box(
        modifier = Modifier
            .size(62.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(p.accent, Color(0xFF7C5CFF))))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .combinedClickable(
                onClick = { onClick() },
                onLongClick = { onLongClick() },
            )
            .graphicsLayer {
                scaleX = pulseScale
                scaleY = pulseScale
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = s.addAlarm,
            tint = Color.White,
            modifier = Modifier.size(30.dp)
        )
    }
}

@Composable
private fun QuickAlarmDialog(
    onDismiss: () -> Unit,
    onPick: (minutes: Int) -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val options = listOf(
        10 to s.quickInMinutes(10),
        30 to s.quickInMinutes(30),
        60 to s.quickInHours(1),
        120 to s.quickInHours(2)
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (p.dark) Color(0xFF1B1537) else Color.White,
        titleContentColor = p.text,
        textContentColor = p.textMuted,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Icon(Icons.Filled.Timer, contentDescription = null, tint = p.accent, modifier = Modifier.size(28.dp))
        },
        title = { Text(text = s.quickAlarmsTitle, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = s.quickAlarmsHint, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                Spacer(Modifier.height(2.dp))
                options.forEach { (minutes, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(p.cardStrong)
                            .border(1.dp, p.border, RoundedCornerShape(16.dp))
                            .clickable { onPick(minutes) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Alarm, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = p.text,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Filled.Add, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = s.cancel, color = p.textMuted, style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

private fun needsPermissionFix(context: Context): Boolean {
    val notificationsOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val exactOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() ?: true
    } else true
    val fullScreenOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.canUseFullScreenIntent() ?: true
    } else true
    return !notificationsOk || !exactOk || !fullScreenOk
}
