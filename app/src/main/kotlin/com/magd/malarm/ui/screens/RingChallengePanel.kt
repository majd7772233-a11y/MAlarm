package com.magd.malarm.ui.screens

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.magd.malarm.BuildConfig
import com.magd.malarm.challenge.ChallengeEngine
import com.magd.malarm.challenge.ChallengeLang
import com.magd.malarm.challenge.ChallengeSpec
import com.magd.malarm.data.Alarm
import com.magd.malarm.ui.CircleProgress
import com.magd.malarm.ui.GlassCard
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.PrimaryButton
import com.magd.malarm.ui.SecondaryButton
import com.magd.malarm.ui.SelectChip
import com.magd.malarm.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Interactive challenge surface shown over the ringing screen. Each challenge validates locally
 * through the pure [ChallengeEngine] and calls [onSolved] exactly once with steps walked (if any).
 */
@Composable
fun RingChallengePanel(
    alarm: Alarm,
    arabic: Boolean,
    modifier: Modifier = Modifier,
    onSolved: (steps: Int) -> Unit
) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val lang = if (arabic) ChallengeLang.AR else ChallengeLang.EN
    val initialSpec = remember(alarm.id, alarm.challengeType, alarm.difficultyLevel, arabic) {
        ChallengeEngine.generate(alarm.challengeType, alarm.difficultyLevel, lang)
    }
    var spec by remember(alarm.id, alarm.challengeType, alarm.difficultyLevel, arabic) {
        mutableStateOf(initialSpec)
    }
    var rotation by remember(alarm.id, alarm.challengeType, alarm.difficultyLevel, arabic) {
        mutableIntStateOf(0)
    }
    // Signatures already shown this ring session, capped to the recent window so the pool
    // rotates without getting stuck after a long run of wrong answers.
    val recentSignatures = remember(alarm.id, alarm.challengeType, alarm.difficultyLevel, arabic) {
        mutableStateListOf(ChallengeEngine.signature(initialSpec))
    }
    var showError by remember { mutableStateOf(false) }
    var errorTick by remember { mutableIntStateOf(0) }

    // Wrong answer: swap in a fresh prompt of the same challenge type and reset all per-prompt UI.
    val flagWrong: () -> Unit = {
        val next = ChallengeEngine.generateDifferent(
            type = alarm.challengeType,
            difficulty = alarm.difficultyLevel,
            lang = lang,
            avoidSignatures = recentSignatures
        )
        recentSignatures.add(ChallengeEngine.signature(next))
        while (recentSignatures.size > 24) recentSignatures.removeAt(0)
        spec = next
        rotation += 1
        showError = true
        errorTick += 1
    }
    LaunchedEffect(errorTick) {
        if (errorTick > 0) {
            delay(1700)
            showError = false
        }
    }

    val current = spec
    Column(modifier = modifier.fillMaxWidth()) {
        key(rotation, current) {
            when (current) {
                ChallengeSpec.None -> Unit
                is ChallengeSpec.Hold -> HoldChallenge(current, onSolved)
                is ChallengeSpec.Math -> MathChallenge(current, s.arabic, onSolved, flagWrong)
                is ChallengeSpec.TextInput -> TextChallenge(current, s.arabic, onSolved, flagWrong)
                is ChallengeSpec.SortNumbers -> SortChallenge(current, onSolved, flagWrong)
                is ChallengeSpec.OddOneOut -> OddChallenge(current, onSolved, flagWrong)
                is ChallengeSpec.DrawPattern -> PatternChallenge(current, onSolved, flagWrong)
                is ChallengeSpec.Walking -> WalkingChallenge(current, onSolved)
                is ChallengeSpec.ShakeCount -> ShakeChallenge(current, onSolved)
                is ChallengeSpec.Riddle -> RiddleChallenge(current, onSolved, flagWrong)
                is ChallengeSpec.Stroop -> StroopChallenge(current, lang, onSolved, flagWrong)
                is ChallengeSpec.Memory -> MemoryChallenge(current, onSolved, flagWrong)
                is ChallengeSpec.ReverseWord -> ReverseChallenge(current, onSolved, flagWrong)
                is ChallengeSpec.TapCount -> TapCountChallenge(current, onSolved)
                is ChallengeSpec.GuessNumber -> GuessNumberChallenge(current, onSolved, flagWrong)
            }
        }
        if (showError) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = s.ringWrong,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFFFE0E0),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xCCD32F2F))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
