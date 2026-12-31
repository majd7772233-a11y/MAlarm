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

    /** True when [alarm]'s routine profile is the active one (Phase 3). */
    fun isProfileActive(alarm: Alarm): Boolean =
        com.magd.malarm.data.ProfilePolicy.isActive(
            alarm.profileId, repo.state.value.settings.activeProfileId
        )

    /** Schedules the regular occurrence (idempotent: replaces any previous pending intent). */
    fun schedule(alarm: Alarm) {
        cancelRegular(alarm.id)
        if (!alarm.enabled || !isProfileActive(alarm)) return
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
        clearSnoozeTrigger(alarmId)
        com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
    }

    fun scheduleSnooze(alarm: Alarm, minutes: Int, now: Long = System.currentTimeMillis()) {
        cancelSnoozeSilently(alarm.id)
        val triggerAt = now + minutes.coerceIn(1, 120) * 60_000L
        scheduleAt(triggerAt, alarmPendingIntent(alarm.id, snooze = true, alarmUid = alarm.uid))
        persistSnoozeTrigger(alarm.id, alarm.uid, triggerAt)
        com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
    }

    /** Call after the user solves the challenge. Schedules next repeat or disables one-time alarms. */
    fun onAlarmDismissed(alarm: Alarm, isSnoozeSession: Boolean) {
        clearSnoozeTrigger(alarm.id)
        val latest = repo.getAlarm(alarm.id) ?: alarm
        // Review 1.0.3 finding 4: never re-enable an alarm the user disabled while it was ringing.
        val nextEnabled = AlarmDismissPolicy.enabledAfterDismiss(
            latestEnabled = latest.enabled, isRepeating = latest.isRepeating
        )
        val next = latest.copy(enabled = nextEnabled, skipNext = false, snoozeCount = 0)
        repo.updateAlarm(next)
        if (nextEnabled && next.isRepeating) {
            schedule(next)
        } else {
            cancelRegular(next.id)
            com.magd.malarm.widget.NextAlarmWidget.updateAll(context)
        }
    }

    /** Call when the user snoozes. Regular next occurrence of repeating alarms stays scheduled. */
    fun onSnooze(alarm: Alarm, minutes: Int) {
        val latest = repo.getAlarm(alarm.id) ?: alarm
        val effective = effectiveSnoozeMinutes(minutes, latest.snoozeCount, latest.snoozeEscalation)
        scheduleSnooze(latest, effective)
        // Only an alarm the user kept enabled gets its next regular occurrence armed.
        if (latest.isRepeating && latest.enabled) schedule(latest.copy(skipNext = false))
    }

    fun rescheduleAll() {
        repo.state.value.alarms.forEach { alarm ->
            if (alarm.enabled && isProfileActive(alarm)) {
                schedule(alarm)
                // Review 1.0.3 finding 6: re-arm a still-future snooze across reboot/update.
                val snooze = snoozeTrigger(alarm)
                if (snooze != null && snooze > System.currentTimeMillis()) {
                    scheduleAt(snooze, alarmPendingIntent(alarm.id, snooze = true, alarmUid = alarm.uid))
                }
            } else {
                cancel(alarm.id)
            }
        }
    }

    // --- Snooze trigger persistence (widget/home "next alarm" must include snoozes) ---

    private fun snoozePrefs() = context.getSharedPreferences("malarm_snooze", android.content.Context.MODE_PRIVATE)

    private fun cancelSnoozeSilently(alarmId: Int) {
        alarmManager.cancel(alarmPendingIntent(alarmId, snooze = true))
    }

    private fun persistSnoozeTrigger(alarmId: Int, alarmUid: String, triggerAt: Long) {
        snoozePrefs().edit()
            .putLong(snoozeKey(alarmId), triggerAt)
            .putString(snoozeUidKey(alarmId), alarmUid)
            .apply()
    }

    private fun clearSnoozeTrigger(alarmId: Int) {
        snoozePrefs().edit().remove(snoozeKey(alarmId)).remove(snoozeUidKey(alarmId)).apply()
    }

    /** Persisted snooze time for [alarm], or null when none/stale/uid-mismatched/expired. */
    fun snoozeTrigger(alarm: Alarm): Long? {
        val prefs = snoozePrefs()
        val storedUid = prefs.getString(snoozeUidKey(alarm.id), null)
        if (storedUid.isNullOrBlank() || storedUid != alarm.uid) return null
        val triggerAt = prefs.getLong(snoozeKey(alarm.id), 0L)
        return triggerAt.takeIf { it > System.currentTimeMillis() }
    }

    private fun snoozeKey(alarmId: Int) = "snooze_at_$alarmId"
    private fun snoozeUidKey(alarmId: Int) = "snooze_uid_$alarmId"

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
            val skipDates: Set<String> = alarm.skipDates
            val extraDates: Set<String> = alarm.extraDates - skipDates
            var best: Long? = null

            // Regular occurrences; skip dates are honoured and the scan extends far enough to
            // find the next valid day after exceptions (Phase 3).
            for (dayOffset in 0..370) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = now
                    set(Calendar.HOUR_OF_DAY, alarm.hour.coerceIn(0, 23))
                    set(Calendar.MINUTE, alarm.minute.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                }
                if (cal.timeInMillis <= now) continue
                if (com.magd.malarm.data.TimeUtils.dateKey(cal.timeInMillis) in skipDates) continue
                if (alarm.repeatDays == RepeatDays.NONE) { best = cal.timeInMillis; break }
                val bit = RepeatDays.bitForCalendarDay(cal.get(Calendar.DAY_OF_WEEK))
                if ((alarm.repeatDays and bit) != 0) { best = cal.timeInMillis; break }
            }

            // Extra dates ring at the alarm's time even when the repeat mask excludes that day.
            for (key in extraDates) {
                val parts = key.split("-")
                if (parts.size != 3) continue
                val year = parts[0].toIntOrNull() ?: continue
                val month = parts[1].toIntOrNull() ?: continue
                val day = parts[2].toIntOrNull() ?: continue
                val cal = Calendar.getInstance().apply {
                    clear()
                    set(year, month - 1, day)
                    set(Calendar.HOUR_OF_DAY, alarm.hour.coerceIn(0, 23))
                    set(Calendar.MINUTE, alarm.minute.coerceIn(0, 59))
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (cal.timeInMillis > now && (best == null || cal.timeInMillis < best)) {
                    best = cal.timeInMillis
                }
            }
            return best
        }

        /** snooze escalation rule (Phase 3): base × snooze number, capped at 60 min. */
        fun effectiveSnoozeMinutes(baseMinutes: Int, completedSnoozes: Int, escalate: Boolean): Int {
            val base = baseMinutes.coerceIn(1, 120)
            if (!escalate) return base
            return (base * completedSnoozes.coerceAtLeast(1)).coerceAtMost(60)
        }
    }
}

/** Pure rule for [AlarmScheduler.onAlarmDismissed]: the user's last choice always wins. */
object AlarmDismissPolicy {
    fun enabledAfterDismiss(latestEnabled: Boolean, isRepeating: Boolean): Boolean =
        if (isRepeating) latestEnabled else false
}
