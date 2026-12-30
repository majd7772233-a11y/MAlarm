package com.magd.malarm

import com.magd.malarm.challenge.ChallengeEngine
import com.magd.malarm.challenge.ChallengeLang
import com.magd.malarm.challenge.ChallengeSpec
import com.magd.malarm.challenge.StroopPrompt
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import com.magd.malarm.data.TimeUtils
import com.magd.malarm.ui.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Feature batch: plain "no challenge" alarms, tri-attribute Stroop (word / ink / background),
 * and localized countdown confirmation strings.
 */
class FeatureBatchTest {

    @Test
    fun legacyStroopSpecDefaultsToInkPrompt() {
        // Older stored/legacy specs without background or prompt lists still validate against ink.
        val legacy = ChallengeSpec.Stroop(wordIndices = listOf(0, 1), inkIndices = listOf(3, 4))
        assertEquals(StroopPrompt.INK, legacy.prompt(0))
        assertTrue(ChallengeEngine.isStroopRoundCorrect(legacy, 0, 3))
        assertFalse(ChallengeEngine.isStroopRoundCorrect(legacy, 0, 0))
        assertFalse(ChallengeEngine.isStroopRoundCorrect(legacy, 0, -1))
    }

    @Test
    fun upgradedStroopValidatesEachPromptIndependently() {
        val spec = ChallengeSpec.Stroop(
            wordIndices = listOf(2), inkIndices = listOf(0), bgIndices = listOf(4),
            prompts = listOf(StroopPrompt.BACKGROUND)
        )
        assertTrue(ChallengeEngine.isStroopRoundCorrect(spec, 0, 4))
        assertFalse(ChallengeEngine.isStroopRoundCorrect(spec, 0, 0))
        assertFalse(ChallengeEngine.isStroopRoundCorrect(spec, 0, 2))

        val wordPrompt = spec.copy(prompts = listOf(StroopPrompt.WORD))
        assertTrue(ChallengeEngine.isStroopRoundCorrect(wordPrompt, 0, 2))
        assertFalse(ChallengeEngine.isStroopRoundCorrect(wordPrompt, 0, 4))

        val inkPrompt = spec.copy(prompts = listOf(StroopPrompt.INK))
        assertTrue(ChallengeEngine.isStroopRoundCorrect(inkPrompt, 0, 0))
    }

    @Test
    fun stroopRotationAfterMistakeChangesColoursOrPrompt() {
        val seen = mutableSetOf<String>()
        var spec = ChallengeEngine.generate(ChallengeType.STROOP, ChallengeDifficulty.EASY, ChallengeLang.AR, Random(99))
        seen += ChallengeEngine.signature(spec)
        repeat(12) {
            spec = ChallengeEngine.generateDifferent(
                ChallengeType.STROOP, ChallengeDifficulty.EASY, ChallengeLang.AR,
                avoidSignatures = seen, random = Random(it + 1)
            )
            seen += ChallengeEngine.signature(spec)
        }
        assertTrue("wrong answers must keep rotating to fresh cards", seen.size >= 7)
        assertTrue(spec is ChallengeSpec.Stroop)
        assertEquals((spec as ChallengeSpec.Stroop).prompts.toSet(), StroopPrompt.entries.toSet())
    }

    @Test
    fun plainAlarmHasNoChallengeTypeAndLocalizedCountdown() {
        val alarm = Alarm(hour = 7, minute = 0, challenge = ChallengeType.NO_CHALLENGE)
        assertEquals(ChallengeType.NO_CHALLENGE, alarm.challengeType)
        assertEquals(ChallengeSpec.None, ChallengeEngine.generate(alarm.challengeType, alarm.difficultyLevel, ChallengeLang.AR))
        assertEquals("بدون تحدي", Strings(true).challengeName(ChallengeType.NO_CHALLENGE))
        assertEquals("No challenge", Strings(false).challengeName(ChallengeType.NO_CHALLENGE))
        assertEquals("إيقاف المنبه", Strings(true).ringStopAlarm)
        assertEquals("Stop alarm", Strings(false).ringStopAlarm)
        assertEquals("معاينة المنبه", Strings(true).previewAlarm)
        assertEquals("Preview alarm", Strings(false).previewAlarm)
        assertEquals("تم ضبط المنبه بعد 5 د", Strings(true).alarmSetAfter(TimeUtils.formatCountdown(300_000L, true)))
        assertEquals("Alarm set in 5m", Strings(false).alarmSetAfter(TimeUtils.formatCountdown(300_000L, false)))
        assertEquals(14, ChallengeEngine.activeChallengeTypes.size)
    }

    @Test
    fun stroopPromptLabelsAreLocalizedInBothLanguages() {
        val ar = Strings(true)
        val en = Strings(false)
        assertEquals("اختر لون الخلفية", ar.ringStroopPrompt(StroopPrompt.BACKGROUND))
        assertEquals("Pick the background colour", en.ringStroopPrompt(StroopPrompt.BACKGROUND))
        assertEquals("اختر لون الكلمة", ar.ringStroopPrompt(StroopPrompt.INK))
        assertEquals("Pick the ink colour", en.ringStroopPrompt(StroopPrompt.INK))
        assertEquals("اختر محتوى الكلمة", ar.ringStroopPrompt(StroopPrompt.WORD))
        assertEquals("Pick the word's meaning", en.ringStroopPrompt(StroopPrompt.WORD))
    }
}
