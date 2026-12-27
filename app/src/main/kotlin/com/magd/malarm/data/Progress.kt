package com.magd.malarm.data

import kotlin.math.max
import kotlin.math.min

enum class AchievementIcon {
    MEDAL, WALK, TROPHY, BOLT, SUN, FIRE, MOON, FLAG, SPEED, STAR, CROWN, CHART, COMPASS, SHIELD
}

data class AchievementDef(
    val id: String,
    val icon: AchievementIcon,
    val target: Int,
    val unit: String = ""
)

object Achievements {
    val all: List<AchievementDef> = listOf(
        AchievementDef("WEEK_WARRIOR", AchievementIcon.MEDAL, 7),
        AchievementDef("STEP_MASTER", AchievementIcon.WALK, 100),
        AchievementDef("ALARM_PRO", AchievementIcon.TROPHY, 50),
        AchievementDef("LIGHTNING", AchievementIcon.BOLT, 1),
        AchievementDef("EARLY_BIRD", AchievementIcon.SUN, 1),
        AchievementDef("COMBO_KING", AchievementIcon.FIRE, 5),
        AchievementDef("NIGHT_OWL", AchievementIcon.MOON, 1),
        AchievementDef("FIRST_STEP", AchievementIcon.FLAG, 1),
        AchievementDef("FAST_10", AchievementIcon.SPEED, 10),
        AchievementDef("STEP_LEGEND", AchievementIcon.STAR, 500),
        AchievementDef("STREAK_MASTER", AchievementIcon.CROWN, 10),
        AchievementDef("POINTS_500", AchievementIcon.CHART, 500),
        AchievementDef("EXPLORER", AchievementIcon.COMPASS, 5),
        AchievementDef("NO_SNOOZE_30", AchievementIcon.SHIELD, 30)
    )
}

data class ProgressSummary(
    val totalFired: Int = 0,
    val totalSuccesses: Int = 0,
    val totalSnoozes: Int = 0,
    val totalSteps: Int = 0,
    val successRate: Float = 0f,
    val totalSolveMs: Long = 0L,
    val fastSolves: Int = 0,
    val earlyBird: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val bestNoSnoozeStreak: Int = 0,
    val noSnoozeDays: Int = 0,
    val completedChallenges: Int = 0
)

object ProgressCalculator {
    val LEVEL_THRESHOLDS = intArrayOf(0, 100, 250, 450, 700, 1000, 1400, 1900, 2500, 3200)

    const val MAX_LEVEL = 10
    const val FAST_SOLVE_MS = 10_000L

    fun levelFor(points: Int): Int {
        var level = 1
        for (i in LEVEL_THRESHOLDS.indices) {
            if (points >= LEVEL_THRESHOLDS[i]) level = i + 1
        }
        return level.coerceIn(1, MAX_LEVEL)
    }

