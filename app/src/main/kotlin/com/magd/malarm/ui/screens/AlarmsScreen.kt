package com.magd.malarm.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magd.malarm.alarm.AlarmScheduler
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AppState
import com.magd.malarm.data.ProgressCalculator
import com.magd.malarm.data.TimeUtils
import com.magd.malarm.ui.animateEntrance
import com.magd.malarm.ui.AppSwitch
import com.magd.malarm.ui.CircleProgress
import com.magd.malarm.ui.EmptyState
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.IconActionButton
import com.magd.malarm.ui.LevelPill
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.ScreenHeader
import com.magd.malarm.ui.SectionHeader
import com.magd.malarm.ui.SecondaryButton
import com.magd.malarm.ui.categoryColor
import com.magd.malarm.ui.categoryIcon
import com.magd.malarm.ui.challengeIcon
import com.magd.malarm.ui.theme.LocalPalette
import kotlin.math.roundToInt

@Composable
fun AlarmsScreen(
    state: AppState,
    now: Long,
    showPermissionBanner: Boolean,
    onNewAlarm: () -> Unit,
    onEditAlarm: (Int) -> Unit,
    onToggleAlarm: (Int, Boolean) -> Unit,
    onDuplicateAlarm: (Int) -> Unit,
    onSkipNext: (Int) -> Unit,
    onDeleteAlarm: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    onCreateFromTemplate: (com.magd.malarm.data.AlarmTemplate) -> Unit = {}
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val settings = state.settings
    val summary = remember(state.progress) { ProgressCalculator.evaluate(state.progress) }
    val level = ProgressCalculator.levelFor(state.progress.points)
    val context = androidx.compose.ui.platform.LocalContext.current
    val snoozeScheduler = remember(context) {
        AlarmScheduler(context, com.magd.malarm.data.AlarmRepository(context.applicationContext))
    }
    val nextPair = remember(state.alarms, now) {
        // Review 1.0.3 finding 6: the real next ring may be a pending snooze, not the
        // next regular occurrence (e.g. snoozed 5 min vs a tomorrow repeating alarm).
        state.alarms
            .flatMap { alarm ->
                val candidates = mutableListOf<Pair<Alarm, Long>>()
                if (!com.magd.malarm.data.ProfilePolicy.isActive(alarm.profileId, settings.activeProfileId)) {
                    return@flatMap candidates
                }
                if (alarm.enabled && !alarm.skipNext) {
                    AlarmScheduler.computeNextTrigger(alarm, now)?.let { candidates += alarm to it }
                }
                snoozeScheduler.snoozeTrigger(alarm)?.let { candidates += alarm to it }
                candidates
            }
            .minByOrNull { it.second }
    }
    val scrollState = rememberScrollState()
    var templatesOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 150.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        // Wide screens (tablets / landscape phones): cap the reading width and lay alarm cards
        // out in two columns instead of stretching one tall narrow column across the display.
        val wide = maxWidth >= 720.dp
        Column(modifier = Modifier.widthIn(max = if (wide) 980.dp else 640.dp)) {
        ScreenHeader(
            title = s.homeGreeting,
            subtitle = s.tagline,
            trailing = { LevelPill(level) }
        )
        Spacer(Modifier.height(18.dp))

        NextAlarmCard(
            alarm = nextPair?.first,
            triggerAt = nextPair?.second,
            now = now,
            use24Hour = settings.use24Hour
        )

        Spacer(Modifier.height(12.dp))
        PointsCard(
            points = state.progress.points,
            level = level,
            progress = ProgressCalculator.levelProgress(state.progress.points),
            remainingToNext = ProgressCalculator.pointsToNextLevel(state.progress.points)
        )

        if (showPermissionBanner) {
            Spacer(Modifier.height(12.dp))
            PermissionBanner(onOpenSettings)
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(
            title = s.alarmsTitle,
            icon = Icons.Filled.AccessTime,
            trailingText = s.alarmCount(state.alarms.size)
        )
        Spacer(Modifier.height(10.dp))
        SecondaryButton(
            text = s.templatesTitle,
            onClick = { templatesOpen = true },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.ContentCopy,
            contentColor = p.accent,
            borderColor = p.accent.copy(alpha = 0.45f)
        )
        Spacer(Modifier.height(12.dp))

        if (state.alarms.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Alarm,
                title = s.emptyAlarmsTitle,
                body = s.emptyAlarmsBody,
                action = {
                    SecondaryButton(
                        text = s.addAlarm,
                        onClick = onNewAlarm,
                        icon = Icons.Filled.Add,
                        contentColor = p.accent,
                        borderColor = p.accent.copy(alpha = 0.45f)
                    )
                }
            )
        } else {
            val sorted = remember(state.alarms) { state.alarms.sortedWith(compareBy<Alarm> { it.hour * 60 + it.minute }.thenBy { it.id }) }
            val rows = if (wide) sorted.chunked(2) else sorted.map { listOf(it) }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { rowIndex, rowAlarms ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowAlarms.forEachIndexed { colIndex, alarm ->
                            val animDelay = (rowIndex * 2 + colIndex) * 60
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .animateEntrance(delayMs = animDelay, slideDistance = 24.dp)
                            ) {
                                AlarmCard(
                                    alarm = alarm,
                                    use24Hour = settings.use24Hour,
                                    now = now,
                                    activeProfileId = settings.activeProfileId,
                                    profileName = state.profiles.firstOrNull {
                                        it.id == com.magd.malarm.data.ProfilePolicy.effectiveId(alarm.profileId)
                                    }?.name,
                                    onEdit = { onEditAlarm(alarm.id) },
                                    onToggle = { onToggleAlarm(alarm.id, it) },
                                    onDuplicate = { onDuplicateAlarm(alarm.id) },
                                    onSkipNext = { onSkipNext(alarm.id) },
                                    onDelete = { onDeleteAlarm(alarm.id) }
                                )
                            }
                        }
                        if (wide && rowAlarms.size < 2) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        }
    }

    if (templatesOpen) {
        TemplatesDialog(
            arabic = s.arabic,
            onDismiss = { templatesOpen = false },
            onPick = { template ->
                templatesOpen = false
                onCreateFromTemplate(template)
            }
        )
    }
}

