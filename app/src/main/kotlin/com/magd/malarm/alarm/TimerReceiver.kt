package com.magd.malarm.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.magd.malarm.MainActivity
import com.magd.malarm.R
import com.magd.malarm.data.AlarmRepository
import com.magd.malarm.data.AppLanguage

/**
 * System-backed countdown timer (Phase 3, audit finding 9): the Tools timer is armed with
 * [AlarmManager] so its finish notification fires even if the app process is gone, instead of
 * depending solely on the in-memory [com.magd.malarm.tools.TimerState] tick loop.
 *
 * Finishing is a terminal transition: the armed alarm is cancelled, the schedule keys are
 * cleared, and a one-shot finish flag is raised for the UI to consume. A reboot while that
 * flag is pending never re-arms the timer, so the alert cannot fire twice.
 */
object SystemTimer {
    const val ACTION_TIMER_FINISH = "com.magd.malarm.action.TIMER_FINISH"
    const val PREFS = "malarm_store"
    const val KEY_SYSTEM_FINISHED = "timer_system_finished"
    const val KEY_TIMER_END_AT = "timer_end_at"
    const val KEY_TIMER_DURATION_MS = "timer_duration_ms"
    const val KEY_TIMER_GENERATION = "timer_generation"
    const val EXTRA_TIMER_GENERATION = "timer_generation"
    private const val REQUEST_CODE = 7717
    const val CHANNEL_ID = "malarm_timer"
    const val NOTIFICATION_ID = 7717

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Monotonic generation: every arm/cancel invalidates broadcasts from earlier timers. */
    fun currentGeneration(context: Context): Long =
        prefs(context).getLong(KEY_TIMER_GENERATION, 0L)

    private fun writeGeneration(context: Context, generation: Long) {
        prefs(context).edit().putLong(KEY_TIMER_GENERATION, generation).commit()
    }

