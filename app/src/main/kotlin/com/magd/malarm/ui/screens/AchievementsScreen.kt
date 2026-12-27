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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magd.malarm.data.Achievements
import com.magd.malarm.data.AppState
import com.magd.malarm.data.ProgressCalculator
import com.magd.malarm.data.TimeUtils
import com.magd.malarm.ui.animateEntrance
import com.magd.malarm.ui.CircleProgress
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.ScreenHeader
import com.magd.malarm.ui.achievementIcon
import com.magd.malarm.ui.theme.LocalPalette
import kotlin.math.roundToInt

@Composable
fun AchievementsScreen(state: AppState, now: Long = System.currentTimeMillis()) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val progress = state.progress
    val summary = remember(progress, now) { ProgressCalculator.evaluate(progress, TimeUtils.dateKey(now)) }
    val total = Achievements.all.size
    val unlockedCount = Achievements.all.count { progress.unlocked.containsKey(it.id) }
    val overall = if (total > 0) unlockedCount.toFloat() / total else 0f

    // Animations
    val animOverall = animateFloatAsState(targetValue = overall, animationSpec = tween(1000, easing = FastOutSlowInEasing))
    val animUnlockedCount = animateFloatAsState(targetValue = unlockedCount.toFloat(), animationSpec = tween(800, easing = FastOutSlowInEasing))

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 120.dp)
    ) {
        ScreenHeader(
            title = s.achievementsTitle,
            subtitle = s.unlockedCount(animUnlockedCount.value.roundToInt(), total)
        )
        Spacer(Modifier.height(18.dp))

        GlassCard(
            containerColor = p.accentSoft,
            borderColor = p.accent.copy(alpha = 0.30f),
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleProgress(
                    progress = animOverall.value,
                    modifier = Modifier.size(86.dp),
                    strokeWidth = 9.dp,
                    color = p.points,
                    trackColor = p.border
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = p.points, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.overallProgress, style = MaterialTheme.typography.labelMedium, color = p.textMuted)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${(animOverall.value * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineLarge,
                        color = p.text
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = s.unlockedCount(animUnlockedCount.value.roundToInt(), total),
                        style = MaterialTheme.typography.bodySmall,
                        color = p.textMuted
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.border)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animOverall.value.coerceIn(0f, 1f))
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.points)
                        .animateContentSize()
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Staggered achievement cards
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Achievements.all.forEachIndexed { index, def ->
                val isUnlocked = progress.unlocked.containsKey(def.id)
                val value = ProgressCalculator.achievementProgress(def, progress, summary)
                val fraction = if (def.target > 0) value.toFloat() / def.target else 0f
                val animFraction = animateFloatAsState(
                    targetValue = fraction,
                    animationSpec = tween(600, delayMillis = index * 50, easing = FastOutSlowInEasing)
                )
                val unit = s.achievementUnit(def.target, def.id)
                val delay = index * 60

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateEntrance(delayMs = delay, slideDistance = 20.dp)
                ) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = if (isUnlocked) p.card else p.card.copy(alpha = p.card.alpha * 0.72f),
                        borderColor = if (isUnlocked) p.points.copy(alpha = 0.35f) else p.border,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isUnlocked) p.points.copy(alpha = 0.18f) else p.cardStrong),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    achievementIcon(def.icon),
                                    contentDescription = null,
                                    tint = if (isUnlocked) p.points else p.textMuted,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = s.achievementTitle(def.id),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isUnlocked) p.text else p.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isUnlocked) {
                                        Spacer(Modifier.width(6.dp))
                                        Icon(Icons.Filled.CheckCircle, contentDescription = s.unlockedLabel, tint = p.success, modifier = Modifier.size(17.dp))
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = s.achievementDesc(def.id),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = p.textMuted
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            if (isUnlocked) {
                                Text(
                                    text = s.unlockedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.success,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(p.success.copy(alpha = 0.12f))
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    maxLines = 1
                                )
                            } else {
                                Icon(Icons.Filled.Lock, contentDescription = s.lockedLabel, tint = p.textMuted, modifier = Modifier.size(19.dp))
                            }
                        }
                        if (!isUnlocked) {
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(p.cardStrong)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animFraction.value.coerceIn(0f, 1f))
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(p.accent)
                                        .animateContentSize()
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = s.progressFraction(value, def.target) + if (unit.isNotEmpty()) " $unit" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textMuted,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(text = s.bonusPointsNote, style = MaterialTheme.typography.labelSmall, color = p.points)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
