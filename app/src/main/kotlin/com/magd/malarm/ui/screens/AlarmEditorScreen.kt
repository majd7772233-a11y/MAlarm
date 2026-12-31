package com.magd.malarm.ui.screens

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.magd.malarm.alarm.AlarmSoundPlayer
import com.magd.malarm.alarm.SoundStartResult
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AlarmCategory
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import com.magd.malarm.data.RepeatDays
import com.magd.malarm.data.TimeUtils
import com.magd.malarm.ui.AppSwitch
import com.magd.malarm.ui.BackHeader
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.PrimaryButton
import com.magd.malarm.ui.SecondaryButton
import com.magd.malarm.ui.SectionHeader
import com.magd.malarm.ui.SegmentedOptions
import com.magd.malarm.ui.SelectChip
import com.magd.malarm.ui.categoryIcon
import com.magd.malarm.ui.challengeIcon
import com.magd.malarm.alarm.RingtoneUriValidator
import com.magd.malarm.ui.theme.LocalPalette
import com.magd.malarm.ui.theme.fsp

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorScreen(
    initial: Alarm,
    isNew: Boolean,
    settings: AppSettings,
    onClose: () -> Unit,
    onSave: (Alarm) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDuplicate: (() -> Unit)? = null,
    profiles: List<com.magd.malarm.data.RoutineProfile> = listOf(com.magd.malarm.data.RoutineProfile())
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val context = LocalContext.current
    var draft by remember { mutableStateOf(initial) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAlarmPreview by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var datePickerFor by remember { mutableStateOf<String?>(null) }
    val player = remember { AlarmSoundPlayer(context) }
    val phoneUri = remember { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.toString() }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun stopPreview() {
        player.stop()
        previewing = false
    }

    fun selectRingtone(uri: String?, name: String) {
        stopPreview()
        draft = draft.copy(ringtoneUri = uri, ringtoneName = name)
    }

    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            // Accept only a URI whose scheme persists, that is both persistable and actually
            // readable now (audit A6b); otherwise keep the previous selection and explain why.
            val persistable = runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
            val readable = persistable &&
                !RingtoneUriValidator.isSchemeUnsupported(uri) &&
                RingtoneUriValidator.isReadable(context, uri)
            if (readable) {
                selectRingtone(uri.toString(), RingtoneUriValidator.queryDisplayName(context, uri))
            } else {
                toast(s.ringtoneOpenError)
            }
        }
    }

    val tonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                // System ringtone picker URIs are usually resolvable, but still verify scheme and
                // readability before accepting (audit A6b).
                if (!RingtoneUriValidator.isSchemeUnsupported(uri) &&
                    RingtoneUriValidator.isReadable(context, uri)
                ) {
                    val title = runCatching { RingtoneManager.getRingtone(context, uri)?.getTitle(context) }.getOrNull()
                    selectRingtone(uri.toString(), title?.takeIf { it.isNotBlank() } ?: s.customRingtone)
                } else {
                    toast(s.ringtoneOpenError)
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackHeader(
            title = if (isNew) s.newAlarmTitle else s.editAlarmTitle,
            onBack = {
                stopPreview()
                onClose()
            },
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 6.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 760.dp)) {
            // ---------- Time ----------
            GlassCard(
                onClick = { showTimePicker = true },
                containerColor = p.accentSoft,
                borderColor = p.accent.copy(alpha = 0.32f),
                contentPadding = PaddingValues(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(text = s.timeLabel, style = MaterialTheme.typography.labelMedium, color = p.textMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = TimeUtils.formatClock(draft, settings.use24Hour, s.arabic),
                            style = MaterialTheme.typography.displayMedium.copy(fontSize = fsp(40f), lineHeight = fsp(46f)),
                            color = p.text,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(text = s.tapToChangeTime, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(p.accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.AccessTime, contentDescription = s.timeLabel, tint = p.accent, modifier = Modifier.size(26.dp))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // Preview the FULL alarm as configured (tone + vibration + gradual wake) without
            // enabling the alarm or arming any schedule.
            SecondaryButton(
                text = s.previewAlarm,
                onClick = {
                    stopPreview()
                    showAlarmPreview = true
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.NotificationsActive,
                contentColor = p.accent,
                borderColor = p.accent.copy(alpha = 0.45f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = s.previewAlarmHint,
                style = MaterialTheme.typography.bodySmall,
                color = p.textMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(18.dp))

            // ---------- Label ----------
            SectionHeader(title = s.labelTitle, icon = Icons.Filled.Edit)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.label,
                onValueChange = { if (it.length <= 40) draft = draft.copy(label = it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
                placeholder = { Text(s.labelHint, style = MaterialTheme.typography.bodyMedium, color = p.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = p.text,
                    unfocusedTextColor = p.text,
                    focusedBorderColor = p.accent,
                    unfocusedBorderColor = p.border,
                    focusedContainerColor = p.card,
                    unfocusedContainerColor = p.card,
                    cursorColor = p.accent,
                    focusedPlaceholderColor = p.textMuted,
                    unfocusedPlaceholderColor = p.textMuted
                )
            )

            Spacer(Modifier.height(18.dp))

            // ---------- Repeat ----------
            SectionHeader(title = s.repeatTitle, icon = Icons.Filled.CalendarMonth)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    (0..6).forEach { index ->
                        val selected = RepeatDays.isSet(draft.repeatDays, index)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(if (selected) p.accent else p.cardStrong)
                                .border(1.dp, if (selected) p.accent else p.border, CircleShape)
                                .clickable {
                                    draft = draft.copy(repeatDays = RepeatDays.toggle(draft.repeatDays, index))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = s.dayLetter(index),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) p.onAccent else p.textMuted
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectChip(s.repeatOnce, draft.repeatDays == RepeatDays.NONE, { draft = draft.copy(repeatDays = RepeatDays.NONE) })
                    SelectChip(s.repeatDaily, draft.repeatDays == RepeatDays.EVERY_DAY, { draft = draft.copy(repeatDays = RepeatDays.EVERY_DAY) })
                    SelectChip(s.repeatWeekdays, draft.repeatDays == RepeatDays.WEEKDAYS, { draft = draft.copy(repeatDays = RepeatDays.WEEKDAYS) })
                    SelectChip(s.repeatWeekend, draft.repeatDays == RepeatDays.WEEKEND, { draft = draft.copy(repeatDays = RepeatDays.WEEKEND) })
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = s.repeatSummary(draft.repeatDays),
                    style = MaterialTheme.typography.labelMedium,
                    color = p.accent
                )
            }

            Spacer(Modifier.height(18.dp))

            // ---------- Challenge ----------
            SectionHeader(title = s.challengeTitle, icon = Icons.Filled.Shield)
            Spacer(Modifier.height(2.dp))
            Text(text = s.challengeSubtitle, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(10.dp)) {
                ChallengeType.entries.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { type ->
                            val selected = draft.challengeType == type
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) p.accentSoft else p.cardStrong)
                                    .border(1.dp, if (selected) p.accent else p.border, RoundedCornerShape(16.dp))
                                    .clickable { draft = draft.copy(challenge = type) }
                                    .padding(horizontal = 4.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    challengeIcon(type),
                                    contentDescription = null,
                                    tint = if (selected) p.accent else p.textMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = s.challengeName(type),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) p.text else p.textMuted,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = s.challengeHint(draft.challengeType),
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textMuted,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(text = s.difficultyTitle, style = MaterialTheme.typography.labelMedium, color = p.textMuted)
            Spacer(Modifier.height(6.dp))
            SegmentedOptions(
                options = ChallengeDifficulty.entries,
                selected = draft.difficultyLevel,
                label = { s.difficultyName(it) },
                onSelect = { draft = draft.copy(difficulty = it) }
            )

            Spacer(Modifier.height(18.dp))

            // ---------- Ringtone ----------
            SectionHeader(title = s.ringtoneTitle, icon = Icons.Filled.MusicNote)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(12.dp)) {
                val isDefault = draft.ringtoneUri.isNullOrBlank()
                val isPhone = !isDefault && draft.ringtoneUri == phoneUri
                val isCustom = !isDefault && !isPhone
                RingtoneOption(
                    title = s.ringtoneDefault,
                    icon = Icons.Filled.Notifications,
                    selected = isDefault,
                    onClick = { selectRingtone(null, "") }
                )
                RingtoneOption(
                    title = s.ringtonePhone,
                    icon = Icons.Filled.Alarm,
                    selected = isPhone,
                    onClick = {
                        if (phoneUri != null) selectRingtone(phoneUri, s.ringtonePhone)
                        else toast(s.previewError)
                    }
                )
                if (isCustom) {
                    RingtoneOption(
                        title = draft.ringtoneName.ifBlank { s.customRingtone },
                        icon = Icons.Filled.AudioFile,
                        selected = true,
                        onClick = { }
                    )
                }
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = s.ringtonePickSystem,
                    onClick = {
                        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, s.ringtonePickSystem)
                            val current = draft.ringtoneUri?.let { Uri.parse(it) }
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current)
                        }
                        runCatching { tonePicker.launch(intent) }.onFailure { toast(s.ringtoneOpenError) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Notifications
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = s.ringtonePickFile,
                    onClick = {
                        runCatching { filePicker.launch(arrayOf("audio/*")) }.onFailure { toast(s.ringtoneOpenError) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.AudioFile
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = if (previewing) s.stopPreview else s.preview,
                    onClick = {
                        if (previewing) {
                            stopPreview()
                        } else {
                            // Async prepare: the start result arrives through the callback, so
                            // optimistically show "stop" and revert if nothing could play.
                            previewing = true
                            player.startPreview(draft.ringtoneUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }) { result ->
                                if (result == SoundStartResult.FAILED) {
                                    previewing = false
                                    toast(s.previewError)
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = if (previewing) Icons.Filled.PauseCircle else Icons.Filled.PlayCircle,
                    contentColor = p.accent,
                    borderColor = p.accent.copy(alpha = 0.45f)
                )
            }

            Spacer(Modifier.height(18.dp))

            // ---------- Snooze ----------
            SectionHeader(title = s.snoozeTitle, icon = Icons.Filled.WbTwilight)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = s.snoozeDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = p.text,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(10.dp))
                    AppSwitch(checked = draft.snoozeEnabled, onCheckedChange = { draft = draft.copy(snoozeEnabled = it) })
                }
                if (draft.snoozeEnabled) {
                    Spacer(Modifier.height(12.dp))
                    Text(text = s.snoozeDuration, style = MaterialTheme.typography.labelMedium, color = p.textMuted)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { minutes ->
                            SelectChip(
                                label = s.snoozeMinutesShort(minutes),
                                selected = draft.snoozeMinutes == minutes,
                                onClick = { draft = draft.copy(snoozeMinutes = minutes) }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(text = s.maxSnoozesTitle, style = MaterialTheme.typography.labelMedium, color = p.textMuted)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 1, 2, 3, 5).forEach { max ->
                            SelectChip(
                                label = s.maxSnoozesLabel(max),
                                selected = draft.maxSnoozes == max,
                                onClick = { draft = draft.copy(maxSnoozes = max) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(text = s.snoozeEscalation, style = MaterialTheme.typography.titleSmall, color = p.text)
                            Spacer(Modifier.height(2.dp))
                            Text(text = s.snoozeEscalationDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                        }
                        Spacer(Modifier.width(10.dp))
                        AppSwitch(checked = draft.snoozeEscalation, onCheckedChange = { draft = draft.copy(snoozeEscalation = it) })
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Vibration, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(text = s.vibrationTitle, style = MaterialTheme.typography.titleSmall, color = p.text, modifier = Modifier.weight(1f))
                    AppSwitch(checked = draft.vibrationEnabled, onCheckedChange = { draft = draft.copy(vibrationEnabled = it) })
                }
                if (draft.vibrationEnabled) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(p.border.copy(alpha = 0.6f)))
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(text = s.smartVibration, style = MaterialTheme.typography.titleSmall, color = p.text)
                            Spacer(Modifier.height(2.dp))
                            Text(text = s.smartVibrationDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                        }
                        Spacer(Modifier.width(10.dp))
                        AppSwitch(checked = draft.smartVibration, onCheckedChange = { draft = draft.copy(smartVibration = it) })
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.WbTwilight, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(text = s.gradualWake, style = MaterialTheme.typography.titleSmall, color = p.text)
                        Spacer(Modifier.height(2.dp))
                        Text(text = s.gradualWakeDesc, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                    }
                    Spacer(Modifier.width(10.dp))
                    AppSwitch(checked = draft.gradualWake, onCheckedChange = { draft = draft.copy(gradualWake = it) })
                }
            }

            Spacer(Modifier.height(18.dp))

            // ---------- Routine profile (Phase 3) ----------
            SectionHeader(title = s.alarmProfileTitle, icon = Icons.Filled.Folder)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profiles.forEach { profile ->
                    SelectChip(
                        label = if (profile.id == com.magd.malarm.data.RoutineProfile.DEFAULT_ID) s.defaultProfile else profile.name,
                        selected = com.magd.malarm.data.ProfilePolicy.effectiveId(draft.profileId) == profile.id,
                        onClick = { draft = draft.copy(profileId = profile.id) }
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // ---------- Date exceptions (Phase 3) ----------
            SectionHeader(title = s.exceptionsTitle, icon = Icons.Filled.EventBusy)
            Spacer(Modifier.height(8.dp))
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = s.addSkipDate,
                        onClick = { datePickerFor = "skip" },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.PlayArrow
                    )
                    SecondaryButton(
                        text = s.addExtraDate,
                        onClick = { datePickerFor = "extra" },
                        modifier = Modifier.weight(1f),
                        icon = Icons.Filled.Add
                    )
                }
                if (draft.skipDates.isEmpty() && draft.extraDates.isEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(text = s.noExceptionDates, style = MaterialTheme.typography.bodySmall, color = p.textMuted)
                }
                draft.skipDates.sorted().forEach { key ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "⛔ $key", style = MaterialTheme.typography.labelMedium, color = p.danger, modifier = Modifier.weight(1f))
                        TextButton(onClick = { draft = draft.copy(skipDates = draft.skipDates - key) }) {
                            Text(s.delete, color = p.danger)
                        }
                    }
                }
                draft.extraDates.sorted().forEach { key ->
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "➕ $key", style = MaterialTheme.typography.labelMedium, color = p.accent, modifier = Modifier.weight(1f))
                        TextButton(onClick = { draft = draft.copy(extraDates = draft.extraDates - key) }) {
                            Text(s.delete, color = p.danger)
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // ---------- Category ----------
            SectionHeader(title = s.categoryTitle, icon = Icons.Filled.Category)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlarmCategory.entries.forEach { category ->
                    SelectChip(
                        label = s.categoryName(category),
                        selected = draft.category == category,
                        onClick = { draft = draft.copy(category = category) },
                        icon = categoryIcon(category)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            // ---------- Save + secondary actions ----------
            PrimaryButton(
                text = s.saveAlarm,
                onClick = {
                    stopPreview()
                    onSave(draft.copy(label = draft.label.trim()))
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Filled.Save
            )
            if (!isNew) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onDuplicate != null) {
                        SecondaryButton(
                            text = s.duplicateAlarm,
                            onClick = {
                                stopPreview()
                                onDuplicate()
                            },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.ContentCopy
                        )
                    }
                    if (onDelete != null) {
                        SecondaryButton(
                            text = s.delete,
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.weight(1f),
                            icon = Icons.Filled.DeleteOutline,
                            contentColor = p.danger,
                            borderColor = p.danger.copy(alpha = 0.45f)
                        )
                    }
                }
            }
            }
        }
    }

    val pickerMode = datePickerFor
    if (pickerMode != null) {
        val dateState = androidx.compose.material3.rememberDatePickerState(
            initialSelectedDateMillis = System.currentTimeMillis()
        )
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { datePickerFor = null },
            confirmButton = {
                TextButton(onClick = {
                    val picked = dateState.selectedDateMillis
                    if (picked != null) {
                        val key = com.magd.malarm.data.TimeUtils.dateKey(picked)
                        draft = if (pickerMode == "skip") {
                            draft.copy(skipDates = draft.skipDates + key, extraDates = draft.extraDates - key)
                        } else {
                            draft.copy(extraDates = draft.extraDates + key, skipDates = draft.skipDates - key)
                        }
                    }
                    datePickerFor = null
                }) { Text(s.done) }
            },
            dismissButton = {
                TextButton(onClick = { datePickerFor = null }) { Text(s.cancel) }
            }
        ) {
            androidx.compose.material3.DatePicker(state = dateState)
        }
    }

    if (showTimePicker) {
        AlarmTimePickerDialog(
            initialHour = draft.hour,
            initialMinute = draft.minute,
            is24Hour = settings.use24Hour,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                draft = draft.copy(hour = h, minute = m)
                showTimePicker = false
            }
        )
    }

    if (showAlarmPreview) {
        AlarmPreviewDialog(
            alarm = draft,
            use24Hour = settings.use24Hour,
            arabic = s.arabic,
            player = player,
            onDismiss = {
                showAlarmPreview = false
                stopPreview()
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = if (p.dark) Color(0xFF1D1738) else Color.White,
            titleContentColor = p.text,
            textContentColor = p.textMuted,
            shape = RoundedCornerShape(24.dp),
            title = { Text(s.deleteAlarmConfirmTitle, style = MaterialTheme.typography.titleLarge) },
            text = { Text(s.deleteAlarmConfirmBody, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    stopPreview()
                    onDelete?.invoke()
                }) {
                    Text(s.delete, color = p.danger, style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(s.cancel, color = p.textMuted, style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }
}

@Composable
private fun RingtoneOption(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val p = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) p.accentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) p.accent else p.inputBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(p.accent)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Icon(icon, contentDescription = null, tint = if (selected) p.accent else p.textMuted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) p.text else p.textMuted,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Full-alarm preview dialog: plays the configured sound/vibration only; never schedules. */
@Composable
private fun AlarmPreviewDialog(
    alarm: Alarm,
    use24Hour: Boolean,
    arabic: Boolean,
    player: AlarmSoundPlayer,
    onDismiss: () -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        player.start(alarm) { result ->
            if (result == SoundStartResult.FAILED) failed = true
        }
        onDispose { player.stop() }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(horizontal = 10.dp),
            shape = RoundedCornerShape(28.dp),
            color = if (p.dark) Color(0xFF1B1537) else Color.White,
            border = BorderStroke(1.dp, p.border)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(p.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = p.accent,
                        modifier = Modifier.size(38.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(s.previewAlarm, style = MaterialTheme.typography.titleLarge, color = p.text)
                Spacer(Modifier.height(6.dp))
                Text(
                    TimeUtils.formatClock(alarm, use24Hour, arabic),
                    style = MaterialTheme.typography.displayMedium,
                    color = p.text
                )
                Text(
                    alarm.label.ifBlank { if (arabic) "منبه" else "Alarm" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = p.textMuted
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    s.previewAlarmHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = p.textMuted,
                    textAlign = TextAlign.Center
                )
                if (failed) {
                    Spacer(Modifier.height(8.dp))
                    Text(s.previewError, style = MaterialTheme.typography.labelMedium, color = p.danger)
                }
                Spacer(Modifier.height(20.dp))
                PrimaryButton(
                    text = s.stopPreview,
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Filled.PauseCircle
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val state = rememberTimePickerState(initialHour = initialHour.coerceIn(0, 23), initialMinute = initialMinute.coerceIn(0, 59), is24Hour = is24Hour)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .padding(vertical = 12.dp),
            shape = RoundedCornerShape(28.dp),
            color = if (p.dark) Color(0xFF1B1537) else Color.White,
            border = BorderStroke(1.dp, p.border)
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = s.timeLabel, style = MaterialTheme.typography.titleLarge, color = p.text)
                Spacer(Modifier.height(8.dp))
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = p.cardStrong,
                        selectorColor = p.accent,
                        containerColor = Color.Transparent,
                        periodSelectorBorderColor = p.border,
                        clockDialSelectedContentColor = p.onAccent,
                        clockDialUnselectedContentColor = p.text,
                        timeSelectorSelectedContainerColor = p.accent.copy(alpha = 0.30f),
                        timeSelectorSelectedContentColor = p.text,
                        timeSelectorUnselectedContainerColor = p.cardStrong,
                        timeSelectorUnselectedContentColor = p.text,
                        periodSelectorSelectedContainerColor = p.accent.copy(alpha = 0.30f),
                        periodSelectorSelectedContentColor = p.text,
                        periodSelectorUnselectedContainerColor = p.cardStrong,
                        periodSelectorUnselectedContentColor = p.textMuted
                    )
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(s.cancel, color = p.textMuted, style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { onConfirm(state.hour, state.minute) },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = p.onAccent),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp)
                    ) {
                        Text(s.done, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