private fun Instruction(title: String, subtitle: String? = null) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = p.text, textAlign = TextAlign.Center)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = p.textMuted, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(p.cardStrong)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(10.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(p.accent)
        )
    }
}

@Composable
private fun AnswerField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    numeric: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val p = LocalPalette.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = p.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        shape = RoundedCornerShape(18.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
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
}

@Composable
private fun SubmitButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    PrimaryButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled
    )
}

@Composable
private fun HoldButton(holdMs: Long, onSolved: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val haptic = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var solved by remember { mutableStateOf(false) }

    LaunchedEffect(pressed) {
        if (pressed) {
            val started = SystemClock.elapsedRealtime()
            while (pressed && !solved) {
                val elapsed = SystemClock.elapsedRealtime() - started
                progress = (elapsed.toFloat() / holdMs.toFloat()).coerceIn(0f, 1f)
                if (progress >= 1f) {
                    if (!solved) {
                        solved = true
                        runCatching { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                        onSolved()
                    }
                    break
                }
                delay(16)
            }
        } else if (!solved) {
            progress = 0f
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(210.dp)
                .pointerInput(holdMs) {
                    detectTapGestures(
                        onPress = {
                            pressed = true
                            try {
                                tryAwaitRelease()
                            } finally {
                                pressed = false
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            CircleProgress(
                progress = progress,
                modifier = Modifier.size(210.dp),
                strokeWidth = 14.dp,
                color = p.accent,
                trackColor = p.cardStrong
            ) {
                Box(
                    modifier = Modifier
                        .size(156.dp)
                        .clip(CircleShape)
                        .background(if (pressed) p.accent.copy(alpha = 0.22f) else p.card)
                        .border(1.dp, if (pressed) p.accent else p.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (progress >= 1f) Icons.Filled.LockOpen else Icons.Filled.Fingerprint,
                            contentDescription = null,
                            tint = if (pressed) p.accent else p.text,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = s.ringHold,
                            style = MaterialTheme.typography.titleSmall,
                            color = p.text,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(text = s.ringHoldHint, style = MaterialTheme.typography.bodySmall, color = p.textMuted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HoldChallenge(spec: ChallengeSpec.Hold, onSolved: (Int) -> Unit) {
    HoldButton(spec.holdMs) { onSolved(0) }
}

@Composable
private fun MathChallenge(spec: ChallengeSpec.Math, arabic: Boolean, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var answer by remember { mutableStateOf("") }
    var solved by remember { mutableStateOf(false) }

    fun submit() {
        if (solved) return
        if (ChallengeEngine.isMathCorrect(spec, answer)) {
            solved = true
            onSolved(0)
        } else {
            onWrong()
            answer = ""
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringMathTitle)
        Spacer(Modifier.height(12.dp))
        GlassCard(
            containerColor = p.accentSoft,
            borderColor = p.accent.copy(alpha = 0.32f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 22.dp)
        ) {
            Text(
                text = "\u200E${spec.question} = ?\u200E",
                style = MaterialTheme.typography.displayMedium,
                color = p.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))
        AnswerField(
            value = answer,
            onChange = { if (it.length <= 6 && it.all { c -> c.isDigit() || c == '-' }) answer = it },
            placeholder = s.ringAnswerHint,
            numeric = true,
            onDone = { submit() }
        )
        Spacer(Modifier.height(10.dp))
        SubmitButton(s.ringSubmit, answer.isNotBlank()) { submit() }
    }
}

@Composable
private fun TextChallenge(spec: ChallengeSpec.TextInput, arabic: Boolean, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var answer by remember { mutableStateOf("") }
    var solved by remember { mutableStateOf(false) }

    fun submit() {
        if (solved) return
        if (ChallengeEngine.isTextCorrect(spec, answer, arabic)) {
            solved = true
            onSolved(0)
        } else {
            onWrong()
            answer = ""
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringTextTitle)
        Spacer(Modifier.height(12.dp))
        GlassCard(
            containerColor = p.accentSoft,
            borderColor = p.accent.copy(alpha = 0.32f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
        ) {
            Text(
                text = spec.phrase,
                style = MaterialTheme.typography.titleLarge,
                color = p.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))
        AnswerField(
            value = answer,
            onChange = { if (it.length <= 80) answer = it },
            placeholder = s.ringTextHint,
            numeric = false,
            onDone = { submit() }
        )
        Spacer(Modifier.height(10.dp))
        SubmitButton(s.ringSubmit, answer.isNotBlank()) { submit() }
    }
}

@Composable
private fun ReverseChallenge(spec: ChallengeSpec.ReverseWord, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var answer by remember { mutableStateOf("") }
    var solved by remember { mutableStateOf(false) }

    fun submit() {
        if (solved) return
        if (ChallengeEngine.isReverseCorrect(spec, answer)) {
            solved = true
            onSolved(0)
        } else {
            onWrong()
            answer = ""
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringReverseTitle)
        Spacer(Modifier.height(12.dp))
        GlassCard(
            containerColor = p.accentSoft,
            borderColor = p.accent.copy(alpha = 0.32f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 18.dp)
        ) {
            Text(
                text = spec.word,
                style = MaterialTheme.typography.displayMedium,
                color = p.points,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))
        AnswerField(
            value = answer,
            onChange = { if (it.length <= 24) answer = it },
            placeholder = s.ringReverseHint,
            numeric = false,
            onDone = { submit() }
        )
        Spacer(Modifier.height(10.dp))
        SubmitButton(s.ringSubmit, answer.isNotBlank()) { submit() }
    }
}

@Composable
private fun MemoryChallenge(spec: ChallengeSpec.Memory, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var showing by remember { mutableStateOf(true) }
    var answer by remember { mutableStateOf("") }
    var solved by remember { mutableStateOf(false) }
    val showMs = 1800L + spec.code.length * 450L

    LaunchedEffect(Unit) {
        delay(showMs)
        showing = false
    }

    fun submit() {
        if (solved) return
        if (ChallengeEngine.isMemoryCorrect(spec, answer)) {
            solved = true
            onSolved(0)
        } else {
            onWrong()
            answer = ""
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringMemoryTitle, if (showing) s.ringMemoryShow else null)
        Spacer(Modifier.height(14.dp))
        if (showing) {
            ProgressBar(fraction = 1f)
            Spacer(Modifier.height(16.dp))
            GlassCard(
                containerColor = p.accentSoft,
                borderColor = p.accent.copy(alpha = 0.32f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 20.dp)
            ) {
                Text(
                    text = spec.code.toCharArray().joinToString("  "),
                    style = MaterialTheme.typography.displayMedium.copy(textDirection = TextDirection.Ltr),
                    color = p.points,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            AnswerField(
                value = answer,
                onChange = { if (it.length <= spec.code.length && it.all { c -> c.isDigit() }) answer = it },
                placeholder = s.ringMemoryHint,
                numeric = true,
                onDone = { submit() }
            )
            Spacer(Modifier.height(10.dp))
            SubmitButton(s.ringSubmit, answer.isNotBlank()) { submit() }
        }
    }
}

@Composable
private fun SortChallenge(spec: ChallengeSpec.SortNumbers, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val displayNumbers = remember(spec) { spec.numbers.shuffled() }
    val sorted = remember(spec) { spec.numbers.sorted() }
    val tapped = remember { mutableStateListOf<Int>() }
    var solved by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringSortTitle)
        Spacer(Modifier.height(14.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            displayNumbers.forEachIndexed { index, number ->
                val order = tapped.indexOf(index)
                val selected = order >= 0
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) p.accent else p.cardStrong)
                        .border(1.dp, if (selected) p.accent else p.border, RoundedCornerShape(18.dp))
                        .clickable(enabled = !selected && !solved) {
                            if (solved) return@clickable
                            if (number == sorted[tapped.size]) {
                                tapped.add(index)
                                if (tapped.size == sorted.size) {
                                    if (ChallengeEngine.isSortCorrect(spec, tapped.map { displayNumbers[it] })) {
                                        solved = true
                                        onSolved(0)
                                    }
                                }
                            } else {
                                onWrong()
                                tapped.clear()
                            }
                        }
                        .padding(horizontal = 22.dp, vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = number.toString(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (selected) p.onAccent else p.text
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        ProgressBar(fraction = tapped.size.toFloat() / sorted.size.coerceAtLeast(1))
        Spacer(Modifier.height(8.dp))
        Text(
            text = tapped.joinToString("  ←  ") { displayNumbers[it].toString() }.ifEmpty { "—" },
            style = MaterialTheme.typography.labelMedium,
            color = p.textMuted
        )
    }
}

@Composable
private fun OddChallenge(spec: ChallengeSpec.OddOneOut, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var solved by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringOddTitle)
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            spec.items.chunked(3).forEachIndexed { rowIndex, rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    rowItems.forEachIndexed { colIndex, symbol ->
                        val index = rowIndex * 3 + colIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(p.card)
                                .border(1.dp, p.border, RoundedCornerShape(18.dp))
                                .clickable(enabled = !solved) {
                                    if (ChallengeEngine.isOddCorrect(spec, index)) {
                                        solved = true
                                        onSolved(0)
                                    } else {
                                        onWrong()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = symbol,
                                style = MaterialTheme.typography.headlineLarge,
                                color = p.text
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PatternChallenge(spec: ChallengeSpec.DrawPattern, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var showing by remember { mutableStateOf(true) }
    val selected = remember { mutableStateListOf<Int>() }
    var solved by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(2400)
        showing = false
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringPatternTitle, if (showing) s.ringPatternWatch else null)
        Spacer(Modifier.height(10.dp))
        ProgressBar(fraction = if (showing) 1f else selected.size.toFloat() / spec.pattern.size.coerceAtLeast(1))
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            (0 until 3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    (0 until 3).forEach { col ->
                        val cell = row * 3 + col
                        val lit = if (showing) spec.pattern.contains(cell) else selected.contains(cell)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (lit) p.accent else p.card)
                                .border(1.dp, if (lit) p.accent else p.border, RoundedCornerShape(18.dp))
                                .clickable(enabled = !showing && !solved) {
                                    if (solved) return@clickable
                                    if (selected.contains(cell)) {
                                        selected.remove(cell)
                                    } else {
                                        selected.add(cell)
                                        if (selected.size == spec.pattern.size) {
                                            if (ChallengeEngine.isPatternCorrect(spec, selected.toSet())) {
                                                solved = true
                                                onSolved(0)
                                            } else {
                                                onWrong()
                                                selected.clear()
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (lit) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(if (showing) p.onAccent else p.onAccent)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiddleChallenge(spec: ChallengeSpec.Riddle, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var wrongIndex by remember { mutableStateOf<Int?>(null) }
    var solved by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringRiddleTitle)
        Spacer(Modifier.height(12.dp))
        GlassCard(
            containerColor = p.accentSoft,
            borderColor = p.accent.copy(alpha = 0.32f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
        ) {
            Text(
                text = spec.question,
                style = MaterialTheme.typography.titleMedium,
                color = p.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            spec.options.forEachIndexed { index, option ->
                val isWrong = wrongIndex == index
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isWrong) p.danger.copy(alpha = 0.18f) else p.card)
                        .border(1.dp, if (isWrong) p.danger else p.border, RoundedCornerShape(16.dp))
                        .clickable(enabled = !solved) {
                            if (ChallengeEngine.isRiddleCorrect(spec, index)) {
                                solved = true
                                onSolved(0)
                            } else {
                                wrongIndex = index
                                onWrong()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isWrong) p.danger.copy(alpha = 0.25f) else p.cardStrong),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ('A' + index).toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isWrong) p.danger else p.accent
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(text = option, style = MaterialTheme.typography.bodyLarge, color = p.text)
                }
            }
        }
    }
}

@Composable
private fun StroopChallenge(spec: ChallengeSpec.Stroop, lang: ChallengeLang, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var round by remember { mutableIntStateOf(0) }
    var solved by remember { mutableStateOf(false) }
    val total = spec.inkIndices.size
    val safeRound = round.coerceIn(0, (total - 1).coerceAtLeast(0))
    val wordIndex = spec.wordIndices[safeRound]
    val inkIndex = spec.inkIndices[safeRound]
    val bgIndex = spec.bgIndex(safeRound)
    val prompt = spec.prompt(safeRound)
    val inkColor = Color(ChallengeEngine.stroopColors[inkIndex].argb.toInt())
    val bgColor = if (bgIndex in ChallengeEngine.stroopColors.indices) {
        Color(ChallengeEngine.stroopColors[bgIndex].argb.toInt())
    } else p.accentSoft

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(
            s.ringStroopPrompt(prompt),
            "${s.ringStroopTitle} • ${s.ringStroopProgress(safeRound + 1, total)}"
        )
        Spacer(Modifier.height(12.dp))
        ProgressBar(fraction = (safeRound.toFloat()) / total.coerceAtLeast(1))
        Spacer(Modifier.height(14.dp))
        // The word is drawn in [inkColor] on a [bgColor] tile while naming a third colour
        // ([wordIndex]): the player must pick the attribute named by [prompt].
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(bgColor)
                .border(2.dp, p.border, RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 26.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = ChallengeEngine.colorName(wordIndex, lang),
                style = MaterialTheme.typography.displayMedium,
                color = inkColor,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(14.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChallengeEngine.stroopColors.forEachIndexed { colorIndex, color ->
                val swatch = Color(color.argb.toInt())
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(p.cardStrong)
                        .border(1.dp, p.border, RoundedCornerShape(999.dp))
                        .clickable(enabled = !solved) {
                            if (ChallengeEngine.isStroopRoundCorrect(spec, safeRound, colorIndex)) {
                                if (safeRound >= total - 1) {
                                    solved = true
                                    onSolved(0)
                                } else {
                                    round = safeRound + 1
                                }
                            } else {
                                // Wrong answer rotates to a fresh card (new colours + prompts).
                                onWrong()
                                round = 0
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = if (lang == ChallengeLang.AR) color.nameAr else color.nameEn,
                        style = MaterialTheme.typography.labelMedium,
                        color = p.text
                    )
                }
            }
        }
    }
}

// ---------------- Sensor challenges ----------------

@Composable
private fun rememberAccelerometer(): Sensor? {
    val context = LocalContext.current
    return remember(context) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
}

@Composable
private fun SensorEffect(sensor: Sensor, onSample: (Float, Float, Float, Long) -> Unit) {
    val context = LocalContext.current
    val currentOnSample by rememberUpdatedState(onSample)
    DisposableEffect(sensor) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        if (manager == null) {
            onDispose { }
        } else {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val values = event.values
                    if (values.size >= 3) {
                        currentOnSample(values[0], values[1], values[2], SystemClock.elapsedRealtime())
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            onDispose { manager.unregisterListener(listener) }
        }
    }
}

@Composable
private fun WalkingChallenge(spec: ChallengeSpec.Walking, onSolved: (Int) -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val sensor = rememberAccelerometer()
    if (sensor == null) {
        Instruction(s.ringNoSensor, s.ringHoldHint)
        Spacer(Modifier.height(14.dp))
        HoldButton(3000L) { onSolved(0) }
        return
    }

    var steps by remember { mutableIntStateOf(0) }
    var high by remember { mutableStateOf(false) }
    var lastStepAt by remember { mutableLongStateOf(0L) }
    var smooth by remember { mutableFloatStateOf(0f) }
    var completed by remember { mutableStateOf(false) }

    SensorEffect(sensor) { x, y, z, time ->
        if (completed) return@SensorEffect
        val magnitude = sqrt(x * x + y * y + z * z)
        val linear = abs(magnitude - 9.81f)
        smooth = smooth * 0.55f + linear * 0.45f
        if (!high && smooth > 2.3f && time - lastStepAt > 260L) {
            high = true
            lastStepAt = time
            steps += 1
        } else if (high && smooth < 0.9f) {
            high = false
        }
    }
    LaunchedEffect(steps) {
        if (!completed && steps >= spec.targetSteps) {
            completed = true
            onSolved(steps)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringWalkingTitle, s.ringWalkingHint)
        Spacer(Modifier.height(18.dp))
        Box(contentAlignment = Alignment.Center) {
            CircleProgress(
                progress = steps.toFloat() / spec.targetSteps,
                modifier = Modifier.size(170.dp),
                strokeWidth = 12.dp,
                color = p.accent,
                trackColor = p.cardStrong
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = steps.toString(),
                        style = MaterialTheme.typography.displayMedium,
                        color = p.text
                    )
                    Text(
                        text = s.targetOf(spec.targetSteps),
                        style = MaterialTheme.typography.titleMedium,
                        color = p.textMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = s.ringWalkingProgress(steps.coerceAtMost(spec.targetSteps), spec.targetSteps),
            style = MaterialTheme.typography.titleSmall,
            color = p.accent
        )
        if (BuildConfig.DEBUG) {
            Spacer(Modifier.height(14.dp))
            SecondaryButton(
                text = s.ringDebugSkip,
                onClick = {
                    if (!completed) {
                        completed = true
                        onSolved(spec.targetSteps)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                contentColor = p.warning,
                borderColor = p.warning.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
private fun TapCountChallenge(spec: ChallengeSpec.TapCount, onSolved: (Int) -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var taps by remember { mutableIntStateOf(0) }
    var solved by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringTapTitle)
        Spacer(Modifier.height(12.dp))
        Text(
            text = s.ringTapCount(taps, spec.targetTaps),
            style = MaterialTheme.typography.displayMedium,
            color = p.points,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(14.dp))
        SecondaryButton(
            text = s.ringTapButton,
            onClick = {
                if (solved) return@SecondaryButton
                taps++
                if (ChallengeEngine.isTapCountCorrect(spec, taps)) {
                    solved = true
                    onSolved(0)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            icon = Icons.Filled.TouchApp
        )
    }
}

@Composable
private fun GuessNumberChallenge(spec: ChallengeSpec.GuessNumber, onSolved: (Int) -> Unit, onWrong: () -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    var answer by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf<Int?>(null) }
    var solved by remember { mutableStateOf(false) }

    fun submit() {
        if (solved) return
        when (ChallengeEngine.guessHint(spec, answer)) {
            0 -> {
                solved = true
                onSolved(0)
            }
            -1 -> hint = -1
            1 -> hint = 1
            else -> onWrong() // not a number / out of range counts as a wrong try
        }
        if (!solved) answer = ""
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction("${s.ringGuessTitle} ${spec.maxValue}")
        Spacer(Modifier.height(12.dp))
        AnswerField(
            value = answer,
            onChange = { if (it.length <= 6) answer = it },
            placeholder = "1–${spec.maxValue}",
            numeric = true,
            onDone = { submit() }
        )
        val hintText = when (hint) {
            -1 -> s.ringGuessHigher
            1 -> s.ringGuessLower
            else -> null
        }
        if (hintText != null) {
            Spacer(Modifier.height(10.dp))
            Text(text = hintText, style = MaterialTheme.typography.bodyMedium, color = p.textMuted)
        }
        Spacer(Modifier.height(10.dp))
        SubmitButton(s.ringSubmit, answer.isNotBlank()) { submit() }
    }
}

@Composable
private fun ShakeChallenge(spec: ChallengeSpec.ShakeCount, onSolved: (Int) -> Unit) {
    val p = LocalPalette.current
    val s = LocalStrings.current
    val sensor = rememberAccelerometer()
    if (sensor == null) {
        Instruction(s.ringNoSensor, s.ringHoldHint)
        Spacer(Modifier.height(14.dp))
        HoldButton(3000L) { onSolved(0) }
        return
    }

    var shakes by remember { mutableIntStateOf(0) }
    var high by remember { mutableStateOf(false) }
    var lastShakeAt by remember { mutableLongStateOf(0L) }
    var completed by remember { mutableStateOf(false) }

    SensorEffect(sensor) { x, y, z, time ->
        if (completed) return@SensorEffect
        val magnitude = sqrt(x * x + y * y + z * z)
        if (!high && magnitude > 16.5f && time - lastShakeAt > 200L) {
            high = true
            lastShakeAt = time
            shakes += 1
        } else if (high && magnitude < 11.5f) {
            high = false
        }
    }
    LaunchedEffect(shakes) {
        if (!completed && shakes >= spec.targetShakes) {
            completed = true
            onSolved(0)
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Instruction(s.ringShakeTitle, s.ringShakeHint)
        Spacer(Modifier.height(18.dp))
        Box(contentAlignment = Alignment.Center) {
            CircleProgress(
                progress = shakes.toFloat() / spec.targetShakes,
                modifier = Modifier.size(170.dp),
                strokeWidth = 12.dp,
                color = p.points,
                trackColor = p.cardStrong
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = shakes.toString(),
                        style = MaterialTheme.typography.displayMedium,
                        color = p.text
                    )
                    Text(
                        text = s.targetOf(spec.targetShakes),
                        style = MaterialTheme.typography.titleMedium,
                        color = p.textMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = s.ringShakeProgress(shakes.coerceAtMost(spec.targetShakes), spec.targetShakes),
            style = MaterialTheme.typography.titleSmall,
            color = p.points
        )
        if (BuildConfig.DEBUG) {
            Spacer(Modifier.height(14.dp))
            SecondaryButton(
                text = s.ringDebugSkip,
                onClick = {
                    if (!completed) {
                        completed = true
                        onSolved(0)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                contentColor = p.warning,
                borderColor = p.warning.copy(alpha = 0.45f)
            )
        }
    }
}
