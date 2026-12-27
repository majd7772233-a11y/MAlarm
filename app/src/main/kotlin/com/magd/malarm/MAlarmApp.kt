package com.magd.malarm

import android.app.Application
import com.magd.malarm.alarm.AlarmScheduler
import com.magd.malarm.data.AlarmRepository

class MAlarmApp : Application() {
    lateinit var repository: AlarmRepository
        private set
    lateinit var scheduler: AlarmScheduler
        private set

    override fun onCreate() {
        super.onCreate()
        repository = AlarmRepository(this)
        scheduler = AlarmScheduler(this, repository)
    }
}
