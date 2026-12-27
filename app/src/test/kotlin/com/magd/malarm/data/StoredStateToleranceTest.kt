package com.magd.malarm.data

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression tests for stored JSON the current build no longer recognises.
 * Gson leaves enum fields null when the stored constant is unknown; the ringing screen used to
 * crash with an NPE on `ChallengeEngine.generate(null)`. The safe accessors must fall back.
 */
class StoredStateToleranceTest {
    private val gson = Gson()

    @Test
    fun unknownAlarmEnumsFallBackToDefaults() {
        val alarm = gson.fromJson(
            """{"id":7,"hour":6,"challenge":"REMOVED_CHALLENGE","difficulty":"EXTREME","category":"OLD"}""",
            Alarm::class.java
        )
        assertEquals(ChallengeType.MATH, alarm.challengeType)
        assertEquals(ChallengeDifficulty.NORMAL, alarm.difficultyLevel)
        assertEquals(AlarmCategory.GENERAL, alarm.categoryType)
    }

    @Test
    fun unknownSettingsEnumsFallBackToDefaults() {
        val settings = gson.fromJson(
            """{"language":"AR","defaultChallenge":"REMOVED","defaultDifficulty":"EXTREME"}""",
            AppSettings::class.java
        )
        assertEquals(ChallengeType.MATH, settings.defaultChallengeType)
        assertEquals(ChallengeDifficulty.NORMAL, settings.defaultDifficultyLevel)
    }

    @Test
    fun knownEnumsRoundTrip() {
        val alarm = Alarm(id = 3, challenge = ChallengeType.STROOP, difficulty = ChallengeDifficulty.HARD, category = AlarmCategory.PRAYER)
        val restored = gson.fromJson(gson.toJson(alarm), Alarm::class.java)
        assertEquals(ChallengeType.STROOP, restored.challengeType)
        assertEquals(ChallengeDifficulty.HARD, restored.difficultyLevel)
        assertEquals(AlarmCategory.PRAYER, restored.categoryType)
    }
}
