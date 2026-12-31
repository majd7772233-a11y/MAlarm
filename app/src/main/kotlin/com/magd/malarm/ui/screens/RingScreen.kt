package com.magd.malarm.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.ChallengeType
import com.magd.malarm.data.SuccessResult
import com.magd.malarm.data.TimeUtils
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.PrimaryButton
import com.magd.malarm.ui.SecondaryButton
import com.magd.malarm.ui.theme.LocalFontScale
import com.magd.malarm.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * Full-screen ringing surface. Shows the live clock, the challenge panel and the snooze action.
 * Calls [onSolve] once the challenge is completed and keeps the success summary until dismissed.
 */
@Composable
fun RingScreen(
    alarm: Alarm,
    isSnoozeSession: Boolean,
    firedAt: Long,
    settings: AppSettings,
    onSolve: (steps: Int) -> SuccessResult,
    onSnooze: () -> Unit,
    onDone: () -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var result by remember { mutableStateOf<SuccessResult?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var solvedAt by remember { mutableLongStateOf(0L) }
    // Drop the on-screen keyboard as soon as the challenge is solved so the success card is unobstructed.
    LaunchedEffect(result != null) {
        if (result != null) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    val clockText = remember(now, settings.use24Hour, s.arabic) {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        TimeUtils.formatClock(
            Alarm(hour = cal.get(Calendar.HOUR_OF_DAY), minute = cal.get(Calendar.MINUTE)),
            settings.use24Hour,
            s.arabic
        )
    }
    val defaultLabel = if (s.arabic) "منبه" else "Alarm"
    val label = alarm.label.ifBlank { defaultLabel }
    val clockScale = LocalFontScale.current.coerceAtMost(1.45f)

    val pulse = rememberInfiniteTransition(label = "ringPulse")
    val pulseScale by pulse.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val glowAlpha by pulse.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    val plainAlarm = alarm.challengeType == ChallengeType.NO_CHALLENGE

    val identityBlock: @Composable () -> Unit = {
        // ---------- Alarm identity ----------
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.accentSoft)
                    .border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Alarm, contentDescription = null, tint = p.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(text = label, style = MaterialTheme.typography.labelLarge, color = p.text, maxLines = 1)
            }
            if (isSnoozeSession) {
                Text(
                    text = s.ringSnoozedSession,
                    style = MaterialTheme.typography.labelMedium,
                    color = p.warning,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.warning.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        // ---------- Animated bell ----------
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .graphicsLayer {
                        scaleX = 1f + (glowAlpha - 0.18f)
                        scaleY = 1f + (glowAlpha - 0.18f)
                    }
                    .clip(CircleShape)
                    .background(p.accent.copy(alpha = glowAlpha * 0.45f))
            )
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(p.accent, Color(0xFF8B5CF6)))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = p.onAccent, modifier = Modifier.size(38.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = clockText,
            style = MaterialTheme.typography.displayLarge.copy(
                fontSize = (48f * clockScale).sp,
                lineHeight = (54f * clockScale).sp,
                fontWeight = FontWeight.ExtraBold
            ),
            color = p.text,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (plainAlarm) s.ringPlainHeader else s.ringHeader,
            style = MaterialTheme.typography.bodyMedium,
            color = p.textMuted,
            textAlign = TextAlign.Center
        )
    }

    val actionBlock: @Composable () -> Unit = {
        if (result == null) {
            if (plainAlarm) {
                // No challenge: a normal alarm dismissed with one Stop tap.
                PrimaryButton(
                    text = s.ringStopAlarm,
                    onClick = {
                        result = onSolve(0)
                        solvedAt = android.os.SystemClock.elapsedRealtime()
                    },
                    modifier = Modifier.fillMaxWidth().height(60.dp),
                    icon = Icons.Filled.StopCircle
                )
                Spacer(Modifier.height(16.dp))
            } else {
                // Once solved the challenge tree is removed from composition: disposing the answer
                // field releases focus and closes the soft keyboard before the success card appears.
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = p.card,
                    borderColor = p.border,
                    shape = RoundedCornerShape(28.dp),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    RingChallengePanel(
                        alarm = alarm,
                        arabic = s.arabic,
                        onSolved = { steps ->
                            result = onSolve(steps)
                            solvedAt = android.os.SystemClock.elapsedRealtime()
                        }
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            // ---------- Snooze ----------
            val snoozeLimitReached = alarm.maxSnoozes > 0 && alarm.snoozeCount >= alarm.maxSnoozes
            if (alarm.snoozeEnabled && !snoozeLimitReached) {
                SecondaryButton(
                    text = s.ringSnoozeMinutes(alarm.snoozeMinutes),
                    onClick = onSnooze,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    icon = Icons.Filled.Bedtime,
                    contentColor = p.text,
                    borderColor = p.border
                )
                Spacer(Modifier.height(8.dp))
                Text(text = s.ringSnoozeHint, style = MaterialTheme.typography.bodySmall, color = p.textMuted, textAlign = TextAlign.Center)
            } else {
                Text(
                    text = if (snoozeLimitReached) s.snoozeLimitReached else s.ringSnoozeDisabled,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.cardStrong)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Landscape phones and wide tablets get a two-column layout; portrait stays stacked.
        val landscape = maxWidth > maxHeight
        if (landscape) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { identityBlock() }
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .widthIn(max = 520.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { actionBlock() }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 16.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                identityBlock()
                Spacer(Modifier.height(18.dp))
                actionBlock()
            }
        }
    }

    val solved = result
    if (solved != null) {
        RingSuccessOverlay(
            result = solved,
            alarm = alarm,
            isSnoozeSession = isSnoozeSession,
            // Ignore an immediate IME "Done" key-up that could otherwise land on the
            // freshly composed primary button and skip the reward card.
            onDone = {
                if (android.os.SystemClock.elapsedRealtime() - solvedAt > 600L) onDone()
            }
        )
    }
}

@Composable
private fun RingSuccessOverlay(
    result: SuccessResult,
    alarm: Alarm,
    isSnoozeSession: Boolean,
    onDone: () -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.overlay)
            .pointerInput(Unit) {
                detectTapGestures { }
            }
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = Color(0xFF1B1537),
            borderColor = p.success.copy(alpha = 0.42f),
            shape = RoundedCornerShape(30.dp),
            contentPadding = PaddingValues(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(p.success.copy(alpha = 0.28f), p.accent.copy(alpha = 0.22f))
                            )
                        )
                        .border(1.dp, p.success.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = p.success,
                        modifier = Modifier.size(48.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = s.ringSuccessTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = s.ringSuccessSubtitle + " • " + alarm.label.ifBlank { if (s.arabic) "منبه" else "Alarm" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFCFC8E6),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.points.copy(alpha = 0.16f))
                        .border(1.dp, p.points.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = p.points, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = s.ringPointsEarned(result.pointsEarned),
                        style = MaterialTheme.typography.titleMedium,
                        color = p.points
                    )
                }

                if (result.unlockedIds.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.12f))
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = s.ringNewAchievements,
                        style = MaterialTheme.typography.titleSmall,
                        color = p.points,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    result.unlockedIds.forEach { id ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(p.points.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.EmojiEvents,
                                    contentDescription = null,
                                    tint = p.points,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = s.achievementTitle(id),
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                PrimaryButton(
                    text = s.ringClose,
                    onClick = onDone,
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.CheckCircle
                )
            }
        }
    }
}
