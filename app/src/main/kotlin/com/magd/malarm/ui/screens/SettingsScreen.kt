package com.magd.malarm.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.magd.malarm.data.AlarmCategory
import com.magd.malarm.data.AppLanguage
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.AppState
import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import com.magd.malarm.data.ThemeMode
import com.magd.malarm.ui.AppSwitch
import com.magd.malarm.ui.animateEntrance
import com.magd.malarm.ui.DeveloperInfo
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.IconActionButton
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.ScreenHeader
import com.magd.malarm.ui.SecondaryButton
import com.magd.malarm.ui.SectionHeader
import com.magd.malarm.ui.SegmentedOptions
import com.magd.malarm.ui.SelectChip
import com.magd.malarm.ui.challengeIcon
import com.magd.malarm.ui.theme.LocalPalette
import kotlin.math.roundToInt

private const val DEV_PHONE_DISPLAY = DeveloperInfo.PHONE_DISPLAY
private const val DEV_PHONE_DIAL = DeveloperInfo.PHONE_DIAL
private const val DEV_EMAIL = DeveloperInfo.EMAIL

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: AppState,
    onUpdateSettings: (AppSettings) -> Unit,
    onClearStats: () -> Unit,
    onOpenAbout: () -> Unit = {},
    onExportJson: () -> String = { "" },
    onImportJson: (String) -> Boolean = { false },
    onAddProfile: (String) -> Unit = {},
    onDeleteProfile: (String) -> Unit = {}
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val context = LocalContext.current
    val settings = state.settings

    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var askedNotifications by rememberSaveable { mutableStateOf(false) }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        askedNotifications = true
        refresh++
        if (!granted) {
            Toast.makeText(context, s.permNotifications, Toast.LENGTH_SHORT).show()
        }
    }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun startSafely(intent: Intent, fallback: Intent? = null) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure {
                if (fallback != null) runCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
    }

    val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

    val notificationsGranted = remember(refresh) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val exactGranted = remember(refresh) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() ?: true
        } else true
    }
    val fullScreenGranted = remember(refresh) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)?.canUseFullScreenIntent() ?: true
        } else true
    }
    val batteryIgnored = remember(refresh) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }
    val dndPolicyGranted = remember(refresh) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
            ?.isNotificationPolicyAccessGranted ?: false
    }

    var showClearConfirm by remember { mutableStateOf(false) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var showAddProfile by remember { mutableStateOf(false) }
    var newProfileName by remember { mutableStateOf("") }

    // Manual backup export via Storage Access Framework (Phase 2). The file replaces the
    // excluded cloud/device backup, keeping data movement fully user-initiated.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(onExportJson().toByteArray(Charsets.UTF_8))
                } ?: error("no stream")
            }.isSuccess
            toast(if (ok) s.exportSuccess else s.exportFailed)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                // Review 1.0.3 finding 10: never slurp an unbounded file into memory — cap the
                // import at 2 MB and reject anything larger before parsing.
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.size > 2_000_000) null else bytes.toString(Charsets.UTF_8)
                }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                toast(s.importFailed)
            } else {
                pendingImportJson = text
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 14.dp, bottom = 120.dp)
    ) {
        ScreenHeader(title = s.settingsTitle, subtitle = s.tagline)
        Spacer(Modifier.height(18.dp))

        // ---------------- Appearance & language ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 0)) {
            SectionHeader(title = s.appearanceSection, icon = Icons.Filled.Palette)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
            Text(text = s.languageTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(8.dp))
            SegmentedOptions(
                options = AppLanguage.entries,
                selected = settings.language,
                label = { if (it == AppLanguage.AR) s.arabicLabel else s.englishLabel },
                onSelect = { onUpdateSettings(settings.copy(language = it)) }
            )
            Spacer(Modifier.height(14.dp))
            SettingsDivider()
            Spacer(Modifier.height(14.dp))

            Text(text = s.themeTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(8.dp))
            SegmentedOptions(
                options = ThemeMode.entries,
                selected = settings.themeMode,
                label = { s.themeName(it) },
                onSelect = { onUpdateSettings(settings.copy(themeMode = it)) }
            )
            Spacer(Modifier.height(14.dp))
            SettingsDivider()
            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = s.followSystemFontTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.followSystemFontDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
                Spacer(Modifier.width(8.dp))
                AppSwitch(
                    checked = settings.followSystemFontScale,
                    onCheckedChange = { onUpdateSettings(settings.copy(followSystemFontScale = it)) }
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = s.fontSizeTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.fontSizeDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${settings.fontSizeSp}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = p.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.accentSoft)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconActionButton(
                    icon = Icons.Filled.Remove,
                    contentDescription = "A-",
                    onClick = { onUpdateSettings(settings.copy(fontSizeSp = (settings.fontSizeSp - 1).coerceIn(10, 24))) },
                    enabled = !settings.followSystemFontScale && settings.fontSizeSp > 10,
                    size = 48.dp
                )
                Slider(
                    value = settings.fontSizeSp.toFloat(),
                    onValueChange = { onUpdateSettings(settings.copy(fontSizeSp = it.roundToInt().coerceIn(10, 24))) },
                    valueRange = 10f..24f,
                    steps = 13,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    enabled = !settings.followSystemFontScale,
                    colors = SliderDefaults.colors(
                        thumbColor = p.accent,
                        activeTrackColor = p.accent,
                        inactiveTrackColor = p.cardStrong,
                        activeTickColor = p.onAccent.copy(alpha = 0.4f),
                        inactiveTickColor = p.border
                    )
                )
                IconActionButton(
                    icon = Icons.Filled.Add,
                    contentDescription = "A+",
                    onClick = { onUpdateSettings(settings.copy(fontSizeSp = (settings.fontSizeSp + 1).coerceIn(10, 24))) },
                    enabled = !settings.followSystemFontScale && settings.fontSizeSp < 24,
                    size = 48.dp
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                Text(text = s.fontSizePreview, style = MaterialTheme.typography.titleMedium, color = p.text)
            }
            Spacer(Modifier.height(14.dp))
            SettingsDivider()
            Spacer(Modifier.height(14.dp))

            Text(text = s.timeFormatTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(8.dp))
            SegmentedOptions(
                options = listOf(false, true),
                selected = settings.use24Hour,
                label = { if (it) s.timeFormat24 else s.timeFormat12 },
                onSelect = { onUpdateSettings(settings.copy(use24Hour = it)) }
            )
        }
        }

        Spacer(Modifier.height(18.dp))

        // ---------------- Alarm defaults ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 80)) {
            SectionHeader(title = s.alarmDefaultsSection, icon = Icons.Filled.Tune)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
            Text(text = s.defaultChallengeTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChallengeType.entries.forEach { type ->
                    SelectChip(
                        label = s.challengeName(type),
                        selected = settings.defaultChallengeType == type,
                        onClick = { onUpdateSettings(settings.copy(defaultChallenge = type)) },
                        icon = challengeIcon(type)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            SettingsDivider()
            Spacer(Modifier.height(14.dp))

            Text(text = s.defaultDifficultyTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(8.dp))
            SegmentedOptions(
                options = ChallengeDifficulty.entries,
                selected = settings.defaultDifficultyLevel,
                label = { s.difficultyName(it) },
                onSelect = { onUpdateSettings(settings.copy(defaultDifficulty = it)) }
            )
            Spacer(Modifier.height(14.dp))
            SettingsDivider()
            Spacer(Modifier.height(14.dp))

            Text(text = s.defaultSnoozeTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { minutes ->
                    SelectChip(
                        label = s.snoozeMinutesShort(minutes),
                        selected = settings.defaultSnoozeMinutes == minutes,
                        onClick = { onUpdateSettings(settings.copy(defaultSnoozeMinutes = minutes)) }
                    )
                }
            }
        }
        }

        Spacer(Modifier.height(18.dp))

        // ---------------- Routine profiles (Phase 3) ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 140)) {
            SectionHeader(title = s.profilesTitle, icon = Icons.Filled.Folder)
            Spacer(Modifier.height(2.dp))
            Text(text = s.profilesDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.profiles.forEach { profile ->
                        SelectChip(
                            label = if (profile.id == com.magd.malarm.data.RoutineProfile.DEFAULT_ID) s.defaultProfile else profile.name,
                            selected = settings.activeProfileId == profile.id,
                            onClick = { onUpdateSettings(settings.copy(activeProfileId = profile.id)) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = s.addProfile,
                        onClick = { showAddProfile = true },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Add
                    )
                    if (settings.activeProfileId != com.magd.malarm.data.RoutineProfile.DEFAULT_ID) {
                        SecondaryButton(
                            text = s.deleteProfile,
                            onClick = { onDeleteProfile(settings.activeProfileId) },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.DeleteOutline,
                            contentColor = p.danger,
                            borderColor = p.danger.copy(alpha = 0.45f)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // ---------------- Permissions ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 160)) {
            SectionHeader(title = s.permissionsSection, icon = Icons.Filled.Security)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            PermissionRow(
                icon = Icons.Filled.NotificationsActive,
                title = s.permNotifications,
                description = s.permNotificationsDesc,
                granted = notificationsGranted,
                grantedLabel = s.permGranted,
                actionLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications) s.permAllow else s.permOpen,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !askedNotifications) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        startSafely(intent, appDetailsIntent)
                    }
                }
            )
            SettingsDivider()
            PermissionRow(
                icon = Icons.Filled.Alarm,
                title = s.permExact,
                description = s.permExactDesc,
                granted = exactGranted,
                grantedLabel = s.permGranted,
                actionLabel = s.permOpen,
                onAction = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                    } else appDetailsIntent
                    startSafely(intent, appDetailsIntent)
                }
            )
            SettingsDivider()
            PermissionRow(
                icon = Icons.Filled.Fullscreen,
                title = s.permFullScreen,
                description = s.permFullScreenDesc,
                granted = fullScreenGranted,
                grantedLabel = s.permGranted,
                actionLabel = s.permOpen,
                onAction = {
                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                    } else appDetailsIntent
                    startSafely(intent, appDetailsIntent)
                }
            )
            SettingsDivider()
            PermissionRow(
                icon = Icons.Filled.BatteryChargingFull,
                title = s.permBattery,
                description = s.permBatteryDesc,
                granted = batteryIgnored,
                grantedLabel = s.permGranted,
                actionLabel = s.permOpen,
                onAction = {
                    // Phase 2 (finding, Play policy): open the system battery settings list
                    // instead of firing the direct exemption request dialog from the app.
                    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    startSafely(fallback, appDetailsIntent)
                }
            )
            SettingsDivider()
            PermissionRow(
                icon = Icons.Filled.DoNotDisturbOn,
                title = s.permDndTitle,
                description = s.permDndDesc,
                granted = dndPolicyGranted,
                grantedLabel = s.permGranted,
                actionLabel = s.permOpen,
                onAction = {
                    // Bypassing DND only works when the user grants policy access in system
                    // settings; the channel flag alone never guarantees it (finding 12).
                    val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    startSafely(intent, appDetailsIntent)
                }
            )
        }
        }

        Spacer(Modifier.height(18.dp))

        // ---------------- Data: manual backup export/import ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 220)) {
            SectionHeader(title = s.dataSectionTitle, icon = Icons.Filled.Share)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = s.exportDataTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.exportDataDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = s.exportDataButton,
                onClick = { exportLauncher.launch("malarm-backup.json") },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.FileUpload
            )
            SettingsDivider()
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = s.importDataTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.importDataDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = s.importDataButton,
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.FileDownload
            )
        }
        }

        Spacer(Modifier.height(18.dp))

        // ---------------- Data ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 240)) {
            SectionHeader(title = s.clearStatsTitle, icon = Icons.Filled.DeleteSweep)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(text = s.clearStatsTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.clearStatsDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = s.clearStatsButton,
                onClick = { showClearConfirm = true },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.DeleteSweep,
                contentColor = p.danger,
                borderColor = p.danger.copy(alpha = 0.45f)
            )
        }
        }

        Spacer(Modifier.height(18.dp))

        // ---------------- About & privacy ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 320)) {
            SectionHeader(title = s.aboutTitle, icon = Icons.Filled.Info)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(16.dp), onClick = onOpenAbout) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(p.accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Alarm, contentDescription = null, tint = p.accent, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.appName, style = MaterialTheme.typography.titleLarge, color = p.text)
                    Text(text = "v${DeveloperInfo.VERSION}", style = MaterialTheme.typography.labelMedium, color = p.accent)
                }
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = p.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(text = s.aboutBody, style = MaterialTheme.typography.bodyMedium, color = p.textMuted)
            Spacer(Modifier.height(12.dp))
            SettingsDivider()
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = p.success, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.privacyTitle, style = MaterialTheme.typography.titleSmall, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.privacyDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
            }
            Spacer(Modifier.height(14.dp))
            SecondaryButton(
                text = s.aboutDevTitle,
                onClick = onOpenAbout,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.AutoAwesome,
                contentColor = p.accent,
                borderColor = p.accent.copy(alpha = 0.45f)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = s.aboutDevDesc,
                style = MaterialTheme.typography.bodySmall,
                color = p.textMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }

        }

        Spacer(Modifier.height(18.dp))

        // ---------------- Developer ----------------
        Column(modifier = Modifier.fillMaxWidth().animateEntrance(delayMs = 400)) {
            SectionHeader(title = s.devSection, icon = Icons.Filled.Person)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(p.points.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (s.arabic) "ظ…" else "M",
                        style = MaterialTheme.typography.headlineMedium,
                        color = p.points
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(text = s.developerName, style = MaterialTheme.typography.titleMedium, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(text = s.developerRole, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
            }
            Spacer(Modifier.height(12.dp))
            SettingsDivider()
            Spacer(Modifier.height(4.dp))
            ContactRow(
                icon = Icons.Filled.Phone,
                tint = p.accent,
                title = s.contactPhoneTitle,
                value = DEV_PHONE_DISPLAY,
                hint = s.phoneHint,
                ltrValue = true,
                onClick = {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$DEV_PHONE_DIAL"))
                    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onFailure { toast(s.dialError) }
                }
            )
            SettingsDivider()
            ContactRow(
                icon = Icons.Filled.Email,
                tint = p.points,
                title = s.contactEmailTitle,
                value = DEV_EMAIL,
                hint = s.emailHint,
                ltrValue = true,
                trailingIcon = Icons.Filled.ContentCopy,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText(s.contactEmailTitle, DEV_EMAIL))
                    toast(s.copiedEmail)
                }
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = s.shareApp,
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, s.shareText + "https://play.google.com/store/apps/details?id=${context.packageName}")
                    }
                    runCatching { context.startActivity(Intent.createChooser(send, s.shareChooser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Share,
                contentColor = p.accent,
                borderColor = p.accent.copy(alpha = 0.45f)
            )
        }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "MAlarm • ${s.developerName}",
            style = MaterialTheme.typography.labelSmall,
            color = p.textMuted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }

    if (showAddProfile) {
        AlertDialog(
            onDismissRequest = { showAddProfile = false },
            containerColor = if (p.dark) Color(0xFF1D1738) else Color.White,
            titleContentColor = p.text,
            textContentColor = p.textMuted,
            shape = RoundedCornerShape(24.dp),
            title = { Text(s.addProfile, style = MaterialTheme.typography.titleLarge) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newProfileName,
                    onValueChange = { if (it.length <= 30) newProfileName = it },
                    singleLine = true,
                    placeholder = { Text(s.profileNameHint) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newProfileName.isNotBlank(),
                    onClick = {
                        onAddProfile(newProfileName.trim())
                        newProfileName = ""
                        showAddProfile = false
                    }
                ) { Text(s.addProfile, color = p.accent, style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton(onClick = { showAddProfile = false }) {
                    Text(s.cancel, color = p.textMuted, style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = if (p.dark) Color(0xFF1D1738) else Color.White,
            titleContentColor = p.text,
            textContentColor = p.textMuted,
            shape = RoundedCornerShape(24.dp),
            title = { Text(s.clearStatsConfirmTitle, style = MaterialTheme.typography.titleLarge) },
            text = { Text(s.clearStatsConfirmBody, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearStats()
                    toast(s.clearedStats)
                }) {
                    Text(s.clear, color = p.danger, style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(s.cancel, color = p.textMuted, style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    pendingImportJson?.let { json ->
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            containerColor = if (p.dark) Color(0xFF1D1738) else Color.White,
            titleContentColor = p.text,
            textContentColor = p.textMuted,
            shape = RoundedCornerShape(24.dp),
            title = { Text(s.importConfirmTitle, style = MaterialTheme.typography.titleLarge) },
            text = { Text(s.importConfirmBody, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImportJson = null
                    toast(if (onImportJson(json)) s.importSuccess else s.importFailed)
                }) {
                    Text(s.importDataButton, color = p.accent, style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportJson = null }) {
                    Text(s.cancel, color = p.textMuted, style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }
}

@Composable
private fun SettingsDivider() {
    val p = LocalPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(p.border.copy(alpha = 0.6f))
    )
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    grantedLabel: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val p = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background((if (granted) p.success else p.warning).copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (granted) p.success else p.warning, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = p.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(1.dp))
            Text(text = description, style = MaterialTheme.typography.bodySmall, color = p.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, contentDescription = grantedLabel, tint = p.success, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(4.dp))
                Text(text = grantedLabel, style = MaterialTheme.typography.labelSmall, color = p.success, maxLines = 1)
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(p.accent)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelMedium, color = p.onAccent, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ContactRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String,
    hint: String,
    onClick: () -> Unit,
    ltrValue: Boolean = false,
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
                style = if (ltrValue) MaterialTheme.typography.labelMedium.copy(textDirection = TextDirection.Ltr)
                else MaterialTheme.typography.labelMedium,
                color = p.accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
