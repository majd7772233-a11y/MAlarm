package com.magd.malarm

import com.magd.malarm.challenge.ChallengeEngine
import com.magd.malarm.challenge.ChallengeLang
import com.magd.malarm.challenge.ChallengeSpec
import com.magd.malarm.data.AlarmEvent
import com.magd.malarm.data.AlarmEventType
import com.magd.malarm.data.AlarmHistory
import com.magd.malarm.data.AlarmTemplates
import com.magd.malarm.data.AppSettings
import com.magd.malarm.data.ChallengeDifficulty
import com.magd.malarm.data.ChallengeType
import com.magd.malarm.data.DailyStat
import com.magd.malarm.data.ProgressCalculator
import com.magd.malarm.data.ProgressData
import com.magd.malarm.data.RepeatDays
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Phase 3 pure-logic tests: new challenges, templates, history cap, insights. */
class Phase3Test {

    @Test
    fun tapCountGeneratesInRangeAndValidates() {
        val random = Random(11)
        for (difficulty in ChallengeDifficulty.entries) {
            repeat(10) {
                val spec = ChallengeEngine.generate(
                    ChallengeType.TAP_COUNT, difficulty, ChallengeLang.EN, random
                ) as ChallengeSpec.TapCount
                assertTrue(spec.targetTaps > 0)
                assertFalse(ChallengeEngine.isTapCountCorrect(spec, spec.targetTaps - 1))
                assertTrue(ChallengeEngine.isTapCountCorrect(spec, spec.targetTaps))
            }
        }
    }

    @Test
    fun guessNumberHintsAndRanges() {
        val easy = ChallengeEngine.generate(
            ChallengeType.GUESS_NUMBER, ChallengeDifficulty.EASY, ChallengeLang.EN, Random(3)
        ) as ChallengeSpec.GuessNumber
        assertEquals(20, easy.maxValue)
        assertTrue(easy.secret in 1..20)
        assertEquals(0, ChallengeEngine.guessHint(easy, easy.secret.toString()))
        assertEquals(-1, ChallengeEngine.guessHint(ChallengeSpec.GuessNumber(15, 20), "10"))
        assertEquals(1, ChallengeEngine.guessHint(ChallengeSpec.GuessNumber(15, 20), "18"))
        assertEquals(null, ChallengeEngine.guessHint(easy, "abc"))
        assertEquals(null, ChallengeEngine.guessHint(easy, "21"))
        val hard = ChallengeEngine.generate(
            ChallengeType.GUESS_NUMBER, ChallengeDifficulty.HARD, ChallengeLang.AR, Random(5)
        ) as ChallengeSpec.GuessNumber
        assertEquals(100, hard.maxValue)
    }

    @Test
    fun newChallengeSignaturesDifferByParameters() {
        assertNotEquals(
            ChallengeEngine.signature(ChallengeSpec.TapCount(10)),
            ChallengeEngine.signature(ChallengeSpec.TapCount(20))
        )
        assertNotEquals(
            ChallengeEngine.signature(ChallengeSpec.GuessNumber(7, 20)),
            ChallengeEngine.signature(ChallengeSpec.GuessNumber(8, 20))
        )
    }

    @Test
    fun templatesProduceValidAlarms() {
        val settings = AppSettings()
        assertTrue(AlarmTemplates.all.isNotEmpty())
        AlarmTemplates.all.forEach { template ->
            val alarm = template.toAlarm(settings)
            assertEquals(template.hour, alarm.hour)
            assertEquals(template.minute, alarm.minute)
            assertEquals(template.repeatDays, alarm.repeatDays)
            assertTrue(alarm.enabled)
            assertTrue(template.name(true).isNotBlank())
            assertTrue(template.name(false).isNotBlank())
        }
        val workdays = AlarmTemplates.all.single { it.id == "work_weekdays" }
        assertEquals(RepeatDays.WEEKDAYS, workdays.repeatDays)
    }

    @Test
    fun historyPrependSortsNewestFirstAndCaps() {
        var events: List<AlarmEvent> = emptyList()
        repeat(AlarmHistory.MAX_EVENTS + 25) { i ->
            events = AlarmHistory.prepend(events, AlarmEvent(AlarmEventType.FIRED, at = i.toLong()))
        }
        assertEquals(AlarmHistory.MAX_EVENTS, events.size)
        assertEquals((AlarmHistory.MAX_EVENTS + 24).toLong(), events.first().at)
        assertTrue(events.zipWithNext().all { (a, b) -> a.at >= b.at })
    }

    @Test
    fun insightsAggregateTotalsBestDayAndAverage() {
        val progress = ProgressData(
            stats = mapOf(
                "2026-12-20" to DailyStat("2026-12-20", fired = 2, successes = 1, snoozes = 1, totalSolveMs = 10_000L),
                "2026-12-21" to DailyStat("2026-12-21", fired = 3, successes = 3, snoozes = 0, totalSolveMs = 30_000L)
            )
        )
        val insights = ProgressCalculator.insights(progress)
        assertEquals(5, insights.totalFired)
        assertEquals(4, insights.totalSuccesses)
        assertEquals(80, insights.successRatePercent)
        assertEquals(1, insights.totalSnoozes)
        assertEquals(10_000L, insights.averageSolveMs)
        assertEquals("2026-12-21", insights.bestDayKey)
        assertEquals(3, insights.bestDaySuccesses)
        assertEquals(2, insights.activeDays)
    }

    @Test
    fun insightsEmptyProgressIsZeros() {
        val insights = ProgressCalculator.insights(ProgressData())
        assertEquals(0, insights.totalFired)
        assertEquals(0L, insights.averageSolveMs)
        assertEquals(null, insights.bestDayKey)
    }
}
