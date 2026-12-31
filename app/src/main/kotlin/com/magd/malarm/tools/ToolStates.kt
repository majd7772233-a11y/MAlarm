package com.magd.malarm.tools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Stopwatch state hoisted above the Tools tab so it keeps counting across tab switches.
 * Uses a monotonic clock and recomputes elapsed time instead of accumulating per-frame ticks.
 */
class StopwatchState(
    private val now: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    var running by mutableStateOf(false)
        private set
    var accumulatedMs by mutableLongStateOf(0L)
        private set
    private var startedAtMs by mutableLongStateOf(0L)

    /** Cumulative times in tap order (oldest first); each entry is the total at that lap. */
    val laps = mutableStateListOf<Long>()

    val hasElapsed: Boolean get() = running || accumulatedMs > 0L

    fun elapsedMs(): Long {
        val live = if (running) (now() - startedAtMs).coerceAtLeast(0L) else 0L
        return (accumulatedMs + live).coerceAtLeast(0L)
    }

    fun start() {
        if (running) return
        startedAtMs = now()
        running = true
    }

    fun pause() {
        if (!running) return
        accumulatedMs = elapsedMs()
        running = false
    }

    fun reset() {
        running = false
        accumulatedMs = 0L
        startedAtMs = 0L
        laps.clear()
    }

    fun lap() {
        val elapsed = elapsedMs()
        if (elapsed <= 0L) return
        if (laps.lastOrNull() == elapsed && !running) return
        laps.add(elapsed)
    }
}

/**
 * Countdown timer state. Completion is detected by [tick] from a coroutine in the app shell so
 * the alert still fires while another tab is open.
 */
class TimerState(
    // Wall clock on purpose (review 1.0.3 finding 2): AlarmManager uses RTC_WAKEUP and the
    // persisted endAtWallMs must survive reboot/time changes, so the in-app countdown and the
    // system alarm must measure against the same clock.
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    var durationMs by mutableLongStateOf(DEFAULT_DURATION_MS)
        private set
    var running by mutableStateOf(false)
        private set
    var finished by mutableStateOf(false)
        private set
    private var remainingWhenPausedMs by mutableLongStateOf(DEFAULT_DURATION_MS)
    private var endAtMs by mutableLongStateOf(0L)

    /**
     * Optional system-timer hook (Phase 3): invoked whenever running state changes — start,
     * pause/reset and **in-app tick completion** — so the caller can arm/cancel/consume the
     * AlarmManager-backed timer. The (false, 0) call from [tick] consumes the system finish
     * event, preventing a duplicate system notification for a finish the app already showed.
     * Kept Android-free for testability.
     */
    var systemTimerHook: ((running: Boolean, remainingMs: Long) -> Unit)? = null

    val isPausedMidway: Boolean
        get() = !running && !finished && remainingWhenPausedMs in 1L until durationMs

    val hasProgress: Boolean
        get() = running || finished || remainingWhenPausedMs < durationMs

    fun remainingMs(): Long {
        if (finished) return 0L
        return if (running) {
            (endAtMs - now()).coerceAtLeast(0L)
        } else {
            remainingWhenPausedMs.coerceAtLeast(0L)
        }
    }

    fun setDuration(ms: Long) {
        if (running) return
        val clamped = ms.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
        durationMs = clamped
        remainingWhenPausedMs = clamped
        finished = false
    }

    fun start() {
        if (running) return
        if (finished) {
            finished = false
            remainingWhenPausedMs = durationMs
        }
        if (remainingWhenPausedMs <= 0L) remainingWhenPausedMs = durationMs
        if (remainingWhenPausedMs <= 0L) return
        endAtMs = now() + remainingWhenPausedMs
        running = true
        systemTimerHook?.invoke(true, remainingWhenPausedMs)
    }

    fun pause() {
        if (!running) return
        remainingWhenPausedMs = (endAtMs - now()).coerceAtLeast(0L)
        running = false
        systemTimerHook?.invoke(false, remainingWhenPausedMs)
    }

    fun reset() {
        running = false
        finished = false
        remainingWhenPausedMs = durationMs
        // A reset with the full duration remaining is a plain cancel, not a terminal consume.
        systemTimerHook?.invoke(false, if (durationMs > 0L) durationMs else 0L)
    }

    fun tick() {
        if (running && now() >= endAtMs) {
            running = false
            finished = true
            remainingWhenPausedMs = 0L
            // In-app completion is terminal too (review c): tell the system layer so its armed
            // alarm is cancelled and its one-shot finish event is consumed before the broadcast
            // can post a duplicate notification/vibration for the same completion.
            systemTimerHook?.invoke(false, 0L)
        }
    }

    fun dismissFinished() {
        if (!finished) return
        finished = false
        running = false
        remainingWhenPausedMs = durationMs
        // The finish was already terminal-consumed by tick()/markFinishedFromSystem; dismissing
        // the dialog just resets the dial, so this is a plain (non-terminal) cancel signal.
        systemTimerHook?.invoke(false, if (durationMs > 0L) durationMs else 0L)
    }

    /**
     * Restores a countdown armed before process death / reboot from its persisted wall-clock
     * end (finding A4). Overdue timers finish immediately; future ones resume counting.
     * Does not invoke [systemTimerHook] — the system alarm is already armed.
     */
    fun restoreFromSystem(endAtWallMs: Long, totalDurationMs: Long, nowWallMs: Long = System.currentTimeMillis()) {
        val remaining = endAtWallMs - nowWallMs
        if (remaining <= 0L) {
            markFinishedFromSystem()
            return
        }
        durationMs = if (totalDurationMs > 0L) totalDurationMs else remaining
        remainingWhenPausedMs = remaining
        endAtMs = now() + remaining
        running = true
        finished = false
    }

    /** Marks the timer finished because the system alarm fired (Phase 3). Terminal-consumed by the caller. */
    fun markFinishedFromSystem() {
        running = false
        finished = true
        remainingWhenPausedMs = 0L
    }

    companion object {
        const val DEFAULT_DURATION_MS = 5 * 60_000L
        const val MIN_DURATION_MS = 0L
        const val MAX_DURATION_MS = 24 * 60 * 60_000L
    }
}
