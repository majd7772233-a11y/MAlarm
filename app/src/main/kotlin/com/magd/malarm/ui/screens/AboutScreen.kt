package com.magd.malarm.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.magd.malarm.ui.BackHeader
import com.magd.malarm.ui.DeveloperInfo
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.SecondaryButton
import com.magd.malarm.ui.SectionHeader
import com.magd.malarm.ui.theme.LocalPalette

private data class AboutFeature(
    val icon: ImageVector,
    val titleKey: Int,
    val descKey: Int,
    val tint: Color
)

/**
 * Full-screen "About app & developer" page with an animated hero, feature grid, stats,
 * developer contact actions (dialer, clipboard email, share) and privacy note.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val context = LocalContext.current

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val heroScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.80f,
        animationSpec = tween(620, easing = FastOutSlowInEasing),
        label = "aboutHeroScale"
    )
    val heroAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(520),
        label = "aboutHeroAlpha"
    )
    val infinite = rememberInfiniteTransition(label = "aboutAnim")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(15000, easing = LinearEasing)),
        label = "aboutSpin"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "aboutPulse"
    )
    val shimmer by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.80f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "aboutShimmer"
    )

    val features = listOf(
        AboutFeature(Icons.Filled.Bolt, 0, 1, p.accent),
        AboutFeature(Icons.Filled.BarChart, 2, 3, p.success),
        AboutFeature(Icons.Filled.Palette, 4, 5, p.points),
        AboutFeature(Icons.Filled.Timer, 6, 7, p.warning),
        AboutFeature(Icons.Filled.Shield, 8, 9, p.success),
        AboutFeature(Icons.Filled.Alarm, 10, 11, p.danger)
    )
    fun featureTitle(index: Int): String = when (index) {
        0 -> s.aboutFeatureChallengesTitle
        2 -> s.aboutFeatureInsightsTitle
        4 -> s.aboutFeaturePersonalTitle
        6 -> s.aboutFeatureToolsTitle
        8 -> s.aboutFeaturePrivacyTitle
        else -> s.aboutFeatureOfflineTitle
    }
    fun featureDesc(index: Int): String = when (index) {
        1 -> s.aboutFeatureChallengesDesc
        3 -> s.aboutFeatureInsightsDesc
        5 -> s.aboutFeaturePersonalDesc
        7 -> s.aboutFeatureToolsDesc
        9 -> s.aboutFeaturePrivacyDesc
        else -> s.aboutFeatureOfflineDesc
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 6.dp, bottom = 110.dp)
    ) {
        BackHeader(
            title = s.aboutDevTitle,
            onBack = onBack,
            trailing = {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.accentSoft)
                        .border(1.dp, p.accent.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Star, contentDescription = null, tint = p.points, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "v${DeveloperInfo.VERSION}",
                        style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.Ltr),
                        color = p.text
                    )
                }
            }
        )

        Spacer(Modifier.height(4.dp))

        // Animated hero emblem
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = heroScale
                    scaleY = heroScale
                    alpha = heroAlpha
                },
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.size(236.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxWidth().height(236.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val base = size.minDimension / 2f
                    listOf(0.98f, 0.80f, 0.62f).forEachIndexed { index, factor ->
                        val radius = base * factor * (0.94f + 0.06f * pulse)
                        drawCircle(
                            color = p.accent.copy(alpha = 0.08f + 0.05f * (2 - index)),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                    val orbit = base * 0.90f
                    drawArc(
                        color = p.accent.copy(alpha = shimmer),
                        startAngle = spin,
                        sweepAngle = 86f,
                        useCenter = false,
                        topLeft = Offset(center.x - orbit, center.y - orbit),
                        size = Size(orbit * 2f, orbit * 2f),
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = p.points.copy(alpha = 0.72f),
                        startAngle = spin + 180f,
                        sweepAngle = 58f,
                        useCenter = false,
                        topLeft = Offset(center.x - orbit, center.y - orbit),
                        size = Size(orbit * 2f, orbit * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                    val inner = base * 0.78f
                    drawArc(
                        color = p.accent.copy(alpha = 0.38f),
                        startAngle = -spin * 0.7f,
                        sweepAngle = 44f,
                        useCenter = false,
                        topLeft = Offset(center.x - inner, center.y - inner),
                        size = Size(inner * 2f, inner * 2f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    val rad = Math.toRadians(spin.toDouble())
                    val dotX = center.x + orbit * kotlin.math.cos(rad).toFloat()
                    val dotY = center.y + orbit * kotlin.math.sin(rad).toFloat()
                    drawCircle(color = p.points, radius = 5.dp.toPx(), center = Offset(dotX, dotY))
                    drawCircle(color = p.points.copy(alpha = 0.28f), radius = 11.dp.toPx(), center = Offset(dotX, dotY))
                }
                Box(
                    modifier = Modifier
                        .size(128.dp)
                        .graphicsLayer {
                            scaleX = pulse
                            scaleY = pulse
                        }
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(p.accent, Color(0xFF7C5CFF), p.points)))
                        .border(2.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Alarm,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(62.dp)
                    )
                }
            }
        }

        Text(
            text = s.appName,
            style = MaterialTheme.typography.displayMedium,
            color = p.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = s.aboutTagline,
            style = MaterialTheme.typography.titleSmall,
            color = p.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = s.aboutVersionLabel,
                style = MaterialTheme.typography.labelSmall,
                color = p.textMuted
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = DeveloperInfo.VERSION,
                style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                color = p.accent
            )
        }

        Spacer(Modifier.height(20.dp))

        // Animated stats row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AboutStat(
                value = "12",
                label = s.aboutStatChallengesLabel,
                tint = p.accent,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = heroAlpha; translationY = (1f - heroAlpha) * 24f }
            )
            AboutStat(
                value = "15",
                label = s.aboutStatAwardsLabel,
                tint = p.points,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = heroAlpha; translationY = (1f - heroAlpha) * 24f }
            )
            AboutStat(
                value = "3",
                label = s.aboutStatThemesLabel,
                tint = p.success,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = heroAlpha; translationY = (1f - heroAlpha) * 24f }
            )
        }

        Spacer(Modifier.height(22.dp))
        SectionHeader(title = s.aboutFeaturesTitle, icon = Icons.Filled.AutoAwesome)
        Spacer(Modifier.height(10.dp))

        features.chunked(2).forEachIndexed { rowIndex, rowItems ->
            val baseDelay = 140 + rowIndex * 90
            val rowProgress by animateFloatAsState(
                targetValue = if (entered) 1f else 0f,
                animationSpec = tween(460, delayMillis = baseDelay, easing = FastOutSlowInEasing),
                label = "aboutRow$rowIndex"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .graphicsLayer {
                        alpha = rowProgress
                        translationY = (1f - rowProgress) * 34f
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { feature ->
                    val title = featureTitle(feature.titleKey)
                    val desc = featureDesc(feature.descKey)
                    FeatureCard(
                        icon = feature.icon,
                        title = title,
                        desc = desc,
                        tint = feature.tint,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Developer card
        SectionHeader(title = s.aboutDeveloperCardTitle, icon = Icons.Filled.Person)
        Spacer(Modifier.height(8.dp))
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(p.points.copy(alpha = 0.85f), p.accent.copy(alpha = 0.85f))))
                        .border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (s.arabic) "م" else "M",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.developerName, style = MaterialTheme.typography.titleLarge, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.developerRole, style = MaterialTheme.typography.bodySmall, color = p.accent)
                }
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = p.success,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.height(12.dp))
            AboutDivider()
            Spacer(Modifier.height(4.dp))

            AboutContactRow(
                icon = Icons.Filled.Phone,
                tint = p.accent,
                title = s.contactPhoneTitle,
                value = DeveloperInfo.PHONE_DISPLAY,
                hint = s.phoneHint,
                onClick = {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${DeveloperInfo.PHONE_DIAL}"))
                    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { toast(s.dialError) }
                }
            )
            AboutDivider()
            AboutContactRow(
                icon = Icons.Filled.Email,
                tint = p.points,
                title = s.contactEmailTitle,
                value = DeveloperInfo.EMAIL,
                hint = s.emailHint,
                trailingIcon = Icons.Filled.ContentCopy,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText(s.contactEmailTitle, DeveloperInfo.EMAIL))
                    toast(s.copiedEmail)
                }
            )

            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = s.shareApp,
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            s.shareText + "https://play.google.com/store/apps/details?id=${context.packageName}"
                        )
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(send, s.shareChooser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Share,
                contentColor = p.accent,
                borderColor = p.accent.copy(alpha = 0.45f)
            )
        }

        Spacer(Modifier.height(18.dp))

        // Privacy
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.success.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = p.success, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.privacyTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.privacyDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Built with
        GlassCard(contentPadding = PaddingValues(16.dp)) {
            Text(text = s.aboutTechTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    s.aboutTechKotlin to p.accent,
                    s.aboutTechCompose to p.success,
                    s.aboutTechMaterial to p.points
                ).forEach { (label, tint) ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(tint.copy(alpha = 0.14f))
                            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                            color = p.text
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            AboutDivider()
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = p.points, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = s.aboutThanks,
                    style = MaterialTheme.typography.bodyMedium,
                    color = p.textMuted,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "MAlarm • ${s.developerName}",
            style = MaterialTheme.typography.labelSmall,
            color = p.textMuted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AboutStat(
    value: String,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val p = LocalPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(p.card)
            .border(1.dp, p.border, RoundedCornerShape(18.dp))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
            color = tint,
            maxLines = 1
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = p.textMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun FeatureCard(
    icon: ImageVector,
    title: String,
    desc: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val p = LocalPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(p.card)
            .border(1.dp, p.border, RoundedCornerShape(20.dp))
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(9.dp))
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = p.text, maxLines = 2)
        Spacer(Modifier.height(3.dp))
        Text(text = desc, style = MaterialTheme.typography.bodySmall, color = p.textMuted, maxLines = 4)
    }
}

@Composable
private fun AboutContactRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String,
    hint: String,
    onClick: () -> Unit,
    trailingIcon: ImageVector? = null
) {
    val p = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(1.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr),
                color = p.accent,
                maxLines = 1
            )
            Spacer(Modifier.height(1.dp))
            Text(text = hint, style = MaterialTheme.typography.bodySmall, color = p.textMuted, maxLines = 2)
        }
        if (trailingIcon != null) {
            Spacer(Modifier.width(8.dp))
            Icon(trailingIcon, contentDescription = null, tint = p.textMuted, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun AboutDivider() {
    val p = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(p.border.copy(alpha = 0.6f))
    )
}
