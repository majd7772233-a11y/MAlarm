package com.magd.malarm

import com.google.gson.Gson
import com.magd.malarm.alarm.AlarmDismissPolicy
import com.magd.malarm.challenge.ChallengeEngine
import com.magd.malarm.challenge.ChallengeLang
import com.magd.malarm.challenge.ChallengeSpec
import com.magd.malarm.data.AppLanguage
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.BackupCodec
import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import com.magd.malarm.data.StoreSchema
import com.magd.malarm.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Regression tests for the 1.0.3 review, phase 1: user-disabled repeating alarms must never be
 * re-enabled by dismiss logic, Stroop cards must keep a legible ink/background contrast, and
 * corrupt import documents must normalise instead of crashing the UI.
 */
class ReviewPhase1Test {

    @Test
    fun dismissRespectsUserDisabledStateForRepeatingAlarms() {
        // Finding 4: disabling during ringing wins over the post-ring reschedule.
        assertFalse(AlarmDismissPolicy.enabledAfterDismiss(latestEnabled = false, isRepeating = true))
        assertTrue(AlarmDismissPolicy.enabledAfterDismiss(latestEnabled = true, isRepeating = true))
        // One-time alarms are always off after their ring is dismissed.
        assertFalse(AlarmDismissPolicy.enabledAfterDismiss(latestEnabled = true, isRepeating = false))
        assertFalse(AlarmDismissPolicy.enabledAfterDismiss(latestEnabled = false, isRepeating = false))
    }

    @Test
    fun stroopCardsKeepLegibleInkOnBackgroundContrast() {
        val random = Random(4242)
        repeat(40) {
            val spec = ChallengeEngine.generate(
                ChallengeType.STROOP, ChallengeDifficulty.NORMAL, ChallengeLang.AR, random
            ) as ChallengeSpec.Stroop
            spec.inkIndices.indices.forEach { round ->
                val ink = ChallengeEngine.stroopColors[spec.inkIndices[round]].argb
                val bg = ChallengeEngine.stroopColors[spec.bgIndices[round]].argb
                val ratio = ChallengeEngine.contrastRatio(ink, bg)
                assertTrue("round $round contrast $ratio too low", ratio >= 2.5)
                assertEquals(3, setOf(spec.wordIndices[round], spec.inkIndices[round], spec.bgIndices[round]).size)
            }
        }
        // Extremes of the WCAG scale behave sanely.
        assertEquals(21.0, ChallengeEngine.contrastRatio(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(1.0, ChallengeEngine.contrastRatio(0xFF808080, 0xFF808080), 0.0001)
    }

    @Test
    fun corruptSettingsDocumentNormalisesInsteadOfCrashing() {
        val gson = Gson()
        // Missing/invalid enum values arrive as nulls after Gson reflection (finding 10).
        val raw = gson.fromJson("""{"themeMode":"NOPE","language":null,"fontSizeSp":-3}""", AppSettings::class.java)
        val fixed = StoreSchema.normaliseSettings(raw)
        assertEquals(ThemeMode.DARK, fixed.themeMode)
        assertEquals(AppLanguage.AR, fixed.language)
        assertEquals(12, fixed.fontSizeSp)
    }

    @Test
    fun fontScaleFollowsSystemByDefaultAndClampsCustomMode() {
        // Finding 11: system scale is honoured (clamped), app slider is relative to 12sp.
        assertEquals(1.0f, com.magd.malarm.data.FontScalePolicy.effectiveScale(true, 1.0f, 24), 0.0001f)
        assertEquals(1.3f, com.magd.malarm.data.FontScalePolicy.effectiveScale(true, 1.3f, 12), 0.0001f)
        assertEquals(1.6f, com.magd.malarm.data.FontScalePolicy.effectiveScale(true, 2.5f, 12), 0.0001f)
        assertEquals(1.0f, com.magd.malarm.data.FontScalePolicy.effectiveScale(false, 1.5f, 12), 0.0001f)
        assertEquals(1.5f, com.magd.malarm.data.FontScalePolicy.effectiveScale(false, 1.0f, 18), 0.0001f)
        assertEquals(2f, com.magd.malarm.data.FontScalePolicy.effectiveScale(false, 1.0f, 24), 0.0001f)
    }

    @Test
    fun corruptImportProducesSafeStateOrCleanFailure() {
        val gson = Gson()
        val json = """{"app":"MAlarm","schemaVersion":2,"exportedAt":1,"alarms":[{"id":1,"hour":7,"minute":0}],"settings":{"themeMode":null},"progress":null,"history":[{"type":"FIRED","alarmId":0,"label":"x","at":0},{"type":"SOLVED","alarmId":1,"label":"ok","at":5}]}"""
        val result = BackupCodec.importJson(json, gson)
        assertTrue(result is BackupCodec.ImportResult.Success)
        val success = result as BackupCodec.ImportResult.Success
        assertEquals(ThemeMode.DARK, success.state.settings.themeMode)
        assertTrue(success.state.alarms.single().uid.isNotBlank())
        // Invalid history rows are dropped, valid ones kept.
        assertEquals(1, success.history.size)
        assertEquals("ok", success.history.single().label)
    }
}
