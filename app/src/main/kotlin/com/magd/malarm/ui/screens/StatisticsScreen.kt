package com.magd.malarm.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.magd.malarm.data.AppState
import com.magd.malarm.data.DailyStat
import com.magd.malarm.data.ProgressCalculator
import com.magd.malarm.data.TimeUtils
import com.magd.malarm.ui.animateEntrance
import com.magd.malarm.ui.CircleProgress
import com.magd.malarm.ui.EmptyState
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.LevelPill
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.ScreenHeader
import com.magd.malarm.ui.SectionHeader
import com.magd.malarm.ui.StatCard
import com.magd.malarm.ui.theme.LocalPalette
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun StatisticsScreen(
    state: AppState,
    now: Long = System.currentTimeMillis(),
    history: List<com.magd.malarm.data.AlarmEvent> = emptyList()
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val progress = state.progress
    val summary = remember(progress, now) { ProgressCalculator.evaluate(progress, TimeUtils.dateKey(now)) }
    val level = ProgressCalculator.levelFor(progress.points)
    val levelProgress = ProgressCalculator.levelProgress(progress.points)
    val remaining = ProgressCalculator.pointsToNextLevel(progress.points)
    val weekly = remember(progress, now, s.arabic) { buildWeekly(progress.stats, now) { s.dayLetter(it) } }
    val weeklyMax = weekly.maxOfOrNull { it.stat?.successes ?: 0 } ?: 0
    val hasAnyData = summary.totalFired > 0 || summary.totalSuccesses > 0 || progress.points > 0

    // Animated counters
    val animTotalFired = animateFloatAsState(targetValue = summary.totalFired.toFloat(), animationSpec = tween(800, easing = FastOutSlowInEasing))
    val animTotalSuccesses = animateFloatAsState(targetValue = summary.totalSuccesses.toFloat(), animationSpec = tween(800, easing = FastOutSlowInEasing))
    val animTotalSteps = animateFloatAsState(targetValue = summary.totalSteps.toFloat(), animationSpec = tween(800, easing = FastOutSlowInEasing))
    val animTotalSnoozes = animateFloatAsState(targetValue = summary.totalSnoozes.toFloat(), animationSpec = tween(800, easing = FastOutSlowInEasing))
    val animSuccessRate = animateFloatAsState(targetValue = summary.successRate, animationSpec = tween(1000, easing = FastOutSlowInEasing))
    val animPoints = animateFloatAsState(targetValue = progress.points.toFloat(), animationSpec = tween(1000, easing = FastOutSlowInEasing))
    val animLevelProgress = animateFloatAsState(targetValue = levelProgress, animationSpec = tween(1000, easing = FastOutSlowInEasing))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 120.dp)
    ) {
        ScreenHeader(
            title = s.statisticsTitle,
            subtitle = s.statisticsSubtitle,
            trailing = { LevelPill(level) }
        )
        Spacer(Modifier.height(18.dp))

        // Staggered stat cards
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            listOf(
                Triple(s.totalAlarmsStat, animTotalFired.value.roundToInt().toString(), Icons.Filled.NotificationsActive to p.accent),
                Triple(s.successesStat, animTotalSuccesses.value.roundToInt().toString(), Icons.Filled.CheckCircle to p.success),
                Triple(s.stepsStat, animTotalSteps.value.roundToInt().toString(), Icons.Filled.DirectionsWalk to p.warning),
                Triple(s.snoozesStat, animTotalSnoozes.value.roundToInt().toString(), Icons.Filled.Bedtime to p.points)
            ).chunked(2).forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEachIndexed { colIndex, (title, value, iconTint) ->
                        val (icon, tint) = iconTint
                        val delay = (rowIndex * 2 + colIndex) * 80
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .animateEntrance(delayMs = delay, slideDistance = 24.dp)
                        ) {
                            StatCard(
                                title = title,
                                value = value,
                                icon = icon,
                                tint = tint,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        if (!hasAnyData) {
            GlassCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                EmptyState(
                    icon = Icons.Filled.BarChart,
                    title = s.noStatsTitle,
                    body = s.noStatsBody
                )
            }
            Spacer(Modifier.height(14.dp))
        }

        // Success rate + streaks
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleProgress(
                    progress = animSuccessRate.value,
                    modifier = Modifier.size(112.dp),
                    strokeWidth = 11.dp,
                    color = p.success,
                    trackColor = p.cardStrong
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${(animSuccessRate.value * 100).toInt()}%",
                            style = MaterialTheme.typography.headlineMedium,
                            color = p.text
                        )
                        Text(text = s.successRate, style = MaterialTheme.typography.labelSmall, color = p.textMuted)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.successRate, style = MaterialTheme.typography.titleMedium, color = p.text)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = s.successRateDetail(summary.totalSuccesses, summary.totalFired),
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Whatshot, contentDescription = null, tint = p.points, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(text = s.currentStreak, style = MaterialTheme.typography.labelSmall, color = p.textMuted)
                            Text(text = s.dayCount(summary.currentStreak), style = MaterialTheme.typography.titleSmall, color = p.text)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = p.warning, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text(text = s.streakTitle, style = MaterialTheme.typography.labelSmall, color = p.textMuted)
                            Text(text = s.dayCount(summary.bestStreak), style = MaterialTheme.typography.titleSmall, color = p.text)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.border.copy(alpha = 0.6f)))
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.success.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = p.success, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.noSnoozeStreak, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                    Text(text = s.dayCount(summary.bestNoSnoozeStreak), style = MaterialTheme.typography.titleSmall, color = p.text)
                }
                Text(
                    text = s.dayCount(summary.noSnoozeDays),
                    style = MaterialTheme.typography.labelMedium,
                    color = p.success,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.success.copy(alpha = 0.12f))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Weekly chart with animated bars
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Text(text = s.weeklyPerformance, style = MaterialTheme.typography.titleMedium, color = p.text)
            Spacer(Modifier.height(12.dp))
            if (weeklyMax == 0) {
                Text(text = s.weeklyEmpty, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().height(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    weekly.forEachIndexed { index, (label, stat) ->
                        val value = stat?.successes ?: 0
                        val fraction = if (weeklyMax > 0) value.toFloat() / weeklyMax else 0f
                        val animFraction = animateFloatAsState(
                            targetValue = fraction,
                            animationSpec = tween(600, delayMillis = index * 80, easing = FastOutSlowInEasing)
                        )
                        val animBarHeight = (88f * animFraction.value).coerceAtLeast(4f).dp
                        val isToday = index == weekly.lastIndex
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom
                        ) {
                            Text(
                                text = if (value > 0) value.toString() else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textMuted,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(animBarHeight)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (value == 0) p.cardStrong else if (isToday) p.points else p.accent)
                                    .animateContentSize()
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isToday) p.accent else p.textMuted,
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Efficiency insights
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            InsightRow(
                icon = Icons.Filled.Speed,
                tint = p.accent,
                label = s.fastSolvesLabel,
                value = summary.fastSolves.toString()
            )
            Spacer(Modifier.height(10.dp))
            InsightRow(
                icon = Icons.Filled.Star,
                tint = p.points,
                label = s.challengeTypesTried,
                value = if (s.arabic) {
                    "${summary.completedChallenges} من ${com.magd.malarm.challenge.ChallengeEngine.activeChallengeTypes.size}"
                } else {
                    "${summary.completedChallenges} / ${com.magd.malarm.challenge.ChallengeEngine.activeChallengeTypes.size}"
                }
            )
            if (summary.totalSuccesses > 0) {
                Spacer(Modifier.height(10.dp))
                val avgSeconds = (summary.totalSolveMs / summary.totalSuccesses / 1000L).toInt().coerceAtLeast(1)
                InsightRow(
                    icon = Icons.Filled.Whatshot,
                    tint = p.success,
                    label = s.avgSolveTime,
                    value = s.secondsValue(avgSeconds)
                )
            }
            // Detailed-report rows (Phase 3)
            val insights = remember(progress) { ProgressCalculator.insights(progress) }
            if (hasAnyData) {
                Spacer(Modifier.height(10.dp))
                InsightRow(
                    icon = Icons.Filled.EmojiEvents,
                    tint = p.warning,
                    label = s.insightsBestDay,
                    value = if (insights.bestDayKey != null) "${insights.bestDayKey} (${insights.bestDaySuccesses})" else "—"
                )
                Spacer(Modifier.height(10.dp))
                InsightRow(
                    icon = Icons.Filled.CalendarMonth,
                    tint = p.accent,
                    label = s.insightsActiveDays,
                    value = insights.activeDays.toString()
                )
                Spacer(Modifier.height(10.dp))
                InsightRow(
                    icon = Icons.Filled.Bedtime,
                    tint = p.points,
                    label = s.insightsSnoozesTotal,
                    value = insights.totalSnoozes.toString()
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Points & level with animated counter
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = s.pointsLevelTitle, style = MaterialTheme.typography.titleMedium, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.levelOf(level), style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = animPoints.value.roundToInt().toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = p.points
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = s.pointsUnit,
                        style = MaterialTheme.typography.labelMedium,
                        color = p.textMuted,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.cardStrong)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animLevelProgress.value.coerceIn(0f, 1f))
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.accent)
                        .animateContentSize()
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = s.levelTitle(level),
                    style = MaterialTheme.typography.labelMedium,
                    color = p.accent,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (remaining > 0) s.pointsToNext(remaining) else s.maxLevel,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textMuted
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Alarm history (Phase 3): newest ringing outcomes, capped list from the repository.
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            SectionHeader(title = s.historyTitle, icon = Icons.Filled.History)
            Spacer(Modifier.height(10.dp))
            if (history.isEmpty()) {
                Text(text = s.historyEmpty, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
            } else {
                val dateFormat = remember {
                    java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.US)
                }
                history.take(20).forEachIndexed { index, event ->
                    if (index > 0) {
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(p.border.copy(alpha = 0.5f)))
                        Spacer(Modifier.height(8.dp))
                    }
                    val (icon, tint) = when (event.type) {
                        com.magd.malarm.data.AlarmEventType.SOLVED -> Icons.Filled.CheckCircle to p.success
                        com.magd.malarm.data.AlarmEventType.SNOOZED -> Icons.Filled.Bedtime to p.points
                        com.magd.malarm.data.AlarmEventType.FIRED -> Icons.Filled.NotificationsActive to p.accent
                    }
                    val title = when (event.type) {
                        com.magd.malarm.data.AlarmEventType.SOLVED -> s.historySolved(event.label.ifBlank { "—" })
                        com.magd.malarm.data.AlarmEventType.SNOOZED -> s.historySnoozed(event.label.ifBlank { "—" })
                        com.magd.malarm.data.AlarmEventType.FIRED -> s.historyFired(event.label.ifBlank { "—" })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodySmall,
                            color = p.text,
                            modifier = Modifier.weight(1f),
                            maxLines = 1
                        )
                        Text(
                            text = dateFormat.format(java.util.Date(event.at)),
                            style = MaterialTheme.typography.labelSmall,
                            color = p.textMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    label: String,
    value: String
) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = p.textMuted,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(text = value, style = MaterialTheme.typography.titleSmall, color = p.text)
    }
}

private data class WeekBar(val label: String, val stat: DailyStat?)

private fun buildWeekly(stats: Map<String, DailyStat>, now: Long, dayLabel: (Int) -> String): List<WeekBar> {
    val todayKey = TimeUtils.dateKey(now)
    return (6 downTo 0).map { offset ->
        val c = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, -offset)
        }
        val key = TimeUtils.dateKey(c.timeInMillis)
        val dayIndex = c.get(Calendar.DAY_OF_WEEK) - 1
        val label = if (key == todayKey) "★" else dayLabel(dayIndex)
        WeekBar(label, stats[key])
    }
}
