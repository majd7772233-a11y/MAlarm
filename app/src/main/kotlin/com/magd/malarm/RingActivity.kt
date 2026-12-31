package com.magd.malarm

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.inputmethod.InputMethodManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magd.malarm.alarm.AlarmRingService
import com.magd.malarm.alarm.AlarmScheduler
import com.magd.malarm.data.SuccessResult
import com.magd.malarm.ui.GradientBackground
import com.magd.malarm.ui.LocalStrings
import com.magd.malarm.ui.screens.RingScreen
import com.magd.malarm.ui.theme.LocalPalette
import com.magd.malarm.ui.theme.MAlarmTheme

/**
 * Full-screen ringing activity shown over the lock screen. The back button is intentionally
 * ignored: the alarm stops only by solving the challenge or taking a snooze.
 */
class RingActivity : ComponentActivity() {
    private var alarmId by mutableIntStateOf(-1)
    private var alarmUid by mutableStateOf("")
    private var snoozeSession by mutableStateOf(false)
    private var firedAt by mutableLongStateOf(0L)
    private var sessionStartedAt by mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindow()
        handleIntent(intent)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Keep the alarm ringing until the challenge is solved or snooze is tapped.
            }
        })

        val repo = (application as MAlarmApp).repository
        val scheduler = (application as MAlarmApp).scheduler

        setContent {
            val state by repo.state.collectAsStateWithLifecycle()
            MAlarmTheme(settings = state.settings, forceDark = true) {
                val p = LocalPalette.current
                val s = LocalStrings.current
                GradientBackground {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .imePadding()
                    ) {
                        // Review 1.0.3 finding 3: match BOTH the numeric id and the stable uid so
                        // a deleted alarm's recycled id never rebinds this ringing session.
                        val alarm = state.alarms.firstOrNull {
                            it.id == alarmId && alarmUid.isNotBlank() && it.uid == alarmUid
                        }
                        if (alarm == null) {
                            Column(
                                modifier = Modifier.align(Alignment.Center).padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = s.ringMissing,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = p.text,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(16.dp))
                                // Safe exit (back is disabled): releasing the bound stop also
                                // clears any ghost session for this alarm identity.
                                androidx.compose.material3.Button(onClick = {
                                    AlarmRingService.stop(this@RingActivity, alarmId, alarmUid)
                                    finish()
                                }) {
                                    Text(s.ringClose)
                                }
                            }
                        } else {
                            key(alarm.id, snoozeSession, firedAt) {
                                RingScreen(
                                    alarm = alarm,
                                    isSnoozeSession = snoozeSession,
                                    firedAt = firedAt,
                                    settings = state.settings,
                                    onSolve = { steps ->
                                        val solveMs = (SystemClock.elapsedRealtime() - sessionStartedAt).coerceAtLeast(1L)
                                        val result: SuccessResult = repo.recordSuccess(
                                            alarm = alarm,
                                            solveMs = solveMs,
                                            steps = steps,
                                            isSnoozeSession = snoozeSession
                                        )
                                        scheduler.onAlarmDismissed(alarm, snoozeSession)
                                        AlarmRingService.stop(this@RingActivity, alarmId, alarmUid)
                                        hideIme()
                                        result
                                    },
                                    onSnooze = {
                                        repo.recordSnooze(alarm)
                                        scheduler.onSnooze(alarm, alarm.snoozeMinutes)
                                        AlarmRingService.stop(this@RingActivity, alarmId, alarmUid)
                                        finish()
                                    },
                                    onDone = {
                                        // Return to the MAlarm dashboard even when the alarm fired while
                                        // the app was closed (RingActivity lives in its own task).
                                        startActivity(
                                            Intent(this@RingActivity, MainActivity::class.java).apply {
                                                addFlags(
                                                    Intent.FLAG_ACTIVITY_NEW_TASK or
                                                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                                                )
                                            }
                                        )
                                        finish()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val incomingId = intent?.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1) ?: -1
        val incomingUid = intent?.getStringExtra(AlarmScheduler.EXTRA_ALARM_UID).orEmpty()
        val incomingSnooze = intent?.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false) ?: false
        val incomingFiredAt = intent?.getLongExtra(AlarmScheduler.EXTRA_FIRED_AT, System.currentTimeMillis())
            ?: System.currentTimeMillis()
        if (incomingId != alarmId || incomingUid != alarmUid || incomingSnooze != snoozeSession) {
            sessionStartedAt = SystemClock.elapsedRealtime()
        }
        alarmId = incomingId
        alarmUid = incomingUid
        snoozeSession = incomingSnooze
        firedAt = incomingFiredAt
    }

    private fun hideIme() {
        currentFocus?.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(window.decorView.windowToken, 0)
    }

    private fun configureWindow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Keep the keyboard hidden when the ringing screen first appears (avoids IME auto-focus
        // before the window is placed and lets the user see the challenge first).
        window.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        )
        volumeControlStream = AudioManager.STREAM_ALARM
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
    }

    companion object {
        const val EXTRA_ALARM_ID = AlarmScheduler.EXTRA_ALARM_ID
        const val EXTRA_ALARM_UID = AlarmScheduler.EXTRA_ALARM_UID
        const val EXTRA_IS_SNOOZE = AlarmScheduler.EXTRA_IS_SNOOZE
        const val EXTRA_FIRED_AT = AlarmScheduler.EXTRA_FIRED_AT

        fun intentFor(context: Context, alarmId: Int, alarmUid: String, isSnooze: Boolean, firedAt: Long): Intent =
            Intent(context, RingActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION
                )
                putExtra(EXTRA_ALARM_ID, alarmId)
                putExtra(EXTRA_ALARM_UID, alarmUid)
                putExtra(EXTRA_IS_SNOOZE, isSnooze)
                putExtra(EXTRA_FIRED_AT, firedAt)
            }
    }
}
