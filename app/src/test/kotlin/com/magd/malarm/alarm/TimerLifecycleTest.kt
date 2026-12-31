package com.magd.malarm.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the SystemTimer terminal lifecycle:
 * firing clears the schedule and raises the finish event once; consuming clears it; rebooting
 * never re-arms a finished timer (preventing duplicate alerts after boot).
 */
class TimerLifecycleTest {

    @Test
    fun onFireClearsScheduleAndRaisesFinishOnce() {
        val armed = SystemTimerSnapshot(endAtWallMs = 5_000L, durationMs = 60_000L, finishPending = false)
        val (afterFirst, notifyFirst) = TimerLifecyclePolicy.onFire(armed)
        assertTrue(notifyFirst)
        assertEquals(null, afterFirst.endAtWallMs)
        assertEquals(-1L, afterFirst.durationMs)
        assertTrue(afterFirst.finishPending)

        // A duplicate/late delivery of the same alarm must not notify or change state.
        val (afterSecond, notifySecond) = TimerLifecyclePolicy.onFire(afterFirst)
        assertFalse(notifySecond)
        assertTrue(afterSecond.finishPending)
        assertEquals(null, afterSecond.endAtWallMs)
    }

    @Test
    fun finishIsNotReplayedWhenStaleScheduleKeysSurvive() {
        // Simulates an older build that left endAt/duration set after firing: firing again is
        // ignored and the stale keys are cleared while keeping the pending finish flag.
        val legacy = SystemTimerSnapshot(endAtWallMs = 5_000L, durationMs = 60_000L, finishPending = true)
        val (next, notify) = TimerLifecyclePolicy.onFire(legacy)
        assertFalse(notify)
        assertTrue(next.finishPending)
        assertEquals(null, next.endAtWallMs)
        assertEquals(-1L, next.durationMs)
    }

    @Test
    fun bootNeverRearmsPendingFinishOrEmptySchedule() {
        val finished = SystemTimerSnapshot(endAtWallMs = 5_000L, durationMs = 60_000L, finishPending = true)
        assertEquals(
            BootTimerDecision.NoAction,
            TimerLifecyclePolicy.bootDecision(finished, nowWallMs = 9_000L)
        )
        val empty = SystemTimerSnapshot(endAtWallMs = null, durationMs = -1L, finishPending = false)
        assertEquals(
            BootTimerDecision.NoAction,
            TimerLifecyclePolicy.bootDecision(empty, nowWallMs = 9_000L)
        )
    }

    @Test
    fun bootRearmsFutureTimerAtEndAndOverdueTimerSoonOnce() {
        val future = SystemTimerSnapshot(endAtWallMs = 100_000L, durationMs = 60_000L, finishPending = false)
        assertEquals(
            BootTimerDecision.Arm(100_000L),
            TimerLifecyclePolicy.bootDecision(future, nowWallMs = 9_000L)
        )
        val overdue = SystemTimerSnapshot(endAtWallMs = 5_000L, durationMs = 60_000L, finishPending = false)
        assertEquals(
            BootTimerDecision.Arm(10_000L),
            TimerLifecyclePolicy.bootDecision(overdue, nowWallMs = 9_000L, minDelayMs = 1_000L)
        )
    }

    @Test
    fun consumeAndCancelClearPendingFinishAndSchedule() {
        val pending = SystemTimerSnapshot(endAtWallMs = null, durationMs = -1L, finishPending = true)
        val consumed = TimerLifecyclePolicy.afterConsume(pending)
        assertFalse(consumed.finishPending)
        assertEquals(null, consumed.endAtWallMs)
        // Consuming once means reopening the app/booting cannot surface it again.
        assertEquals(
            BootTimerDecision.NoAction,
            TimerLifecyclePolicy.bootDecision(consumed, nowWallMs = 9_000L)
        )

        val cancelled = TimerLifecyclePolicy.afterCancel()
        assertFalse(cancelled.finishPending)
        assertEquals(null, cancelled.endAtWallMs)
        assertEquals(-1L, cancelled.durationMs)
        // cancel() clears both schedule and finish event, so boot does nothing.
        assertEquals(
            BootTimerDecision.NoAction,
            TimerLifecyclePolicy.bootDecision(cancelled, nowWallMs = 9_000L)
        )
    }

    @Test
    fun fireDecisionAcceptsOnlyMatchingGenerationAfterEndTime() {
        val armed = SystemTimerSnapshot(endAtWallMs = 10_000L, durationMs = 60_000L, finishPending = false)
        assertEquals(
            TimerFireDecision.Notify,
            TimerLifecyclePolicy.fireDecision(
                armed, expectedGeneration = 3L, actualGeneration = 3L, nowWallMs = 10_050L
            )
        )
        // Old broadcast delivered concurrently with cancel + new schedule: its generation is stale.
        assertEquals(
            TimerFireDecision.Ignore,
            TimerLifecyclePolicy.fireDecision(
                armed, expectedGeneration = 4L, actualGeneration = 3L, nowWallMs = 10_050L
            )
        )
        // A broadcast whose end time is still in the future is not due yet.
        assertEquals(
            TimerFireDecision.Ignore,
            TimerLifecyclePolicy.fireDecision(
                armed, expectedGeneration = 3L, actualGeneration = 3L, nowWallMs = 9_000L
            )
        )
        // Uninitialised generation must never accept a stray broadcast.
        assertEquals(
            TimerFireDecision.Ignore,
            TimerLifecyclePolicy.fireDecision(
                armed, expectedGeneration = 0L, actualGeneration = 0L, nowWallMs = 10_050L
            )
        )
        // Already-finished timer ignores any further broadcast.
        assertEquals(
            TimerFireDecision.Ignore,
            TimerLifecyclePolicy.fireDecision(
                armed.copy(finishPending = true),
                expectedGeneration = 3L, actualGeneration = 3L, nowWallMs = 10_050L
            )
        )
    }

    @Test
    fun alertHasExactlyOneOwnerDependingOnForegroundState() {
        assertTrue(TimerAlertPolicy.uiOwnsAlert(appInForeground = true))
        assertFalse(TimerAlertPolicy.systemShouldAlert(appInForeground = true))
        assertFalse(TimerAlertPolicy.uiOwnsAlert(appInForeground = false))
        assertTrue(TimerAlertPolicy.systemShouldAlert(appInForeground = false))
    }

    @Test
    fun clockShiftForwardOrBackwardKeepsSystemAndUiConsistent() {
        val armed = SystemTimerSnapshot(endAtWallMs = 10_000L, durationMs = 60_000L, finishPending = false)
        // Clock moved forward past the end: the broadcast is due once, then terminal.
        assertEquals(
            TimerFireDecision.Notify,
            TimerLifecyclePolicy.fireDecision(armed, 2L, 2L, nowWallMs = 90_000L)
        )
        val (after, notify) = TimerLifecyclePolicy.onFire(armed)
        assertTrue(notify)
        assertTrue(after.finishPending)
        assertEquals(BootTimerDecision.NoAction, TimerLifecyclePolicy.bootDecision(after, nowWallMs = 91_000L))

        // Clock moved backward so the end time is still in the future: no early notification,
        // and boot/time-change handling keeps the original end time.
        assertEquals(
            TimerFireDecision.Ignore,
            TimerLifecyclePolicy.fireDecision(armed, 2L, 2L, nowWallMs = 5_000L)
        )
        assertEquals(
            BootTimerDecision.Arm(10_000L),
            TimerLifecyclePolicy.bootDecision(armed, nowWallMs = 5_000L)
        )
    }
}
