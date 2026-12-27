package com.magd.malarm.tools

import java.util.Locale

/** Pure formatting and sleep-cycle math for the Tools tab, unit tested on the JVM. */
object ToolMath {
    private const val DAY_MINUTES = 24 * 60

    fun formatStopwatchMain(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds / 60L) % 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun stopwatchCentis(ms: Long): String =
        String.format(Locale.US, "%02d", (ms.coerceAtLeast(0L) / 10L) % 100L)

    fun formatStopwatch(ms: Long): String = formatStopwatchMain(ms) + "." + stopwatchCentis(ms)

    /** Countdown display rounds partial seconds up so the timer only shows 00:00 at real zero. */
    fun formatTimer(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = (safe + 999L) / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds / 60L) % 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun timerProgress(remainingMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (remainingMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun normalizeMinuteOfDay(minuteOfDay: Int): Int =
        ((minuteOfDay % DAY_MINUTES) + DAY_MINUTES) % DAY_MINUTES

    fun minuteOfDay(hour: Int, minute: Int): Int = normalizeMinuteOfDay(hour * 60 + minute)

    fun hourOf(minuteOfDay: Int): Int = normalizeMinuteOfDay(minuteOfDay) / 60

    fun minuteOf(minuteOfDay: Int): Int = normalizeMinuteOfDay(minuteOfDay) % 60

    /**
     * Bedtimes that give the requested number of full cycles before [wakeMinuteOfDay], allowing
     * [fallAsleepMinutes] to fall asleep. Cycles default to 6, 5, 4 and 3 (9h down to 4.5h).
     */
    fun suggestedBedtimes(
        wakeMinuteOfDay: Int,
        cycles: List<Int> = listOf(6, 5, 4, 3),
        fallAsleepMinutes: Int = 15
    ): List<SleepSuggestion> = cycles.map { count ->
        SleepSuggestion(
            minuteOfDay = normalizeMinuteOfDay(wakeMinuteOfDay - fallAsleepMinutes - count * 90),
            cycles = count
        )
    }

    /**
     * Minute-of-day the alarm should use when the user taps a suggestion in the sleep planner.
     * In "wake me at" mode the chosen wake-up time is the alarm; in "sleep now" mode the
     * suggestion itself is the wake time.
     */
    fun sleepAlarmMinuteOfDay(sleepNow: Boolean, chosenWakeMinuteOfDay: Int, suggestionMinuteOfDay: Int): Int =
        normalizeMinuteOfDay(if (sleepNow) suggestionMinuteOfDay else chosenWakeMinuteOfDay)

    /**
     * Wake times that give the requested number of full cycles when going to bed at
     * [nowMinuteOfDay], including [fallAsleepMinutes] to fall asleep.
     */
    fun suggestedWakeTimes(
        nowMinuteOfDay: Int,
        cycles: List<Int> = listOf(6, 5, 4, 3),
        fallAsleepMinutes: Int = 15
    ): List<SleepSuggestion> = cycles.map { count ->
        SleepSuggestion(
            minuteOfDay = normalizeMinuteOfDay(nowMinuteOfDay + fallAsleepMinutes + count * 90),
            cycles = count
        )
    }
}

data class SleepSuggestion(val minuteOfDay: Int, val cycles: Int)
