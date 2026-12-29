package com.magd.malarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.magd.malarm.MainActivity
import com.magd.malarm.data.Alarm
import com.magd.malarm.data.AlarmRepository
import com.magd.malarm.data.RepeatDays
import java.util.Calendar

class AlarmScheduler(
    private val context: Context,
    private val repo: AlarmRepository
) {
    private val alarmManager: AlarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExact(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager.canScheduleExactAlarms() else true

    fun nextTrigger(alarm: Alarm, now: Long = System.currentTimeMillis()): Long? =
        computeNextTrigger(alarm, now)

    /** Schedules the regular occurrence (idempotent: replaces any previous pending intent). */
    fun schedule(alarm: Alarm) {
        cancelRegular(alarm.id)
        if (!alarm.enabled) return
        val triggerAt = computeNextTrigger(alarm, System.currentTimeMillis()) ?: return
        val pi = alarmPendingIntent(alarm.id, snooze = false, alarmUid = alarm.uid)
        scheduleAt(triggerAt, pi)
        com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
    }

    fun cancel(alarmId: Int) {
        cancelRegular(alarmId)
        cancelSnooze(alarmId)
        com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
    }

    fun cancelRegular(alarmId: Int) {
        alarmManager.cancel(alarmPendingIntent(alarmId, snooze = false))
    }

    fun cancelSnooze(alarmId: Int) {
        alarmManager.cancel(alarmPendingIntent(alarmId, snooze = true))
    }

    fun scheduleSnooze(alarm: Alarm, minutes: Int, now: Long = System.currentTimeMillis()) {
        cancelSnooze(alarm.id)
        val triggerAt = now + minutes.coerceIn(1, 120) * 60_000L
        scheduleAt(triggerAt, alarmPendingIntent(alarm.id, snooze = true, alarmUid = alarm.uid))
    }

    /** Call after the user solves the challenge. Schedules next repeat or disables one-time alarms. */
    fun onAlarmDismissed(alarm: Alarm, isSnoozeSession: Boolean) {
        cancelSnooze(alarm.id)
        val latest = repo.getAlarm(alarm.id) ?: alarm
        if (latest.isRepeating) {
            val next = latest.copy(enabled = true, skipNext = false)
            repo.updateAlarm(next)
            schedule(next)
        } else {
            val off = latest.copy(enabled = false, skipNext = false)
            repo.updateAlarm(off)
            cancelRegular(off.id)
        }
    }

    /** Call when the user snoozes. Regular next occurrence of repeating alarms stays scheduled. */
    fun onSnooze(alarm: Alarm, minutes: Int) {
        val latest = repo.getAlarm(alarm.id) ?: alarm
        scheduleSnooze(latest, minutes)
        if (latest.isRepeating) schedule(latest.copy(enabled = true))
    }

    fun rescheduleAll() {
        repo.state.value.alarms.forEach { alarm ->
            if (alarm.enabled) schedule(alarm) else cancel(alarm.id)
        }
    }

    private fun scheduleAt(triggerAt: Long, operation: PendingIntent) {
        try {
            if (canScheduleExact()) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    9901,
                    Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showIntent), operation)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
            }
        } catch (se: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }
    }

    private fun alarmPendingIntent(alarmId: Int, snooze: Boolean, alarmUid: String = ""): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = if (snooze) ACTION_SNOOZE_RING else ACTION_ALARM_RING
            data = Uri.parse("malarm://alarm/$alarmId/${if (snooze) "snooze" else "regular"}")
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE, snooze)
            putExtra(EXTRA_ALARM_UID, alarmUid)
        }
        val requestCode = if (snooze) alarmId * 31 + 7919 else alarmId
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_ALARM_RING = "com.magd.malarm.action.ALARM_RING"
        const val ACTION_SNOOZE_RING = "com.magd.malarm.action.SNOOZE_RING"
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_ALARM_UID = "alarm_uid"
        const val EXTRA_IS_SNOOZE = "is_snooze"
        const val EXTRA_FIRED_AT = "fired_at"

        /**
         * Pure trigger calculation. Returns the next epoch millis strictly after [now] that matches
         * the alarm's hour/minute and repeat days. One-time alarms fire today if still ahead,
         * otherwise tomorrow.
         */
        fun computeNextTrigger(alarm: Alarm, now: Long): Long? {
            if (!alarm.enabled) return null
            for (dayOffset in 0..8) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, alarm.hour.coerceIn(0, 23))
                    set(Calendar.MINUTE, alarm.minute.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                }
                if (cal.timeInMillis <= now) continue
                if (alarm.repeatDays == RepeatDays.NONE) return cal.timeInMillis
                val bit = RepeatDays.bitForCalendarDay(cal.get(Calendar.DAY_OF_WEEK))
                if ((alarm.repeatDays and bit) != 0) return cal.timeInMillis
            }
            return null
        }
    }
}