@Composable
private fun TemplatesDialog(
    arabic: Boolean,
    onDismiss: () -> Unit,
    onPick: (com.magd.malarm.data.AlarmTemplate) -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (p.dark) Color(0xFF1D1738) else Color.White,
        title = {
            Column {
                Text(s.templatesTitle, style = MaterialTheme.typography.titleLarge, color = p.text)
                Spacer(Modifier.height(4.dp))
                Text(s.templatesHint, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                com.magd.malarm.data.AlarmTemplates.all.forEach { template ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.cardStrong)
                            .clickable { onPick(template) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = template.name(arabic),
                                style = MaterialTheme.typography.titleSmall,
                                color = p.text
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = template.description(arabic),
                                style = MaterialTheme.typography.bodySmall,
                                color = p.textMuted
                            )
                        }
                        Icon(Icons.Filled.Add, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(s.cancel, color = p.textMuted, style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
private fun NextAlarmCard(
    alarm: Alarm?,
    triggerAt: Long?,
    now: Long,
    use24Hour: Boolean
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    GlassCard(
        containerColor = p.accentSoft,
        borderColor = p.accent.copy(alpha = 0.32f),
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(p.accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = p.accent, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(text = s.nextAlarm, style = MaterialTheme.typography.labelMedium, color = p.textMuted)
                Spacer(Modifier.height(2.dp))
                if (alarm != null && triggerAt != null) {
                    Text(
                        text = TimeUtils.formatClock(alarm, use24Hour, s.arabic),
                        style = MaterialTheme.typography.headlineMedium,
                        color = p.text,
                        maxLines = 1
                    )
                } else {
                    Text(
                        text = s.noUpcomingAlarm,
                        style = MaterialTheme.typography.titleMedium,
                        color = p.text,
                        maxLines = 2
                    )
                }
            }
            if (alarm != null && triggerAt != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = s.afterDuration(TimeUtils.formatCountdown(triggerAt - now, s.arabic)),
                        style = MaterialTheme.typography.labelMedium,
                        color = p.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(p.accent.copy(alpha = 0.16f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = alarm.label.ifBlank { if (s.arabic) "منبه" else "Alarm" },
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PointsCard(
    points: Int,
    level: Int,
    progress: Float,
    remainingToNext: Int
) {
    val p = LocalPalette.current
    val s = LocalStrings.current

    // Animated points counter
    val animatedPoints = animateFloatAsState(
        targetValue = points.toFloat(),
        animationSpec = tween(1000, easing = FastOutSlowInEasing),
        label = "pointsCounter"
    )
    val animatedProgress = animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(800, easing = FastOutSlowInEasing),
        label = "progressAnim"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "pointsCard")
    val starPulse by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation =  tween(1500, easing = FastOutSlowInEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "starPulse"
    )

    GlassCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = p.points,
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer { scaleX = starPulse; scaleY = starPulse }
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(text = s.pointsCardTitle, style = MaterialTheme.typography.labelMedium, color = p.textMuted)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = animatedPoints.value.roundToInt().toString(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = p.points
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.pointsUnit,
                        style = MaterialTheme.typography.bodyMedium,
                        color = p.textMuted,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${s.level(level)} • ${s.levelTitle(level)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = p.text
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (remainingToNext > 0) s.pointsToNext(remainingToNext) else s.maxLevel,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textMuted
                )
            }
            Spacer(Modifier.width(12.dp))
            CircleProgress(
                progress = animatedProgress.value,
                modifier = Modifier.size(76.dp),
                strokeWidth = 7.dp,
                color = if (animatedProgress.value >= 1f) p.points else p.accent,
                trackColor = p.border
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${(animatedProgress.value * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = p.text
                    )
                    Text(
                        text = "L${level}",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(onOpenSettings: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    GlassCard(
        containerColor = p.warning.copy(alpha = 0.12f),
        borderColor = p.warning.copy(alpha = 0.42f),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = onOpenSettings
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = p.warning, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = s.permissionBannerTitle,
                style = MaterialTheme.typography.labelMedium,
                color = p.text,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = s.permissionBannerAction,
                style = MaterialTheme.typography.labelLarge,
                color = p.accent
            )
        }
    }
}

@Composable
private fun AlarmCard(
    alarm: Alarm,
    use24Hour: Boolean,
    now: Long,
    activeProfileId: String = com.magd.malarm.data.RoutineProfile.DEFAULT_ID,
    profileName: String? = null,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDuplicate: () -> Unit,
    onSkipNext: () -> Unit,
    onDelete: () -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var menuOpen by remember { mutableStateOf(false) }
    val catColor = categoryColor(alarm.categoryType)
    val timeColor = if (alarm.enabled) p.text else p.textMuted
    val defaultLabel = if (s.arabic) "منبه" else "Alarm"
    val label = alarm.label.ifBlank { defaultLabel }
    val profileActive = com.magd.malarm.data.ProfilePolicy.isActive(alarm.profileId, activeProfileId)
    val nextTrigger = remember(alarm, now) {
        if (alarm.enabled && !alarm.skipNext && profileActive) {
            AlarmScheduler.computeNextTrigger(alarm, now)
        } else null
    }
    val countdownText = nextTrigger?.let { s.afterDuration(TimeUtils.formatCountdown(it - now, s.arabic)) }

    GlassCard(
        onClick = onEdit,
        containerColor = if (alarm.enabled) p.card else p.card.copy(alpha = p.card.alpha * 0.6f),
        contentPadding = PaddingValues(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(catColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(categoryIcon(alarm.categoryType), contentDescription = s.categoryName(alarm.categoryType), tint = catColor, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = TimeUtils.formatClock(alarm, use24Hour, s.arabic),
                    style = MaterialTheme.typography.headlineLarge,
                    color = timeColor,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (alarm.enabled) p.text else p.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            AppSwitch(
                checked = alarm.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
            Box {
                IconActionButton(
                    icon = Icons.Filled.MoreVert,
                    contentDescription = s.deleteAlarm,
                    onClick = { menuOpen = true },
                    background = Color.Transparent,
                    tint = p.textMuted,
                    size = 48.dp
                )
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    containerColor = if (p.dark) Color(0xFF221B44) else Color.White
                ) {
                    DropdownMenuItem(
                        text = { Text(s.duplicateAlarm, style = MaterialTheme.typography.bodyMedium, color = p.text) },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = p.textMuted, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            menuOpen = false
                            onDuplicate()
                        }
                    )
                    if (alarm.isRepeating) {
                        DropdownMenuItem(
                            text = { Text(s.skipNext, style = MaterialTheme.typography.bodyMedium, color = p.text) },
                            leadingIcon = { Icon(Icons.Filled.SkipNext, contentDescription = null, tint = p.textMuted, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                menuOpen = false
                                onSkipNext()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(s.deleteAlarm, style = MaterialTheme.typography.bodyMedium, color = p.danger) },
                        leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = p.danger, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.accentSoft)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(challengeIcon(alarm.challengeType), contentDescription = null, tint = p.accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = s.challengeName(alarm.challengeType),
                    style = MaterialTheme.typography.labelSmall,
                    color = p.accent,
                    maxLines = 1
                )
            }
            if (countdownText != null) {
                Text(
                    text = countdownText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (alarm.enabled) p.accent else p.textMuted,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (alarm.enabled) p.accentSoft else p.cardStrong)
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
            Text(
                text = "${s.repeatSummary(alarm.repeatDays)} • ${s.difficultyName(alarm.difficultyLevel)}",
                style = MaterialTheme.typography.bodySmall,
                color = p.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (alarm.snoozeEnabled) {
                Text(
                    text = s.snoozeMinutesShort(alarm.snoozeMinutes),
                    style = MaterialTheme.typography.labelSmall,
                    color = p.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.cardStrong)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        if (!profileActive) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = s.profileInactive(profileName ?: s.alarmProfileTitle),
                style = MaterialTheme.typography.labelSmall,
                color = p.warning,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.warning.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        if (alarm.skipNext) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SkipNext, contentDescription = null, tint = p.warning, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(text = s.skipNextOn, style = MaterialTheme.typography.labelSmall, color = p.warning)
            }
        }
        if (!alarm.enabled) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = s.alarmOff,
                style = MaterialTheme.typography.labelSmall,
                color = p.textMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.cardStrong)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(p.border.copy(alpha = 0.5f))
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = s.categoryName(alarm.categoryType),
                style = MaterialTheme.typography.labelSmall,
                color = catColor
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = s.challengeHint(alarm.challengeType),
                style = MaterialTheme.typography.bodySmall,
                color = p.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