    /** 0..1 progress within the current level; 1f at max level. */
    fun levelProgress(points: Int): Float {
        val level = levelFor(points)
        if (level >= MAX_LEVEL) return 1f
        val start = LEVEL_THRESHOLDS[level - 1]
        val end = LEVEL_THRESHOLDS[level]
        if (end <= start) return 1f
        return ((points - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    }

    fun pointsToNextLevel(points: Int): Int {
        val level = levelFor(points)
        if (level >= MAX_LEVEL) return 0
        return (LEVEL_THRESHOLDS[level] - points).coerceAtLeast(0)
    }

    fun computeBestNoSnoozeStreak(stats: Map<String, DailyStat>): Int {
        val goodDays = stats.filterValues { it.noSnoozeSuccesses > 0 && !it.snoozedOnDay }.keys.sorted()
        if (goodDays.isEmpty()) return 0
        var best = 1
        var run = 1
        for (i in 1 until goodDays.size) {
            run = if (TimeUtils.shiftDateKey(goodDays[i - 1], 1) == goodDays[i]) run + 1 else 1
            if (run > best) best = run
        }
        return best
    }

    fun computeCurrentStreak(successDays: Set<String>, today: String): Int {
        if (successDays.isEmpty()) return 0
        var cursor = if (successDays.contains(today)) today else TimeUtils.shiftDateKey(today, -1)
        var count = 0
        while (successDays.contains(cursor)) {
            count++
            cursor = TimeUtils.shiftDateKey(cursor, -1)
        }
        return count
    }

    fun evaluate(progress: ProgressData, today: String = TimeUtils.dateKey(System.currentTimeMillis())): ProgressSummary {
        val stats = progress.stats.values
        val fired = stats.sumOf { it.fired }
        val successes = stats.sumOf { it.successes }
        val snoozes = stats.sumOf { it.snoozes }
        val steps = stats.sumOf { it.steps }
        val solveMs = stats.sumOf { it.totalSolveMs }
        val fast = stats.sumOf { it.fastSolves }
        val early = stats.sumOf { it.earlyBird }
        val successDays = progress.stats.filterValues { it.successes > 0 }.keys
        val current = computeCurrentStreak(successDays, today)
        val computedNoSnooze = computeBestNoSnoozeStreak(progress.stats)
        val noSnoozeDays = progress.stats.values.count { it.noSnoozeSuccesses > 0 && !it.snoozedOnDay }
        return ProgressSummary(
            totalFired = fired,
            totalSuccesses = successes,
            totalSnoozes = snoozes,
            totalSteps = steps,
            successRate = if (fired > 0) successes.toFloat() / fired.toFloat() else 0f,
            totalSolveMs = solveMs,
            fastSolves = fast,
            earlyBird = early,
            currentStreak = current,
            bestStreak = max(progress.bestStreak, current),
            bestNoSnoozeStreak = max(progress.bestNoSnoozeStreak, computedNoSnooze),
            noSnoozeDays = noSnoozeDays,
            completedChallenges = progress.completedChallengeTypes.size
        )
    }

    /** Detailed-report aggregates (Phase 3): totals plus best-performing day and average solve time. */
    data class Insights(
        val totalFired: Int,
        val totalSuccesses: Int,
        val successRatePercent: Int,
        val totalSnoozes: Int,
        val averageSolveMs: Long,
        val bestDayKey: String?,
        val bestDaySuccesses: Int,
        val activeDays: Int
    )

    fun insights(progress: ProgressData): Insights {
        val summary = evaluate(progress)
        val best = progress.stats.entries.maxByOrNull { it.value.successes }
        val avgSolve = if (summary.totalSuccesses > 0) summary.totalSolveMs / summary.totalSuccesses else 0L
        return Insights(
            totalFired = summary.totalFired,
            totalSuccesses = summary.totalSuccesses,
            successRatePercent = (summary.successRate * 100).toInt(),
            totalSnoozes = summary.totalSnoozes,
            averageSolveMs = avgSolve,
            bestDayKey = best?.key,
            bestDaySuccesses = best?.value?.successes ?: 0,
            activeDays = progress.stats.values.count { it.fired > 0 || it.successes > 0 }
        )
    }

    fun achievementProgress(def: AchievementDef, progress: ProgressData, summary: ProgressSummary): Int {
        val value = when (def.id) {
            "WEEK_WARRIOR" -> summary.bestNoSnoozeStreak
            "STEP_MASTER", "STEP_LEGEND" -> summary.totalSteps
            "ALARM_PRO" -> summary.totalSuccesses
            "LIGHTNING" -> if (summary.fastSolves >= 1) 1 else 0
            "FAST_10" -> summary.fastSolves
            "EARLY_BIRD" -> summary.earlyBird
            "COMBO_KING", "STREAK_MASTER" -> summary.bestStreak
            "NIGHT_OWL" -> progress.lateNightSets
            "FIRST_STEP" -> summary.totalSuccesses
            "POINTS_500" -> progress.points
            "EXPLORER" -> progress.completedChallengeTypes.size
            "NO_SNOOZE_30" -> summary.noSnoozeDays
            else -> 0
        }
        return value.coerceIn(0, def.target)
    }
}
