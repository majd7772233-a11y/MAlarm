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
 *
 * Simultaneous alarms are queued (FIFO) instead of replacing the ringing session: the first
 * alarm keeps ringing until solved/snoozed, then the next queued session starts immediately.
 * The queue is persisted alongside the active session so process death does not lose it.
 */
class AlarmRingService : Service() {
    private var player: AlarmSoundPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentSession: RingSession? = null
    private var pendingSessions: MutableList<RingSession> = mutableListOf()
    private var foregroundStarted = false
    private var activeNotification: Notification? = null

    private lateinit var sessionPrefs: SharedPreferences

    override fun onCreate() {
        super.onCreate()
        player = AlarmSoundPlayer(this)
        sessionPrefs = getSharedPreferences(SESSION_PREFS, Context.MODE_PRIVATE)
        pendingSessions = RingSessionCodec
            .decodeQueue(sessionPrefs.getString(KEY_QUEUE, null))
            .toMutableList()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // Review 1.0.3 finding 3: a stop is bound to the session that requested it. A
                // stale stop (different alarm/uid) must never silence a different ringing session.
                val stopId = intent?.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1) ?: -1
                val stopUid = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_UID)
                val cur = currentSession
                if (stopId > 0 && cur != null && stopId != cur.alarmId) {
                    Log.i(TAG, "ignoring stale stop for alarmId=$stopId, ringing=${cur.alarmId}")
                    return START_STICKY
                }
                if (stopUid != null && cur != null && cur.alarmUid.isNotBlank() && stopUid != cur.alarmUid) {
                    Log.i(TAG, "ignoring stale stop with mismatched uid")
                    return START_STICKY
                }
                stopCurrentForPromotion()
                if (!promoteQueuedSessions()) {
                    stopForegroundAndClear()
                    stopSelf()
                    return START_NOT_STICKY
                }
                return START_STICKY
            }
            ACTION_START -> {
                // The service process may have been killed while an alarm was ringing: restore
                // the persisted active session BEFORE handling this request so the new alarm is
                // queued behind it instead of replacing it (review b).
                restorePersistedActiveSession()
                val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
                val alarmUid = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_UID).orEmpty()
                val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
                val firedAt = intent.getLongExtra(AlarmScheduler.EXTRA_FIRED_AT, System.currentTimeMillis())
                handleIncomingSession(RingSession(alarmId, isSnooze, firedAt, alarmUid))
                if (currentSession == null) {
                    // Even if this incoming session could not start, an older persisted queued
                    // session may still be valid — never let a fresh request jump ahead of it.
                    promoteQueuedSessions()
                }
                if (currentSession == null) {
                    stopForegroundAndClear()
                    stopSelf()
                    return START_NOT_STICKY
                }
                return START_STICKY
            }
            else -> {
                // START_STICKY restart after the process was killed: restore the persisted session,
                // then promote any persisted queued sessions if the active one no longer exists.
                restorePersistedActiveSession()
                if (currentSession == null && !promoteQueuedSessions()) {
                    stopForegroundAndClear()
                    stopSelf()
                    return START_NOT_STICKY
                }
                return START_STICKY
            }
        }
    }

    /**
     * Re-adopts the persisted active session (if the process died while ringing) before any new
     * request is processed. A restore of a session that can no longer ring clears the persisted
     * slot so a stale row never blocks later promotions.
     */
    private fun restorePersistedActiveSession() {
        if (currentSession != null) return
        val restored = RingSessionCodec.decode(sessionPrefs.getString(KEY_SESSION, null)) ?: return
        Log.i(TAG, "restoring persisted ring session alarmId=${restored.alarmId}")
        if (!startRingingSession(restored, launchUi = true)) {
            // The alarm was deleted/disabled/uid-mismatched while we were dead; the failed start
            // path already persisted its own failure bookkeeping — drop the stale row.
            clearPersistedSession()
        }
    }

    /**
     * Handles a new ring request: starts it if idle, ignores duplicate deliveries, or queues it
     * behind the currently ringing alarm so the first session is never silenced.
     */
    private fun handleIncomingSession(session: RingSession) {
        val app = application as MAlarmApp
        when (RingSessionPolicy.disposition(currentSession, pendingSessions, session)) {
            RingSessionDisposition.DUPLICATE -> {
                // Service was started again for an already active/queued session: keep the
                // current notification and still satisfy the startForegroundService contract.
                ensureForegroundNotification()
            }
            RingSessionDisposition.PROMOTE -> {
                // Service memory was lost while queued sessions remained on disk: append the
                // new request behind the older persisted sessions FIRST, then promote the
                // oldest, so draining the queue can never drop the fresh request (review a).
                if (RingSessionPolicy.canRing(session, app.repository.getAlarm(session.alarmId))) {
                    pendingSessions = RingSessionQueue
                        .enqueue(null, pendingSessions, session)
                        .toMutableList()
                    persistQueue()
                }
                promoteQueuedSessions()
                ensureForegroundNotification()
            }
            RingSessionDisposition.ENQUEUE -> {
                if (!RingSessionPolicy.canRing(session, app.repository.getAlarm(session.alarmId))) {
                    ensureForegroundNotification()
                    return
                }
                pendingSessions = RingSessionQueue
                    .enqueue(currentSession, pendingSessions, session)
                    .toMutableList()
                persistQueue()
                Log.i(TAG, "queued alarmId=${session.alarmId} behind alarmId=${currentSession?.alarmId}")
                // A second startForegroundService() call still needs a startForeground() call.
                ensureForegroundNotification()
            }
            RingSessionDisposition.START -> {
                startRingingSession(session, launchUi = false)
            }
        }
    }

    /**
     * Promotes queued sessions in FIFO order, skipping alarms deleted while waiting. Returns true
     * once one session is actually ringing. Foreground-start failures are recorded per alarm and
     * the loop moves on to the next queued session.
     */
    private fun promoteQueuedSessions(): Boolean {
        val app = application as MAlarmApp
        while (true) {
            val (next, remaining) = RingSessionQueue.next(pendingSessions)
            next ?: return false
            pendingSessions = remaining.toMutableList()
            persistQueue()
            val alarm = app.repository.getAlarm(next.alarmId)
            if (!RingSessionPolicy.canRing(next, alarm)) {
                Log.i(TAG, "skipping stale/disabled queued session alarmId=${next.alarmId}")
                continue
            }
            if (startRingingSession(next, launchUi = true)) return true
        }
    }

    /**
     * Makes [session] the active ringing session. Returns false when its alarm disappeared or
     * both foreground-start paths failed (the failure path records the notice and reschedules).
     */
    private fun startRingingSession(session: RingSession, launchUi: Boolean): Boolean {
        val app = application as MAlarmApp
        val alarm = app.repository.getAlarm(session.alarmId)
        if (alarm == null || !RingSessionPolicy.canRing(session, alarm)) {
            // Alarm was deleted/disabled while the delivery was in flight, or its stable uid no
            // longer matches (numeric id recycled): never ring a ghost or an unrelated alarm.
            clearPersistedSession()
            return false
        }
        currentSession = session
        persistSession(session)

        val notification = buildNotification(alarm, session.isSnooze, session.firedAt)
        activeNotification = notification
        if (!startForegroundWith(notification)) {
            onForegroundStartFailed(alarm, session)
            return false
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
        // A promoted/restored session also tries to surface its ringing screen explicitly; on
        // newer Android the updated full-screen notification remains the sanctioned fallback.
        if (launchUi || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            runCatching {
                startActivity(RingActivity.intentFor(this, alarm.id, alarm.uid, session.isSnooze, session.firedAt))
            }
        }
        return true
    }

    /** Either foreground path succeeding counts as started (finding A2). */
    private fun startForegroundWith(notification: Notification): Boolean {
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
        return primaryStarted || runCatching {
            startForeground(NOTIFICATION_ID, notification)
        }.isSuccess
    }

    private fun ensureForegroundNotification() {
        if (!foregroundStarted) return
        val notification = activeNotification ?: return
        runCatching { startForegroundWith(notification) }
    }

    /**
     * Called when both foreground paths fail (e.g. POST_NOTIFICATIONS revoked on a fresh install
     * upgrade). Records a missed ring, posts a best-effort heads-up notification and reschedules
     * repeating alarms so the next occurrence still fires. The caller stops the service when no
     * session remains active.
     */
    private fun onForegroundStartFailed(alarm: Alarm, session: RingSession) {
        Log.e(TAG, "foreground start failed for alarmId=${alarm.id}; marking missed and rescheduling")
        clearPersistedSession()
        currentSession = null
        player?.stop()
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
    }

    /** Stops the current session's audio/wake lock but keeps foreground state for the next one. */
    private fun stopCurrentForPromotion() {
        player?.stop()
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        clearPersistedSession()
        currentSession = null
    }

    private fun stopForegroundAndClear() {
        if (foregroundStarted) {
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            foregroundStarted = false
        }
        activeNotification = null
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun persistSession(session: RingSession) {
        runCatching { sessionPrefs.edit().putString(KEY_SESSION, RingSessionCodec.encode(session)).apply() }
    }

    private fun persistQueue() {
        runCatching {
            val editor = sessionPrefs.edit()
            if (pendingSessions.isEmpty()) editor.remove(KEY_QUEUE)
            else editor.putString(KEY_QUEUE, RingSessionCodec.encodeQueue(pendingSessions))
            editor.apply()
        }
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
        val text = if (alarm.challengeType == com.magd.malarm.data.ChallengeType.NO_CHALLENGE) {
            if (arabic) "$label • اضغط لإيقاف المنبه" else "$label • Tap to stop the alarm"
        } else if (arabic) "$label • أكمل التحدي لإيقافه" else "$label • Complete the challenge to stop it"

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

        val ringIntent = RingActivity.intentFor(this, alarm.id, alarm.uid, isSnooze, firedAt).apply {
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
            .setOnlyAlertOnce(false)
            .setShowWhen(true)
            .setWhen(firedAt)
            .setColor(0xFF5AA2F5.toInt())
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun stopRinging() {
        stopCurrentForPromotion()
        stopForegroundAndClear()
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
        private const val KEY_QUEUE = "pending_sessions"

        /**
         * Starts the ringing service. Returns false (and logs) when the system refuses the start
         * so the caller — [AlarmReceiver] — can show a missed-ring notice and reschedule
         * repeating alarms instead of silently dropping the occurrence (audit A1b/A2b).
         */
        fun start(
            context: Context,
            alarmId: Int,
            alarmUid: String,
            isSnooze: Boolean,
            firedAt: Long
        ): Boolean {
            val intent = Intent(context, AlarmRingService::class.java).apply {
                action = ACTION_START
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                putExtra(AlarmScheduler.EXTRA_ALARM_UID, alarmUid)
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

        /** Stops the ringing session identified by [alarmId]/[alarmUid] only (finding 3). */
        fun stop(context: Context, alarmId: Int = -1, alarmUid: String? = null) {
            val intent = Intent(context, AlarmRingService::class.java).apply {
                action = ACTION_STOP
                if (alarmId > 0) putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                if (alarmUid != null) putExtra(AlarmScheduler.EXTRA_ALARM_UID, alarmUid)
            }
            runCatching { context.startService(intent) }
        }
    }
}
