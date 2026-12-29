package com.magd.malarm.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.magd.malarm.MAlarmApp
import com.magd.malarm.R
import com.magd.malarm.RingActivity
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AppLanguage

/**
 * Foreground service that keeps the alarm ringing and posts the full-screen notification which
 * launches [RingActivity] over the lock screen.
 *
 * Reliability contract (audit A1): the active session is persisted to private preferences before
 * anything heavy happens. If the process is killed while ringing and later restarted with a
 * null intent (START_STICKY redelivery), the service restores notification, foreground state,
 * wake lock and audio, or stops cleanly if the alarm no longer exists.
 */
class AlarmRingService : Service() {
    private var player: AlarmSoundPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentSession: RingSession? = null
    private var foregroundStarted = false

    private lateinit var sessionPrefs: SharedPreferences

    override fun onCreate() {
        super.onCreate()
        player = AlarmSoundPlayer(this)
        sessionPrefs = getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRinging()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
                val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
                val firedAt = intent.getLongExtra(AlarmScheduler.EXTRA_FIRED_AT, System.currentTimeMillis())
                beginSession(RingSession(alarmId, isSnooze, firedAt))
            }
            else -> {
                // START_STICKY restart after the process was killed: restore the persisted session.
                val restored = RingSessionCodec.decode(sessionPrefs.getString(KEY_SESSION, null))
                if (restored == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                Log.i(TAG, "restoring ring session alarmId=${restored.alarmId}")
                beginSession(restored)
            }
        }
        return START_STICKY
    }

    private fun beginSession(session: RingSession) {
        val app = application as MAlarmApp
        val alarm = app.repository.getAlarm(session.alarmId)
        if (alarm == null) {
            // Alarm was deleted while the delivery was in flight; never ring a ghost.
            clearPersistedSession()
            stopRinging()
            stopSelf()
            return
        }
        if (RingSessionPolicy.isSameSession(currentSession, session)) {
            // Duplicate delivery of the very session already ringing — no restart, no glitch.
            return
        }
        currentSession = session
        persistSession(session)

        val notification = buildNotification(alarm, session.isSnooze, session.firedAt)
        // Either path succeeding counts as started (finding A2): Result.onFailure does NOT
        // turn the original result into success when the fallback works, so evaluate both
        // attempts independently and only fail when both fail.
        val primaryStarted = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
        }.onFailure { t ->
            Log.e(TAG, "startForeground failed, retrying legacy path", t)
        }.isSuccess
        val started = primaryStarted || runCatching {
            startForeground(NOTIFICATION_ID, notification)
        }.isSuccess
        if (!started) {
            onForegroundStartFailed(alarm, session)
            return
        }
        foregroundStarted = true

        acquireWakeLock()
        player?.start(alarm) { result ->
            when (result) {
                SoundStartResult.FALLBACK_TO_DEFAULT ->
                    // Custom ringtone unreadable; default alarm tone plays. Tell the user once
                    // via a persisted notice (audit A6).
                    app.repository.markRingtoneFallback(alarm.label.ifBlank { "Alarm #${alarm.id}" })
                SoundStartResult.FAILED ->
                    Log.e(TAG, "no audio path could start for alarmId=${alarm.id}")
                SoundStartResult.STARTED -> Unit
            }
        }

        // On Android 9 and below background activity start is allowed, so open directly.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching { startActivity(RingActivity.intentFor(this, alarm.id, session.isSnooze, session.firedAt)) }
        }
    }

    /**
     * Called when both foreground paths fail (e.g. POST_NOTIFICATIONS revoked on a fresh install
     * upgrade). Records a missed ring, posts a best-effort heads-up notification and reschedules
     * repeating alarms so the next occurrence still fires.
     */
    private fun onForegroundStartFailed(alarm: Alarm, session: RingSession) {
        Log.e(TAG, "foreground start failed for alarmId=${alarm.id}; marking missed and rescheduling")
        clearPersistedSession()
        currentSession = null
        val app = application as MAlarmApp
        app.repository.markRingStartFailed()
        if (alarm.isRepeating) {
            runCatching { app.scheduler.schedule(alarm) }
        } else {
            // One-time alarm: its only occurrence was consumed by this failed start. Disable it
            // so the UI never shows an enabled alarm with no PendingIntent behind it (finding A3);
            // the missed-ring notice above explains what happened.
            runCatching {
                app.repository.updateAlarm(alarm.copy(enabled = false, skipNext = false))
            }
        }
        stopSelf()
    }

    private fun persistSession(session: RingSession) {
        runCatching { sessionPrefs.edit().putString(KEY_SESSION, RingSessionCodec.encode(session)).apply() }
    }

    private fun clearPersistedSession() {
        runCatching { sessionPrefs.edit().remove(KEY_SESSION).apply() }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        runCatching {
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MAlarm:ringing").apply {
                setReferenceCounted(false)
                acquire(15 * 60 * 1000L)
            }
        }
    }

    private fun buildNotification(alarm: Alarm, isSnooze: Boolean, firedAt: Long): Notification {
        val settings = (application as MAlarmApp).repository.state.value.settings
        val arabic = settings.language == AppLanguage.AR
        val title = if (arabic) "المنبه يرن الآن" else "Alarm ringing"
        val label = alarm.label.ifBlank { if (arabic) "منبه" else "Alarm" }
        val text = if (arabic) "$label • أكمل التحدي لإيقافه" else "$label • Complete the challenge to stop it"

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                if (arabic) "رنين المنبه" else "Alarm ringing",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = if (arabic) "تنبيهات المنبهات الرنانة" else "Ringing alarm alerts"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannel(channel)
        }

        val ringIntent = RingActivity.intentFor(this, alarm.id, isSnooze, firedAt).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            5000 + (alarm.id % 1000),
            ringIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(true)
            .setWhen(firedAt)
            .setColor(0xFF5AA2F5.toInt())
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun stopRinging() {
        player?.stop()
        if (foregroundStarted) {
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            foregroundStarted = false
        }
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        clearPersistedSession()
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AlarmRingService"
        const val CHANNEL_ID = "alarm_ringing"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.magd.malarm.action.START_RINGING"
        const val ACTION_STOP = "com.magd.malarm.action.STOP_RINGING"
        private const val SESSION_PREFS = "malarm_ring_session"
        private const val KEY_SESSION = "active_session"

        /**
         * Starts the ringing service. Returns false (and logs) when the system refuses the start
         * so the caller — [AlarmReceiver] — can reschedule repeating alarms instead of silently
         * dropping the occurrence (audit A1b).
         */
        fun start(context: Context, alarmId: Int, isSnooze: Boolean, firedAt: Long): Boolean {
            val intent = Intent(context, AlarmRingService::class.java).apply {
                action = ACTION_START
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
                putExtra(AlarmScheduler.EXTRA_FIRED_AT, firedAt)
            }
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
                true
            }.onFailure { t ->
                Log.e(TAG, "ring service start failed for alarmId=$alarmId", t)
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AlarmRingService::class.java).apply { action = ACTION_STOP }
            runCatching { context.startService(intent) }
        }
    }
}
