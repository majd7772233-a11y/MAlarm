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
 */
object SystemTimer {
    const val ACTION_TIMER_FINISH = "com.magd.malarm.action.TIMER_FINISH"
    const val PREFS = "malarm_store"
    const val KEY_SYSTEM_FINISHED = "timer_system_finished"
    const val KEY_TIMER_END_AT = "timer_end_at"
    const val KEY_TIMER_DURATION_MS = "timer_duration_ms"
    private const val REQUEST_CODE = 7717
    const val CHANNEL_ID = "malarm_timer"
    const val NOTIFICATION_ID = 7717

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, TimerReceiver::class.java).apply {
            action = ACTION_TIMER_FINISH
            data = android.net.Uri.parse("malarm://timer/finish")
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(context: Context, triggerAtWallClock: Long, durationMs: Long = -1L) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context)
        try {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallClock, pi)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallClock, pi)
            }
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWallClock, pi)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SYSTEM_FINISHED)
            .putLong(KEY_TIMER_END_AT, triggerAtWallClock)
            .putLong(KEY_TIMER_DURATION_MS, durationMs)
            .apply()
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(pendingIntent(context))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_TIMER_END_AT)
            .remove(KEY_TIMER_DURATION_MS)
            .apply()
    }

    /** Persisted wall-clock end of the armed system timer, or null when none is armed (A4). */
    fun restoreEndAt(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_TIMER_END_AT, 0L).takeIf { it > 0L }

    /** Persisted total duration of the armed system timer in ms, or -1 when unknown. */
    fun restoreDurationMs(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_TIMER_DURATION_MS, -1L)

    /**
     * Re-arms the system timer after reboot (finding A4). An overdue timer fires ~1s from now
     * so the finish notification still arrives instead of being silently dropped.
     */
    fun rescheduleAfterBoot(context: Context) {
        val endAt = restoreEndAt(context) ?: return
        val triggerAt = maxOf(endAt, System.currentTimeMillis() + 1_000L)
        schedule(context, triggerAt, restoreDurationMs(context))
    }

    /** True once when the system timer fired while the app was away; consumed by the UI. */
    fun consumeSystemFinished(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val flagged = prefs.getBoolean(KEY_SYSTEM_FINISHED, false)
        if (flagged) prefs.edit().remove(KEY_SYSTEM_FINISHED).apply()
        return flagged
    }
}

class TimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SystemTimer.ACTION_TIMER_FINISH) return
        context.getSharedPreferences(SystemTimer.PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(SystemTimer.KEY_SYSTEM_FINISHED, true).apply()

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
