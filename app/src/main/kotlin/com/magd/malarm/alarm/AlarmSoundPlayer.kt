package com.magd.malarm.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import com.magd.malarm.data.Alarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Outcome of an audio start attempt; consumed by the ringing service (audit A6). */
enum class SoundStartResult { STARTED, FALLBACK_TO_DEFAULT, FAILED }

/**
 * Plays alarm audio with optional gradual volume ramp and vibration. One instance per ringing
 * session (or preview). Uses USAGE_ALARM so it follows the alarm volume stream.
 *
 * Reliability contract (audit A6): [MediaPlayer] is prepared asynchronously with success/failure
 * listeners so a slow or large custom file never blocks the ringing screen. Any failure of the
 * custom URI falls back to the RingtoneManager path and then to the guaranteed default alarm
 * tone. The caller can register [onStartResult] to learn that the default fallback was used and
 * persist a user notice. `Ringtone.setVolume` (API 28+) is guarded.
 */
class AlarmSoundPlayer(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var rampJob: Job? = null
    private var scope: CoroutineScope? = null
    private var startResultListener: ((SoundStartResult) -> Unit)? = null
    private var sessionId = 0

    val isPlaying: Boolean
        get() = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false) ||
                runCatching { ringtone?.isPlaying == true }.getOrDefault(false)

    private fun report(result: SoundStartResult) {
        if (result == SoundStartResult.FAILED) Log.e(TAG, "all audio paths failed")
        startResultListener?.let { runCatching { it(result) } }
    }

    fun start(alarm: Alarm, onResult: ((SoundStartResult) -> Unit)? = null) {
        stop()
        startResultListener = onResult
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val customUri = alarm.ringtoneUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        val uri = customUri ?: defaultAlarmUri()
        startSound(uri, alarm.gradualWake, isCustomTarget = customUri != null)
        if (alarm.vibrationEnabled) startVibration(alarm.smartVibration)
    }

    fun startPreview(uri: Uri?, onResult: ((SoundStartResult) -> Unit)? = null) {
        stop()
        startResultListener = onResult
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        startSound(uri ?: defaultAlarmUri(), ramp = false, isCustomTarget = uri != null)
    }

    /**
     * Attempts [uri] with an async-prepared MediaPlayer (audit A6). Any failure falls back to
     * RingtoneManager with the same URI, then to the guaranteed default alarm tone. The outcome
     * reaches the caller through [report]:
     * - STARTED: the requested URI plays (custom or default alike).
     * - FALLBACK_TO_DEFAULT: the custom URI failed and the default alarm tone plays instead.
     * - FAILED: nothing could be played.
     */
    private fun startSound(uri: Uri, ramp: Boolean, isCustomTarget: Boolean) {
        val mySession = sessionId
        val mp = MediaPlayer()
        var settled = false
        // Report at most once per session: a later playback error after a successful start must
        // not trigger a second fallback chain or a duplicate user notice.
        val settle: (SoundStartResult) -> Unit = { result ->
            if (!settled && mySession == sessionId) {
                settled = true
                report(result)
            }
        }
        val stale = { mySession != sessionId }

        runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setDataSource(context, uri)
            mp.isLooping = true
            mp.setOnErrorListener { _, what, extra ->
                Log.e(TAG, "MediaPlayer error what=$what extra=$extra uri=$uri")
                runCatching { mp.release() }
                if (stale()) return@setOnErrorListener true
                if (mediaPlayer == mp) mediaPlayer = null
                fallbackToRingtone(uri, ramp, isCustomTarget, settle, stale)
                true
            }
            mp.setOnPreparedListener { player ->
                if (stale()) {
                    runCatching { player.release() }
                    return@setOnPreparedListener
                }
                val startVolume = if (ramp) 0.08f else 1f
                val began = runCatching {
                    player.setVolume(startVolume, startVolume)
                    player.start()
                }.isSuccess
                if (!began) {
                    runCatching { player.release() }
                    if (mediaPlayer == mp) mediaPlayer = null
                    fallbackToRingtone(uri, ramp, isCustomTarget, settle, stale)
                    return@setOnPreparedListener
                }
                mediaPlayer = mp
                if (ramp) beginRamp()
                settle(SoundStartResult.STARTED)
            }
            // Async prepare: a big/slow custom file must not block the ringing screen.
            mp.prepareAsync()
        }.onFailure { t ->
            Log.w(TAG, "MediaPlayer setup failed for uri=$uri", t)
            runCatching { mp.release() }
            if (!stale()) fallbackToRingtone(uri, ramp, isCustomTarget, settle, stale)
        }
    }

    /** Second chance: play the same URI through RingtoneManager instead of MediaPlayer. */
    private fun fallbackToRingtone(
        uri: Uri,
        ramp: Boolean,
        isCustomTarget: Boolean,
        settle: (SoundStartResult) -> Unit,
        stale: () -> Boolean
    ) {
        if (playRingtone(uri)) {
            if (ramp) beginRamp()
            settle(SoundStartResult.STARTED)
            return
        }
        if (stale()) return
        // Guaranteed default fallback (audit A6): never leave the alarm silent just because a
        // custom URI is unreadable. When the failing URI was itself the default tone, this is a
        // no-op retry through the same helper with the notification tone as last resort.
        val playedDefault = playRingtone(defaultAlarmUri())
        if (playedDefault) {
            settle(if (isCustomTarget) SoundStartResult.FALLBACK_TO_DEFAULT else SoundStartResult.STARTED)
        } else {
            settle(SoundStartResult.FAILED)
        }
    }

    private fun playRingtone(uri: Uri): Boolean = runCatching {
        val r = RingtoneManager.getRingtone(context, uri) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) r.isLooping = true
        r.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        r.play()
        ringtone = r
        true
    }.getOrDefault(false)

    private fun beginRamp() {
        val s = scope ?: return
        rampJob?.cancel()
        rampJob = s.launch {
            val steps = 30
            for (i in 1..steps) {
                delay(1000)
                val v = 0.08f + (1f - 0.08f) * (i.toFloat() / steps)
                runCatching { mediaPlayer?.setVolume(v, v) }
                // Ringtone.setVolume requires API 28 (audit A6 lint fix).
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching { ringtone?.setVolume(v) }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startVibration(smart: Boolean) {
        val vib: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                ?: return
        } else {
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        }
        if (!vib.hasVibrator()) return
        vibrator = vib
        val pattern = if (smart) longArrayOf(0, 220, 1800) else longArrayOf(0, 650, 450, 650, 900)
        runCatching {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    val effect = VibrationEffect.createWaveform(pattern, 0)
                    val attrs = android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_ALARM)
                    vib.vibrate(effect, attrs)
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O -> {
                    val effect = VibrationEffect.createWaveform(pattern, 0)
                    val attrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    vib.vibrate(effect, attrs)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vib.vibrate(pattern, 0)
                }
            }
        }
    }

    fun stop() {
        sessionId++
        rampJob?.cancel(); rampJob = null
        scope?.cancel(); scope = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { ringtone?.stop() }
        ringtone = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        startResultListener = null
    }

    companion object {
        private const val TAG = "AlarmSoundPlayer"

        fun defaultAlarmUri(): Uri =
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: Settings.System.DEFAULT_NOTIFICATION_URI
    }
}