    private fun pendingIntent(context: Context, generation: Long): PendingIntent {
        val intent = Intent(context, TimerReceiver::class.java).apply {
            action = ACTION_TIMER_FINISH
            data = android.net.Uri.parse("malarm://timer/finish")
            putExtra(EXTRA_TIMER_GENERATION, generation)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelArmedAlarm(context: Context) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // PendingIntent equality ignores extras, so cancelling with the current generation
        // cancels any armed intent sharing this static request code.
        runCatching { manager.cancel(pendingIntent(context, currentGeneration(context))) }
    }

    /** Reads the persisted schedule/finish snapshot (A4 + terminal lifecycle fix). */
    fun restoreSnapshot(context: Context): SystemTimerSnapshot {
        val p = prefs(context)
        return SystemTimerSnapshot(
            endAtWallMs = p.getLong(KEY_TIMER_END_AT, 0L).takeIf { it > 0L },
            durationMs = p.getLong(KEY_TIMER_DURATION_MS, -1L),
            finishPending = p.getBoolean(KEY_SYSTEM_FINISHED, false)
        )
    }

    private fun writeSnapshot(context: Context, snapshot: SystemTimerSnapshot, commit: Boolean = false) {
        val editor = prefs(context).edit()
        if (snapshot.endAtWallMs != null) editor.putLong(KEY_TIMER_END_AT, snapshot.endAtWallMs)
        else editor.remove(KEY_TIMER_END_AT)
        if (snapshot.durationMs >= 0L) editor.putLong(KEY_TIMER_DURATION_MS, snapshot.durationMs)
        else editor.remove(KEY_TIMER_DURATION_MS)
        if (snapshot.finishPending) editor.putBoolean(KEY_SYSTEM_FINISHED, true)
        else editor.remove(KEY_SYSTEM_FINISHED)
        if (commit) editor.commit() else editor.apply()
    }

    fun schedule(context: Context, triggerAtWallClock: Long, durationMs: Long = -1L) {
        val generation = currentGeneration(context) + 1
        writeGeneration(context, generation)
        writeSnapshot(
            context,
            SystemTimerSnapshot(
                endAtWallMs = triggerAtWallClock,
                durationMs = durationMs,
                finishPending = false
            ),
            commit = true
        )
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, generation)
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallClock, pi)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallClock, pi)
            }
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallClock, pi)
        }
    }

    /**
     * User paused/reset/dismissed the timer: invalidate its generation, cancel the armed alarm
     * and clear BOTH schedule data and any pending finish event so a consumed finish can never
     * reappear on next launch.
     */
    fun cancel(context: Context) {
        writeGeneration(context, currentGeneration(context) + 1)
        cancelArmedAlarm(context)
        writeSnapshot(context, TimerLifecyclePolicy.afterCancel(), commit = true)
    }

    /** Persisted wall-clock end of the armed system timer, or null when none is armed. */
    fun restoreEndAt(context: Context): Long? = restoreSnapshot(context).endAtWallMs

    /** Persisted total duration of the armed system timer in ms, or -1 when unknown. */
    fun restoreDurationMs(context: Context): Long = restoreSnapshot(context).durationMs

    /**
     * Re-arms the timer after reboot/time changes only when it is genuinely still pending.
     * A timer whose finish event is waiting for the UI (or that was cancelled) is never
     * re-armed, preventing duplicate notifications after a reboot; any stale schedule keys are
     * cleared while preserving the pending finish for its single UI consumption.
     */
    fun rescheduleAfterBoot(context: Context) {
        val snapshot = restoreSnapshot(context)
        when (val decision = TimerLifecyclePolicy.bootDecision(snapshot, System.currentTimeMillis())) {
            is BootTimerDecision.Arm ->
                schedule(context, decision.triggerAtWallMs, snapshot.durationMs)
            BootTimerDecision.NoAction -> {
                writeGeneration(context, currentGeneration(context) + 1)
                cancelArmedAlarm(context)
                if (snapshot.endAtWallMs != null || snapshot.durationMs >= 0L) {
                    writeSnapshot(
                        context,
                        snapshot.copy(endAtWallMs = null, durationMs = -1L)
                    )
                }
            }
        }
    }

    /**
     * Terminal fire transition used by [TimerReceiver]. Accepts the event only when its
     * generation matches the currently armed timer and its end time has actually arrived; stale
     * broadcasts from an earlier cancelled/replaced timer must never cancel the new one.
     */
    fun markFired(
        context: Context,
        generation: Long,
        nowWallMs: Long = System.currentTimeMillis()
    ): Boolean {
        val snapshot = restoreSnapshot(context)
        if (TimerLifecyclePolicy.fireDecision(
                snapshot,
                expectedGeneration = currentGeneration(context),
                actualGeneration = generation,
                nowWallMs = nowWallMs
            ) !is TimerFireDecision.Notify
        ) return false
        val (next, notify) = TimerLifecyclePolicy.onFire(snapshot)
        if (!notify) return false
        // Invalidate in-flight duplicates from this generation before cancelling and persisting.
        writeGeneration(context, currentGeneration(context) + 1)
        cancelArmedAlarm(context)
        writeSnapshot(context, next, commit = true)
        return true
    }

    /**
     * True exactly once when the system timer fired while the app was away; consuming it also
     * clears any remaining scheduling data and cancels the armed alarm. Called by the UI both for
     * a finish detected on return and for an in-app tick completion, so the AlarmManager
     * broadcast for the same completion is already consumed and stays silent (review c).
     */
    fun consumeSystemFinished(context: Context): Boolean {
        val snapshot = restoreSnapshot(context)
        if (!snapshot.finishPending) return false
        // Invalidate in-flight broadcasts of the finished generation so a delivery already in
        // flight cannot notify after the UI consumed the event (review c).
        writeGeneration(context, currentGeneration(context) + 1)
        cancelArmedAlarm(context)
        writeSnapshot(context, TimerLifecyclePolicy.afterConsume(snapshot), commit = true)
        return true
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SystemTimer.ACTION_TIMER_FINISH) return
        val generation = intent.getLongExtra(SystemTimer.EXTRA_TIMER_GENERATION, -1L)
        // Terminal transition first (synchronously persisted): clears the schedule and raises
        // the one-shot finish flag. Stale/duplicate deliveries return false and stay silent.
        if (!SystemTimer.markFired(context, generation)) return
        // Review 1.0.3 finding 1: while the app is visible its dialog is the single alert for
        // this completion; the terminal transition above still cleared the schedule and raised
        // the one-shot finish flag for the UI tick to consume.
        val appInForeground = (context.applicationContext as? com.magd.malarm.MAlarmApp)?.appInForeground == true
        if (!TimerAlertPolicy.systemShouldAlert(appInForeground)) return

        val arabic = AlarmRepository(context.applicationContext)
            .state.value.settings.language == AppLanguage.AR
        val title = if (arabic) "انتهى المؤقّت" else "Timer finished"
        val body = if (arabic) "انتهى الوقت المحدد للمؤقّت" else "Your timer has finished"

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                SystemTimer.CHANNEL_ID,
                if (arabic) "مؤقّت التطبيق" else "App timer",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = body }
            manager.createNotificationChannel(channel)
        }

        val openApp = PendingIntent.getActivity(
            context,
            SystemTimer.NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, SystemTimer.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        runCatching { manager.notify(SystemTimer.NOTIFICATION_ID, notification) }

        // Best-effort vibration so a finished timer is noticed even with the screen off.
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            }
            val pattern = longArrayOf(0, 300, 150, 300)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    }
}
