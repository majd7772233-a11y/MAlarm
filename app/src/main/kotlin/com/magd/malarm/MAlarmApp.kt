package com.magd.malarm

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.magd.malarm.alarm.AlarmScheduler
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AlarmRepository
import com.magd.malarm.tools.StopwatchState
import com.magd.malarm.tools.TimerState

class MAlarmApp : Application() {
    lateinit var repository: AlarmRepository
        private set
    lateinit var scheduler: AlarmScheduler
        private set

    // Hoisted to the application so rotation / portrait-landscape switches never reset a running
    // timer, stopwatch or an open alarm editor.
    val stopwatch = StopwatchState()
    val timer = TimerState()
    var editorOpen: Boolean by mutableStateOf(false)
    var editorIsNew: Boolean by mutableStateOf(true)
    var editorAlarm: Alarm? by mutableStateOf(null)

    /** True while a MainActivity is started (visible/foreground), used to arbitrate timer alerts. */
    @Volatile var appInForeground: Boolean = false

    override fun onCreate() {
        super.onCreate()
        repository = AlarmRepository(this)
        scheduler = AlarmScheduler(this, repository)
    }
}
