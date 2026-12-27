package com.magd.malarm.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressCalculatorTest {

    private fun stat(
        date: String,
        fired: Int = 1,
        successes: Int = 1,
        snoozes: Int = 0,
        steps: Int = 0,
        totalSolveMs: Long = 0L,
        fastSolves: Int = 0,
        noSnoozeSuccesses: Int = 0,
        earlyBird: Int = 0,
        snoozedOnDay: Boolean = false
    ) = DailyStat(
        date = date,
        fired = fired,
        successes = successes,
        snoozes = snoozes,
        steps = steps,
        totalSolveMs = totalSolveMs,
        fastSolves = fastSolves,
        noSnoozeSuccesses = noSnoozeSuccesses,
        earlyBird = earlyBird,
        snoozedOnDay = snoozedOnDay
    )

    // ---------- Levels ----------

    @Test
    fun levelThresholds() {
        assertEquals(1, ProgressCalculator.levelFor(0))
        assertEquals(1, ProgressCalculator.levelFor(99))
        assertEquals(2, ProgressCalculator.levelFor(100))
        assertEquals(2, ProgressCalculator.levelFor(249))
        assertEquals(3, ProgressCalculator.levelFor(250))
        assertEquals(4, ProgressCalculator.levelFor(450))
        assertEquals(5, ProgressCalculator.levelFor(700))
        assertEquals(6, ProgressCalculator.levelFor(1000))
        assertEquals(7, ProgressCalculator.levelFor(1400))
        assertEquals(8, ProgressCalculator.levelFor(1900))
        assertEquals(9, ProgressCalculator.levelFor(2500))
        assertEquals(10, ProgressCalculator.levelFor(3200))
        assertEquals(10, ProgressCalculator.levelFor(999_999))
        assertEquals(1, ProgressCalculator.levelFor(-50))
    }

    @Test
    fun levelProgressWithinAndAcrossLevels() {
        assertEquals(0f, ProgressCalculator.levelProgress(0), 0.0001f)
        assertEquals(0.5f, ProgressCalculator.levelProgress(50), 0.0001f)
        // 100 is exactly the start of level 2
        assertEquals(0f, ProgressCalculator.levelProgress(100), 0.0001f)
        // level 2 spans 100..250, midpoint 175
        assertEquals(0.5f, ProgressCalculator.levelProgress(175), 0.0001f)
        assertEquals(1f, ProgressCalculator.levelProgress(3200), 0.0001f)
        assertEquals(1f, ProgressCalculator.levelProgress(5000), 0.0001f)
    }

    @Test
    fun pointsToNextLevel() {
        assertEquals(100, ProgressCalculator.pointsToNextLevel(0))
        assertEquals(1, ProgressCalculator.pointsToNextLevel(99))
        assertEquals(150, ProgressCalculator.pointsToNextLevel(100))
        assertEquals(0, ProgressCalculator.pointsToNextLevel(3200))
        assertEquals(0, ProgressCalculator.pointsToNextLevel(4500))
    }

    // ---------- Dates ----------

    @Test
    fun shiftDateKeyHandlesMonthAndYearBoundaries() {
        assertEquals("2026-03-02", TimeUtils.shiftDateKey("2026-03-01", 1))
        assertEquals("2026-03-01", TimeUtils.shiftDateKey("2026-02-28", 1))
        assertEquals("2026-03-01", TimeUtils.shiftDateKey("2026-03-02", -1))
        assertEquals("2026-01-01", TimeUtils.shiftDateKey("2025-12-31", 1))
        assertEquals("2025-12-31", TimeUtils.shiftDateKey("2026-01-01", -1))
        assertEquals("2024-02-29", TimeUtils.shiftDateKey("2024-03-01", -1))
        assertEquals("2026-02-28", TimeUtils.shiftDateKey("2026-03-01", -1))
        assertEquals("2026-03-01", TimeUtils.shiftDateKey("2026-03-01", 0))
    }

    // ---------- Streaks ----------

    @Test
    fun currentStreakCountsConsecutiveDaysEndingTodayOrYesterday() {
        assertEquals(0, ProgressCalculator.computeCurrentStreak(emptySet(), "2026-03-10"))
        assertEquals(1, ProgressCalculator.computeCurrentStreak(setOf("2026-03-10"), "2026-03-10"))
        // today missing, but yesterday and day before present -> streak still alive
        assertEquals(
            2,
            ProgressCalculator.computeCurrentStreak(setOf("2026-03-08", "2026-03-09"), "2026-03-10")
        )
        // full three days including today
        assertEquals(
            3,
            ProgressCalculator.computeCurrentStreak(setOf("2026-03-08", "2026-03-09", "2026-03-10"), "2026-03-10")
        )
        // gap breaks the streak
        assertEquals(
            1,
            ProgressCalculator.computeCurrentStreak(
                setOf("2026-03-06", "2026-03-07", "2026-03-10"),
                "2026-03-10"
            )
        )
        // neither today nor yesterday -> 0
        assertEquals(0, ProgressCalculator.computeCurrentStreak(setOf("2026-03-08"), "2026-03-10"))
    }

    @Test
    fun bestNoSnoozeStreakCountsOnlyCleanConsecutiveDays() {
        assertEquals(0, ProgressCalculator.computeBestNoSnoozeStreak(emptyMap()))

        // 1st, 2nd, 3rd clean; 4th snoozed; 5th clean; 7th clean (6th missing) -> best 3
        val stats = mapOf(
            "2026-03-01" to stat("2026-03-01", noSnoozeSuccesses = 1),
            "2026-03-02" to stat("2026-03-02", noSnoozeSuccesses = 1),
            "2026-03-03" to stat("2026-03-03", noSnoozeSuccesses = 2),
            "2026-03-04" to stat("2026-03-04", noSnoozeSuccesses = 1, snoozes = 1, snoozedOnDay = true),
            "2026-03-05" to stat("2026-03-05", noSnoozeSuccesses = 1),
            "2026-03-07" to stat("2026-03-07", noSnoozeSuccesses = 1)
        )
        assertEquals(3, ProgressCalculator.computeBestNoSnoozeStreak(stats))

        // month boundary consecutive
        val boundary = mapOf(
            "2026-02-27" to stat("2026-02-27", noSnoozeSuccesses = 1),
            "2026-02-28" to stat("2026-02-28", noSnoozeSuccesses = 1),
            "2026-03-01" to stat("2026-03-01", noSnoozeSuccesses = 1)
        )
        assertEquals(3, ProgressCalculator.computeBestNoSnoozeStreak(boundary))

        // a day with only snoozes never counts
        val onlySnooze = mapOf(
            "2026-03-01" to stat("2026-03-01", successes = 0, snoozes = 1, noSnoozeSuccesses = 0, snoozedOnDay = true)
        )
        assertEquals(0, ProgressCalculator.computeBestNoSnoozeStreak(onlySnooze))
    }

    // ---------- Evaluation ----------

    @Test
    fun evaluateAggregatesTotalsAndRates() {
        val progress = ProgressData(
            stats = mapOf(
                "2026-03-09" to stat(
                    "2026-03-09", fired = 2, successes = 2, snoozes = 1, steps = 40,
                    totalSolveMs = 12_000L, fastSolves = 1, noSnoozeSuccesses = 1, earlyBird = 1
                ),
                "2026-03-10" to stat(
                    "2026-03-10", fired = 2, successes = 1, snoozes = 0, steps = 15,
                    totalSolveMs = 8_000L, fastSolves = 1, noSnoozeSuccesses = 1, earlyBird = 0
                )
            ),
            points = 120,
            completedChallengeTypes = setOf("MATH", "HOLD"),
            lateNightSets = 1,
            bestStreak = 4,
            bestNoSnoozeStreak = 2
        )
        val summary = ProgressCalculator.evaluate(progress, "2026-03-10")
        assertEquals(4, summary.totalFired)
        assertEquals(3, summary.totalSuccesses)
        assertEquals(1, summary.totalSnoozes)
        assertEquals(55, summary.totalSteps)
        assertEquals(20_000L, summary.totalSolveMs)
        assertEquals(2, summary.fastSolves)
        assertEquals(1, summary.earlyBird)
        assertEquals(0.75f, summary.successRate, 0.0001f)
        assertEquals(2, summary.currentStreak)
        assertEquals(4, summary.bestStreak)
        assertEquals(2, summary.bestNoSnoozeStreak)
        assertEquals(2, summary.noSnoozeDays) // 03-10 clean, 03-09 had a snooze
        assertEquals(2, summary.completedChallenges)
    }

    @Test
    fun evaluateEmptyProgressIsZeroed() {
        val summary = ProgressCalculator.evaluate(ProgressData(), "2026-03-10")
        assertEquals(0, summary.totalFired)
        assertEquals(0, summary.totalSuccesses)
        assertEquals(0f, summary.successRate, 0.0001f)
        assertEquals(0, summary.currentStreak)
        assertEquals(0, summary.bestStreak)
    }

    // ---------- Achievements ----------

    @Test
    fun achievementsCatalogueIsWellFormed() {
        val all = Achievements.all
        assertEquals(14, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.target > 0 })
    }

    @Test
    fun achievementProgressTracksSummaryAndProgress() {
        val progress = ProgressData(
            stats = mapOf(
                "2026-03-09" to stat(
                    "2026-03-09", fired = 1, successes = 1, steps = 60, fastSolves = 1,
                    noSnoozeSuccesses = 1, earlyBird = 1
                ),
                "2026-03-10" to stat(
                    "2026-03-10", fired = 1, successes = 1, steps = 30, fastSolves = 1,
                    noSnoozeSuccesses = 1, earlyBird = 1
                )
            ),
            points = 480,
            completedChallengeTypes = setOf("MATH", "RIDDLE", "HOLD"),
            lateNightSets = 2,
            bestStreak = 2,
            bestNoSnoozeStreak = 0
        )
        val summary = ProgressCalculator.evaluate(progress, "2026-03-10")
        fun def(id: String) = Achievements.all.first { it.id == id }
        fun value(id: String) = ProgressCalculator.achievementProgress(def(id), progress, summary)

        assertEquals(2, value("WEEK_WARRIOR")) // no-snooze streak computed = 2
        assertEquals(90, value("STEP_MASTER"))
        assertEquals(90, value("STEP_LEGEND"))
        assertEquals(2, value("ALARM_PRO"))
        assertEquals(1, value("LIGHTNING"))
        assertEquals(2, value("FAST_10"))
        assertEquals(1, value("EARLY_BIRD")) // achievement target is 1 (single early wake-up)
        assertEquals(2, value("COMBO_KING"))
        assertEquals(2, value("STREAK_MASTER"))
        assertEquals(1, value("NIGHT_OWL")) // achievement target is 1
        assertEquals(1, value("FIRST_STEP"))
        assertEquals(480, value("POINTS_500"))
        assertEquals(3, value("EXPLORER"))
        assertEquals(2, value("NO_SNOOZE_30"))
        assertTrue(value("POINTS_500") < def("POINTS_500").target)
        assertFalse(value("LIGHTNING") > def("LIGHTNING").target)
    }

    @Test
    fun achievementProgressIsCappedAtTarget() {
        val progress = ProgressData(
            stats = mapOf(
                "2026-03-10" to stat("2026-03-10", steps = 9999)
            ),
            points = 9999
        )
        val summary = ProgressCalculator.evaluate(progress, "2026-03-10")
        val stepMaster = Achievements.all.first { it.id == "STEP_MASTER" }
        assertEquals(100, ProgressCalculator.achievementProgress(stepMaster, progress, summary))
        val pointsDef = Achievements.all.first { it.id == "POINTS_500" }
        assertEquals(500, ProgressCalculator.achievementProgress(pointsDef, progress, summary))
    }
}
