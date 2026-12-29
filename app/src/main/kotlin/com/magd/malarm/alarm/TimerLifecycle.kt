package com.magd.malarm.alarm

/**
 * Persisted snapshot of the AlarmManager-backed tools timer. [finishPending] is the one-shot
 * event that tells the UI the timer reached its terminal finished state and has not been
 * consumed yet. Pure data so lifecycle transitions stay unit-testable without Android.
 */
data class SystemTimerSnapshot(
    val endAtWallMs: Long?,
    val durationMs: Long,
    val finishPending: Boolean
)

/** Decision taken by [BootReceiver] for the system timer after reboot/time changes. */
sealed interface BootTimerDecision {
    data object NoAction : BootTimerDecision
    data class Arm(val triggerAtWallMs: Long) : BootTimerDecision
}

/**
 * Terminal lifecycle rules for the system timer:
 * - Finishing cancels the schedule, clears end/duration and raises [SystemTimerSnapshot.finishPending]
 *   exactly once.
 * - Rebooting never re-arms a timer whose finish event is still pending (or that has no schedule),
 *   so an already-finished timer cannot notify twice.
 * - Consuming or cancelling clears the pending finish event and all schedule data.
 */
object TimerLifecyclePolicy {
    /**
     * Applies the terminal fire transition. Returns the next snapshot and whether a real finish
     * just happened — false for a stale/duplicate delivery so no second notification is posted.
     */
    fun onFire(snapshot: SystemTimerSnapshot): Pair<SystemTimerSnapshot, Boolean> {
        val endAt = snapshot.endAtWallMs
        val shouldNotify = !snapshot.finishPending && endAt != null && endAt > 0L
        val next = SystemTimerSnapshot(
            endAtWallMs = null,
            durationMs = -1L,
            finishPending = snapshot.finishPending || shouldNotify
        )
        return next to shouldNotify
    }

    /** Marks the finish event consumed; all scheduling data stays cleared. */
    fun afterConsume(snapshot: SystemTimerSnapshot): SystemTimerSnapshot =
        snapshot.copy(endAtWallMs = null, durationMs = -1L, finishPending = false)

    /** Clears everything, including any pending finish event (timer paused/reset/dismissed). */
    fun afterCancel(): SystemTimerSnapshot =
        SystemTimerSnapshot(endAtWallMs = null, durationMs = -1L, finishPending = false)

    /**
     * Decides what reboot/time-change handling should do. A pending finish or a missing end
     * means no alarm is re-armed; a future end keeps its time, and an overdue end fires soon
     * after boot exactly once.
     */
    fun bootDecision(
        snapshot: SystemTimerSnapshot,
        nowWallMs: Long,
        minDelayMs: Long = 1_000L
    ): BootTimerDecision {
        if (snapshot.finishPending) return BootTimerDecision.NoAction
        val endAt = snapshot.endAtWallMs?.takeIf { it > 0L } ?: return BootTimerDecision.NoAction
        return BootTimerDecision.Arm(maxOf(endAt, nowWallMs + minDelayMs))
    }
}
