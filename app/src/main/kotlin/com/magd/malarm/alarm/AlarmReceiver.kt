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
        // A stale PendingIntent from a deleted alarm must not ring a newer alarm that recycled
        // its numeric id. Review 1.0.3 finding 14: broadcasts without a verifiable uid are now
        // rejected outright — migration assigns uids on load, and BootReceiver re-arms every
        // alarm with uid-bearing intents right after an update.
        val alarmUid = intent.getStringExtra(AlarmScheduler.EXTRA_ALARM_UID)
        if (alarmUid.isNullOrBlank() || alarmUid != alarm.uid) return
        // Phase 3: an alarm whose routine profile is no longer active must not ring even if a
        // stale PendingIntent survived the profile switch.
        if (!com.magd.malarm.data.ProfilePolicy.isActive(
                alarm.profileId, repo.state.value.settings.activeProfileId
            )
        ) return

        if (!isSnooze && alarm.snoozeCount > 0) {
            // Fresh occurrence: the advanced-snooze counter starts over (Phase 3).
            repo.updateAlarm(alarm.copy(snoozeCount = 0))
        }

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
        val started = AlarmRingService.start(
            context,
            alarm.id,
            alarm.uid,
            isSnooze,
            System.currentTimeMillis()
        )
        if (!started) {
            // The service may never have entered onStartCommand (startForegroundService refused),
            // so its own failure notice never ran: always persist the missed-ring notice here,
            // then apply the pure failure plan for rescheduling/disabling (finding A3/A2b).
            val plan = RingStartFailurePolicy.plan(alarm.isRepeating, isSnooze)
            if (plan.notifyUser) repo.markRingStartFailed()
            if (plan.rescheduleRepeat) {
                // Last-resort safety net: schedule() again in case the pre-ring reschedule failed too.
                scheduler.schedule(alarm)
            }
            if (plan.disableOneTime) {
                // One-time (non-snooze) alarm whose only occurrence was consumed by the failed
                // start: disable it instead of leaving an enabled alarm with nothing scheduled.
                repo.updateAlarm(alarm.copy(enabled = false, skipNext = false))
            }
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
        // AlarmManager drops its alarms across reboot: re-arm the tools timer as well (A4).
        SystemTimer.rescheduleAfterBoot(context)
    }
}
