package com.magd.malarm.ui.screens

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.TimeUtils
import com.magd.malarm.tools.SleepSuggestion
import com.magd.malarm.tools.StopwatchState
import com.magd.malarm.tools.TimerState
import com.magd.malarm.tools.ToolMath
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.IconActionButton
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.PrimaryButton
import com.magd.malarm.ui.ScreenHeader
import com.magd.malarm.ui.SecondaryButton
import com.magd.malarm.ui.SectionHeader
import com.magd.malarm.ui.SegmentedOptions
import com.magd.malarm.ui.SelectChip
import com.magd.malarm.ui.theme.LocalFontScale
import com.magd.malarm.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import java.util.Calendar

private enum class ToolPage { STOPWATCH, TIMER, SLEEP }
private enum class SleepMode { WAKE_AT, SLEEP_NOW }

/**
 * Tools hub with a precision stopwatch, a countdown timer that alerts app-wide, and a sleep
 * planner that hands suggested bedtimes/wake times to the alarm editor.
 */
@Composable
fun ToolsScreen(
    stopwatch: StopwatchState,
    timer: TimerState,
    settings: AppSettings,
    onCreateAlarmAt: (hour: Int, minute: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    var page by rememberSaveable { mutableStateOf(ToolPage.STOPWATCH) }

    // Live clock that drives stopwatch centiseconds and timer countdown.
    var clockMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(stopwatch.running, timer.running) {
        while (stopwatch.running || timer.running) {
            clockMs = System.currentTimeMillis()
            delay(16)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 120.dp)
    ) {
        ScreenHeader(title = s.toolsTitle, subtitle = s.toolsSubtitle)
        Spacer(Modifier.height(16.dp))
        SegmentedOptions(
            options = ToolPage.entries.toList(),
            selected = page,
            label = {
                when (it) {
                    ToolPage.STOPWATCH -> s.toolStopwatch
                    ToolPage.TIMER -> s.toolTimer
                    ToolPage.SLEEP -> s.toolSleep
                }
            },
            onSelect = { page = it }
        )
        Spacer(Modifier.height(16.dp))
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically { it / 14 }) togetherWith
                    (fadeOut(tween(150)) + slideOutVertically { -it / 14 })
            },
            label = "tool_page"
        ) { current ->
            Column(modifier = Modifier.fillMaxWidth()) {
                when (current) {
                    ToolPage.STOPWATCH -> StopwatchPage(stopwatch, clockMs)
                    ToolPage.TIMER -> TimerPage(timer, clockMs)
                    ToolPage.SLEEP -> SleepPage(
                        settings = settings,
                        onCreateAlarmAt = onCreateAlarmAt
                    )
                }
            }
        }
    }
}

