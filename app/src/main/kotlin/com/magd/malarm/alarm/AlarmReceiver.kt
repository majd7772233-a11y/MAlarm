package com.magd.malarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.magd.malarm.MAlarmApp

/** Receives exact alarms (regular + snooze) and starts the foreground ringing service. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as MAlarmApp
        val repo = app.repository
        val scheduler = app.scheduler
        val alarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val alarm = repo.getAlarm(alarmId) ?: return
        if (!alarm.enabled) return

        if (!isSnooze && alarm.skipNext && alarm.isRepeating) {
            val updated = alarm.copy(skipNext = false)
            repo.updateAlarm(updated)
            scheduler.schedule(updated)
            return
        }

        // A repeating alarm's next occurrence is armed BEFORE ringing starts, so a crash, a
        // refused service start or a killed process can never swallow the whole repeat chain
        // (audit A1b). Snooze sessions keep their one-shot pending intent semantics.
        if (!isSnooze && alarm.isRepeating) {
            scheduler.schedule(alarm)
        }

        repo.recordAlarmFired(alarm.id)
        val started = AlarmRingService.start(context, alarm.id, isSnooze, System.currentTimeMillis())
        if (!started && alarm.isRepeating) {
            // Last-resort safety net: schedule() again in case the pre-ring reschedule failed too.
            scheduler.schedule(alarm)
        }
    }
}

/** Re-arms every enabled alarm after reboot, app update, clock or time-zone changes. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val allowed = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON"
        )
        if (action !in allowed) return
        val app = context.applicationContext as MAlarmApp
        app.scheduler.rescheduleAll()
    }
}
