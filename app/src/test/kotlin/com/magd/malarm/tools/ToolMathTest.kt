package com.magd.malarm.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolMathTest {

    @Test
    fun stopwatchFormattingShowsCentisecondsAndHours() {
        assertEquals("00:00.00", ToolMath.formatStopwatch(0L))
        assertEquals("00:01.23", ToolMath.formatStopwatch(1_239L))
        assertEquals("01:01.05", ToolMath.formatStopwatch(61_050L))
        assertEquals("1:01:01.00", ToolMath.formatStopwatch(3_661_000L))
        assertEquals("00:00.00", ToolMath.formatStopwatch(-500L))
        assertEquals("99", ToolMath.stopwatchCentis(999L))
    }

    @Test
    fun timerDisplayRoundsPartialSecondsUpUntilTrulyDone() {
        assertEquals("00:01", ToolMath.formatTimer(1L))
        assertEquals("00:01", ToolMath.formatTimer(999L))
        assertEquals("00:01", ToolMath.formatTimer(1_000L))
        assertEquals("00:02", ToolMath.formatTimer(1_001L))
        assertEquals("05:00", ToolMath.formatTimer(300_000L))
        assertEquals("1:00:00", ToolMath.formatTimer(3_600_000L))
        assertEquals("00:00", ToolMath.formatTimer(0L))
    }

    @Test
    fun timerProgressIsClamped() {
        assertEquals(1f, ToolMath.timerProgress(300_000L, 300_000L), 0.0001f)
        assertEquals(0.5f, ToolMath.timerProgress(150_000L, 300_000L), 0.0001f)
        assertEquals(0f, ToolMath.timerProgress(-10L, 300_000L), 0.0001f)
        assertEquals(1f, ToolMath.timerProgress(400_000L, 300_000L), 0.0001f)
        assertEquals(0f, ToolMath.timerProgress(100L, 0L), 0.0001f)
    }

    @Test
    fun minuteOfDayWrapsAroundMidnight() {
        assertEquals(0, ToolMath.normalizeMinuteOfDay(1440))
        assertEquals(1439, ToolMath.normalizeMinuteOfDay(-1))
        assertEquals(420, ToolMath.minuteOfDay(7, 0))
        assertEquals(7, ToolMath.hourOf(420))
        assertEquals(0, ToolMath.minuteOf(420))
        assertEquals(23, ToolMath.hourOf(-60))
        assertEquals(0, ToolMath.minuteOf(-60))
    }

    @Test
    fun bedtimesCountBackFromWakeTimeIncludingFallAsleepDelay() {
        // Wake at 07:00 -> 6 cycles back 9h + 15m = 21:45 the previous evening.
        val bed = ToolMath.suggestedBedtimes(wakeMinuteOfDay = 7 * 60)
        assertEquals(listOf(6, 5, 4, 3), bed.map { it.cycles })
        assertEquals(21 * 60 + 45, bed[0].minuteOfDay)
        assertEquals(23 * 60 + 15, bed[1].minuteOfDay)
        assertEquals(45, bed[2].minuteOfDay)
        assertEquals(2 * 60 + 15, bed[3].minuteOfDay)
    }

    @Test
    fun wakeTimesCountForwardFromBedtimeIncludingFallAsleepDelay() {
        // Go to bed at 23:00 -> first wake time is 06:15? No: 15m + 9h = 08:15.
        val wake = ToolMath.suggestedWakeTimes(nowMinuteOfDay = 23 * 60)
        assertEquals(8 * 60 + 15, wake[0].minuteOfDay)
        assertEquals(6 * 60 + 45, wake[1].minuteOfDay)
        assertEquals(5 * 60 + 15, wake[2].minuteOfDay)
        assertEquals(3 * 60 + 45, wake[3].minuteOfDay)
    }

    @Test
    fun suggestionsWrapAtMidnightAcrossWindows() {
        val bed = ToolMath.suggestedBedtimes(wakeMinuteOfDay = 30)
        assertTrue(bed.all { it.minuteOfDay in 0 until 1440 })
        assertEquals(15 * 60 + 15, bed[0].minuteOfDay) // 00:30 - 9h15m = 15:15 previous day
        val wake = ToolMath.suggestedWakeTimes(nowMinuteOfDay = 23 * 60 + 30)
        assertTrue(wake.all { it.minuteOfDay in 0 until 1440 })
        assertEquals(8 * 60 + 45, wake[0].minuteOfDay) // 23:30 + 9h15m = 08:45
    }

    @Test
    fun sleepPlannerSuggestionUsesChosenWakeTimeInWakeAtMode() {
        // Wake me at 07:00 with a 22:45 bedtime suggestion: the alarm must be set for 07:00.
        val wake = ToolMath.minuteOfDay(7, 0)
        val bedtime = ToolMath.suggestedBedtimes(wake).first().minuteOfDay
        assertEquals(wake, ToolMath.sleepAlarmMinuteOfDay(false, wake, bedtime))
        // Sleep now: the suggested wake time itself becomes the alarm.
        val now = ToolMath.minuteOfDay(23, 30)
        val suggestedWake = ToolMath.suggestedWakeTimes(now).first().minuteOfDay
        assertEquals(suggestedWake, ToolMath.sleepAlarmMinuteOfDay(true, wake, suggestedWake))
    }

    @Test
    fun sleepStateTransitionsDriveStopwatch() {
        var clock = 0L
        val sw = StopwatchState { clock }
        assertFalse(sw.hasElapsed)
        assertEquals(0L, sw.elapsedMs())

        sw.start()
        clock = 1_250L
        assertTrue(sw.hasElapsed)
        assertEquals(1_250L, sw.elapsedMs())
        sw.lap()
        clock = 2_500L
        sw.pause()
        assertEquals(2_500L, sw.elapsedMs())
        assertFalse(sw.running)
        sw.lap()
        assertEquals(listOf(1_250L, 2_500L), sw.laps.toList())

        // Paused duplicate laps are ignored.
        sw.lap()
        assertEquals(2, sw.laps.size)

        // Resume accumulates elapsed time instead of restarting.
        clock = 4_000L
        sw.start()
        clock = 4_750L
        assertEquals(3_250L, sw.elapsedMs())
        sw.reset()
        assertFalse(sw.running)
        assertFalse(sw.hasElapsed)
        assertEquals(0L, sw.elapsedMs())
        assertTrue(sw.laps.isEmpty())
        sw.lap() // no-op at zero
        assertTrue(sw.laps.isEmpty())
    }

    @Test
    fun timerWithZeroDurationCannotStart() {
        val timer = TimerState { 0L }
        timer.setDuration(0L)
        assertEquals(0L, timer.durationMs)
        assertEquals(0L, timer.remainingMs())
        timer.start()
        assertFalse(timer.running)
        assertFalse(timer.finished)
    }

    @Test
    fun timerStateClampsDurationAndSurvivesPauseResume() {
        var clock = 0L
        val timer = TimerState { clock }
        assertEquals(300_000L, timer.durationMs)
        assertEquals(300_000L, timer.remainingMs())
        assertFalse(timer.hasProgress)

        timer.setDuration(-500L)
        assertEquals(TimerState.MIN_DURATION_MS, timer.durationMs)
        timer.setDuration(TimerState.MAX_DURATION_MS + 10_000L)
        assertEquals(TimerState.MAX_DURATION_MS, timer.durationMs)
        assertFalse(timer.finished)

        timer.setDuration(3_000L)
        timer.start()
        clock = 1_000L
        timer.tick()
        assertEquals(2_000L, timer.remainingMs())
        timer.pause()
        assertTrue(timer.isPausedMidway)
        clock = 9_000L
        timer.tick()
        assertFalse(timer.finished)
        assertEquals(2_000L, timer.remainingMs())

        timer.start()
        clock = 10_999L
        timer.tick()
        assertFalse(timer.finished)
        clock = 11_000L
        timer.tick()
        assertTrue(timer.finished)
        assertFalse(timer.running)
        assertEquals(0L, timer.remainingMs())

        timer.dismissFinished()
        assertFalse(timer.finished)
        assertEquals(3_000L, timer.remainingMs())
        assertFalse(timer.hasProgress)

        // Starting again after a dismissed completion restarts from the full duration.
        timer.start()
        assertEquals(3_000L, timer.remainingMs())
        clock = 14_000L
        timer.tick()
        assertTrue(timer.finished)
    }

    @Test
    fun inAppTickCompletionNotifiesSystemHookToConsumeFinish() {
        // Review (c): when the app is open and tick() detects completion, the system layer must
        // be told (running=false, remaining=0) so it cancels the armed alarm and consumes the
        // finish event before the AlarmManager broadcast posts a duplicate alert.
        var clock = 0L
        val calls = mutableListOf<Pair<Boolean, Long>>()
        val timer = TimerState { clock }
        timer.systemTimerHook = { running, remaining -> calls += running to remaining }

        timer.setDuration(3_000L)
        timer.start()
        // start() arms the system timer.
        assertEquals(listOf(true to 3_000L), calls)

        clock = 2_999L
        timer.tick()
        assertTrue(calls.none { !it.first }) // still running, no cancel yet

        clock = 3_000L
        timer.tick()
        assertTrue(timer.finished)
        // The terminal tick fires the (false, 0) hook: cancel + consume in one shot.
        assertEquals(false to 0L, calls.last())
        assertTrue(calls.last().let { !it.first && it.second == 0L })
        // Exactly one terminal hook call for one completion.
        assertEquals(1, calls.count { !it.first && it.second == 0L })

        // dismissFinished() also ends in a non-terminal cancel (remaining reset to duration),
        // which must NOT be confused with the terminal consume call.
        timer.dismissFinished()
        assertEquals(false to 3_000L, calls.last())
    }
}