@Composable
private fun StopwatchPage(state: StopwatchState, clockMs: Long) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    // Reading clockMs forces recomposition every frame while running
    val elapsed = state.elapsedMs() + 0L * clockMs
    val fraction = ((elapsed % 60_000L).toFloat() / 60_000f).coerceIn(0f, 1f)
    val fontScale = LocalFontScale.current.coerceAtMost(1.2f)

    // Animations
    val infiniteTransition = rememberInfiniteTransition(label = "stopwatch")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation =  tween(1000, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val progressAnim = animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(100, easing = FastOutSlowInEasing),
        label = "progress"
    )
    val timeScale by animateFloatAsState(
        targetValue = if (state.running) 1.02f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "timeScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(250.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 12.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(
                    color = p.cardStrong,
                    radius = radius,
                    center = center,
                    style = Stroke(width = stroke)
                )
                val animFraction = progressAnim.value
                if (animFraction > 0f) {
                    drawArc(
                        color = p.accent.copy(alpha = 0.22f),
                        startAngle = -90f,
                        sweepAngle = 360f * animFraction,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = stroke + 8.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = p.accent,
                        startAngle = -90f,
                        sweepAngle = 360f * animFraction,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Animated time text with subtle scale pulse when running
                Text(
                    text = ToolMath.formatStopwatch(elapsed),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = (36f * fontScale * timeScale).sp,
                        lineHeight = (42f * fontScale).sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = p.text,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        state.running -> s.timerRunning
                        state.hasElapsed -> s.timerPaused
                        else -> s.timerReady
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.running) p.accent else p.textMuted
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PrimaryButton(
            text = when {
                state.running -> s.stopwatchPause
                state.hasElapsed -> s.stopwatchResume
                else -> s.stopwatchStart
            },
            onClick = { if (state.running) state.pause() else state.start() },
            modifier = Modifier.weight(1f),
            icon = if (state.running) Icons.Filled.Pause else Icons.Filled.PlayArrow
        )
        SecondaryButton(
            text = s.stopwatchLap,
            onClick = { state.lap() },
            modifier = Modifier.weight(1f),
            enabled = state.hasElapsed,
            icon = Icons.Filled.Flag,
            contentColor = p.accent,
            borderColor = p.accent.copy(alpha = 0.45f)
        )
    }
    Spacer(Modifier.height(10.dp))
    SecondaryButton(
        text = s.stopwatchReset,
        onClick = { state.reset() },
        modifier = Modifier.fillMaxWidth(),
        enabled = state.hasElapsed,
        icon = Icons.Filled.Refresh,
        contentColor = p.text,
        borderColor = p.border
    )

    Spacer(Modifier.height(20.dp))
    SectionHeader(title = s.stopwatchLapsTitle, icon = Icons.Filled.Flag)
    Spacer(Modifier.height(8.dp))
    GlassCard(contentPadding = PaddingValues(14.dp)) {
        val laps = state.laps
        if (laps.isEmpty()) {
            Text(
                text = s.stopwatchNoLaps,
                style = MaterialTheme.typography.bodyMedium,
                color = p.textMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        } else {
            laps.indices.reversed().forEach { index ->
                val total = laps[index]
                val split = total - (if (index > 0) laps[index - 1] else 0L)
                if (index != laps.lastIndex) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(p.border.copy(alpha = 0.6f))
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(p.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = p.accent
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = s.stopwatchLapLabel(index + 1),
                            style = MaterialTheme.typography.titleSmall,
                            color = p.text
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${s.stopwatchLapSplit} ${ToolMath.formatStopwatch(split)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textMuted
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = ToolMath.formatStopwatch(total),
                            style = MaterialTheme.typography.titleSmall,
                            color = p.accent
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = s.stopwatchLapTotal,
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textMuted
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerPage(state: TimerState, clockMs: Long) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    // Reading clockMs forces recomposition every frame while running
    val remaining = state.remainingMs() + 0L * clockMs
    val progress = ToolMath.timerProgress(remaining, state.durationMs)
    val urgent = remaining in 1..10_000L && state.durationMs > 10_000L && (state.running || state.isPausedMidway)
    val ringColor = if (urgent) p.danger else p.accent
    val fontScale = LocalFontScale.current.coerceAtMost(1.2f)
    val status = when {
        state.running -> s.timerRunning
        state.finished -> s.timerFinishedTitle
        state.isPausedMidway -> s.timerPaused
        else -> s.timerReady
    }

    // Animations
    val infiniteTransition = rememberInfiniteTransition(label = "timer")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation =  tween(800, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val progressAnim = animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(100, easing = FastOutSlowInEasing),
        label = "progress"
    )
    val timeScale by animateFloatAsState(
        targetValue = if (state.running) 1.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "timeScale"
    )
    val iconRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation =  tween(2000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "iconRotation"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(modifier = Modifier.size(250.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 12.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = (size.minDimension - stroke) / 2f
                drawCircle(
                    color = p.cardStrong,
                    radius = radius,
                    center = center,
                    style = Stroke(width = stroke)
                )
                val animProgress = progressAnim.value
                if (animProgress > 0f) {
                    drawArc(
                        color = ringColor.copy(alpha = 0.22f),
                        startAngle = -90f,
                        sweepAngle = 360f * animProgress,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = stroke + 8.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * animProgress,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = Size(radius * 2f, radius * 2f),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Rotating timer icon when running
                Icon(
                    imageVector = Icons.Filled.Timer,
                    contentDescription = null,
                    tint = ringColor,
                    modifier = Modifier
                        .size(28.dp)
                        .graphicsLayer {
                            rotationZ = if (state.running) iconRotation else 0f
                            scaleX = if (state.running) pulseScale else 1f
                            scaleY = if (state.running) pulseScale else 1f
                        }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = ToolMath.formatTimer(remaining),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = (38f * fontScale * timeScale).sp,
                        lineHeight = (44f * fontScale).sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = p.text,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.running) ringColor else p.textMuted
                )
            }
        }
    }

    Spacer(Modifier.height(12.dp))

    Text(
        text = s.timerPresetsTitle,
        style = MaterialTheme.typography.titleSmall,
        color = p.text
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(1, 3, 5, 10, 15, 25).forEach { minutes ->
            val duration = minutes * 60_000L
            SelectChip(
                label = s.timerPresetLabel(minutes),
                selected = state.durationMs == duration,
                onClick = { state.setDuration(duration) },
                enabled = !state.running
            )
        }
    }

    Spacer(Modifier.height(14.dp))
    GlassCard(contentPadding = PaddingValues(14.dp)) {
        Text(
            text = s.timerCustomTitle,
            style = MaterialTheme.typography.titleSmall,
            color = p.text
        )
        Spacer(Modifier.height(10.dp))
        val totalSeconds = (state.durationMs / 1000L).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StepperBlock(
                label = s.timerUnitMinutes,
                value = minutes.toString(),
                enabled = !state.running,
                modifier = Modifier.weight(1f),
                onMinus = {
                    if (minutes > 0) state.setDuration(((minutes - 1) * 60 + seconds) * 1000L)
                },
                onPlus = {
                    if (minutes < 180) state.setDuration(((minutes + 1) * 60 + seconds) * 1000L)
                }
            )
            StepperBlock(
                label = s.timerUnitSeconds,
                value = seconds.toString().padStart(2, '0'),
                enabled = !state.running,
                modifier = Modifier.weight(1f),
                onMinus = {
                    val next = (seconds - 5).coerceAtLeast(0)
                    state.setDuration((minutes * 60 + next) * 1000L)
                },
                onPlus = {
                    val next = (seconds + 5).coerceAtMost(59)
                    state.setDuration((minutes * 60 + next) * 1000L)
                }
            )
        }
    }

    Spacer(Modifier.height(14.dp))
    PrimaryButton(
        text = when {
            state.running -> s.timerPause
            state.hasProgress -> s.timerResume
            else -> s.timerStart
        },
        onClick = { if (state.running) state.pause() else state.start() },
        modifier = Modifier.fillMaxWidth(),
        enabled = state.running || state.remainingMs() > 0L,
        icon = if (state.running) Icons.Filled.Pause else Icons.Filled.PlayArrow
    )
    Spacer(Modifier.height(10.dp))
    SecondaryButton(
        text = s.timerReset,
        onClick = { state.reset() },
        modifier = Modifier.fillMaxWidth(),
        enabled = state.hasProgress,
        icon = Icons.Filled.Refresh,
        contentColor = p.text,
        borderColor = p.border
    )
}

@Composable
private fun StepperBlock(
    label: String,
    value: String,
    enabled: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(p.cardStrong)
            .border(1.dp, p.border, RoundedCornerShape(16.dp))
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = p.textMuted,
            maxLines = 1
        )
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconActionButton(
                icon = Icons.Filled.Remove,
                contentDescription = "-",
                onClick = onMinus,
                enabled = enabled,
                size = 34.dp,
                tint = p.text,
                background = p.card
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = p.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 42.dp)
            )
            IconActionButton(
                icon = Icons.Filled.Add,
                contentDescription = "+",
                onClick = onPlus,
                enabled = enabled,
                size = 34.dp,
                tint = p.text,
                background = p.card
            )
        }
    }
}

@Composable
private fun SleepPage(
    settings: AppSettings,
    onCreateAlarmAt: (hour: Int, minute: Int) -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var mode by rememberSaveable { mutableStateOf(SleepMode.WAKE_AT) }
    var wakeHour by rememberSaveable { mutableIntStateOf(7) }
    var wakeMinute by rememberSaveable { mutableIntStateOf(0) }
    var nowMinute by remember { mutableIntStateOf(currentMinuteOfDay()) }
    var showTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMinute = currentMinuteOfDay()
            delay(20_000)
        }
    }

    val wakeMinuteOfDay = ToolMath.minuteOfDay(wakeHour, wakeMinute)
    val suggestions: List<SleepSuggestion> = if (mode == SleepMode.WAKE_AT) {
        ToolMath.suggestedBedtimes(wakeMinuteOfDay)
    } else {
        ToolMath.suggestedWakeTimes(nowMinute)
    }

    // Animations
    val infiniteTransition = rememberInfiniteTransition(label = "sleep")
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.3f,
        targetValue = 0.6f,
        animationSpec = infiniteRepeatable(
            animation =  tween(2000, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "glowPulse"
    )
    val cardElevation by animateFloatAsState(
        targetValue = if (mode == SleepMode.WAKE_AT) 8f else 4f,
        animationSpec = tween(400, easing = FastOutSlowInEasing),
        label = "cardElevation"
    )

    SegmentedOptions(
        options = SleepMode.entries.toList(),
        selected = mode,
        label = { if (it == SleepMode.WAKE_AT) s.sleepModeWakeAt else s.sleepModeSleepNow },
        onSelect = { mode = it }
    )

    Spacer(Modifier.height(14.dp))
    GlassCard(
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .graphicsLayer { shadowElevation = cardElevation }
    ) {
        if (mode == SleepMode.WAKE_AT) {
            Text(
                text = s.sleepWakeTimeTitle,
                style = MaterialTheme.typography.titleSmall,
                color = p.textMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            // Tap the time to open a proper time picker dialog
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentSize(Alignment.Center)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showTimePicker = true }
                    )
                    .padding(vertical = 8.dp)
                    .graphicsLayer {
                        scaleX = 1f + (glowPulse - 0.3f) * 0.05f
                        scaleY = 1f + (glowPulse - 0.3f) * 0.05f
                    }
            ) {
                Text(
                    text = TimeUtils.formatClock(
                        Alarm(hour = wakeHour, minute = wakeMinute),
                        settings.use24Hour,
                        s.arabic
                    ),
                    style = MaterialTheme.typography.displaySmall,
                    color = p.accent.copy(alpha = 0.85f + glowPulse * 0.15f),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
            // Subtle hint
            Text(
                text = s.sleepTapToChange,
                style = MaterialTheme.typography.labelSmall,
                color = p.textMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            // Keep steppers for fine adjustment
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StepperBlock(
                    label = s.sleepHourLabel,
                    value = wakeHour.toString().padStart(2, '0'),
                    enabled = true,
                    modifier = Modifier.weight(1f),
                    onMinus = { wakeHour = (wakeHour + 23) % 24 },
                    onPlus = { wakeHour = (wakeHour + 1) % 24 }
                )
                StepperBlock(
                    label = s.sleepMinuteLabel,
                    value = wakeMinute.toString().padStart(2, '0'),
                    enabled = true,
                    modifier = Modifier.weight(1f),
                    onMinus = { wakeMinute = (wakeMinute + 55) % 60 },
                    onPlus = { wakeMinute = (wakeMinute + 5) % 60 }
                )
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(
                text = s.sleepSetWakeAlarm,
                onClick = { onCreateAlarmAt(wakeHour, wakeMinute) },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Alarm
            )
        } else {
            Text(
                text = s.sleepNowLabel,
                style = MaterialTheme.typography.titleSmall,
                color = p.textMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = formatMinuteOfDay(nowMinute, settings.use24Hour, s.arabic),
                style = MaterialTheme.typography.displaySmall,
                color = p.accent,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = s.sleepHint,
                style = MaterialTheme.typography.bodySmall,
                color = p.textMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
        }
    }

    // Time Picker Dialog (same as AlarmEditor)
    if (showTimePicker) {
        AlarmTimePickerDialog(
            initialHour = wakeHour,
            initialMinute = wakeMinute,
            is24Hour = settings.use24Hour,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                wakeHour = h
                wakeMinute = m
                showTimePicker = false
            }
        )
    }

    Spacer(Modifier.height(18.dp))
    SectionHeader(
        title = if (mode == SleepMode.WAKE_AT) s.sleepBedSuggestionsTitle else s.sleepWakeSuggestionsTitle,
        icon = if (mode == SleepMode.WAKE_AT) Icons.Filled.Bedtime else Icons.Filled.Alarm
    )
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        suggestions.forEach { suggestion ->
            val hour = ToolMath.hourOf(suggestion.minuteOfDay)
            val minute = ToolMath.minuteOf(suggestion.minuteOfDay)
            val timeText = TimeUtils.formatClock(
                Alarm(hour = hour, minute = minute),
                settings.use24Hour,
                s.arabic
            )
            GlassCard(
                onClick = {
                    val alarmMinute = ToolMath.sleepAlarmMinuteOfDay(
                        sleepNow = mode == SleepMode.SLEEP_NOW,
                        chosenWakeMinuteOfDay = wakeMinuteOfDay,
                        suggestionMinuteOfDay = suggestion.minuteOfDay
                    )
                    onCreateAlarmAt(ToolMath.hourOf(alarmMinute), ToolMath.minuteOf(alarmMinute))
                },
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (mode == SleepMode.WAKE_AT) Icons.Filled.Bedtime else Icons.Filled.Alarm,
                            contentDescription = null,
                            tint = p.accent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.titleLarge,
                            color = p.text,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = s.sleepCycleLabel(suggestion.cycles),
                            style = MaterialTheme.typography.bodySmall,
                            color = p.textMuted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = s.sleepSetAlarm,
                            style = MaterialTheme.typography.labelSmall,
                            color = p.accent,
                            maxLines = 1
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.Alarm,
                            contentDescription = null,
                            tint = p.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
    if (mode == SleepMode.WAKE_AT) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = s.sleepHint,
            style = MaterialTheme.typography.bodySmall,
            color = p.textMuted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun TimerFinishedDialog(onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        runCatching {
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null) {
                val pattern = longArrayOf(0L, 400L, 200L, 400L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                }
            }
        }
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 90) }.getOrNull()
        if (tone != null) {
            try {
                repeat(3) {
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 260)
                    delay(520)
                }
            } finally {
                runCatching { tone.release() }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (p.dark) Color(0xFF1D1738) else Color.White,
        titleContentColor = p.text,
        textContentColor = p.textMuted,
        shape = RoundedCornerShape(28.dp),
        icon = {
            Icon(
                imageVector = Icons.Filled.Timer,
                contentDescription = null,
                tint = p.accent,
                modifier = Modifier.size(30.dp)
            )
        },
        title = { Text(text = s.timerFinishedTitle, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text = s.timerFinishedBody, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = s.timerDismiss, color = p.accent, style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

private fun currentMinuteOfDay(): Int {
    val cal = Calendar.getInstance()
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
}

private fun formatMinuteOfDay(minuteOfDay: Int, use24Hour: Boolean, arabic: Boolean): String =
    TimeUtils.formatClock(
        Alarm(hour = ToolMath.hourOf(minuteOfDay), minute = ToolMath.minuteOf(minuteOfDay)),
        use24Hour,
        arabic
    )
