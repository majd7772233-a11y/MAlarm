package com.magd.malarm.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.magd.malarm.MainActivity
import com.magd.malarm.R
import com.magd.malarm.alarm.AlarmScheduler
import com.magd.malarm.data.AlarmRepository
import com.magd.malarm.data.AppLanguage

/**
 * Home-screen widget showing the next alarm (Phase 3). Read-only and lightweight: it opens
 * the app on tap and is refreshed whenever alarms are (re)scheduled or cancelled, plus on the
 * periodic update declared in `widget_info.xml`.
 */
class NextAlarmWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, appWidgetManager, id) }
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, NextAlarmWidget::class.java))
            if (ids.isEmpty()) return
            ids.forEach { id -> updateWidget(context, manager, id) }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val repo = AlarmRepository(context.applicationContext)
            val settings = repo.state.value.settings
            val arabic = settings.language == AppLanguage.AR
            val now = System.currentTimeMillis()
            val scheduler = AlarmScheduler(context, repo)
            val next = repo.state.value.alarms
                .flatMap { alarm ->
                    val candidates = mutableListOf<Pair<com.magd.malarm.data.Alarm, Long>>()
                    val profileActive = com.magd.malarm.data.ProfilePolicy.isActive(
                        alarm.profileId, settings.activeProfileId
                    )
                    if (!profileActive) return@flatMap candidates
                    if (alarm.enabled && !alarm.skipNext) {
                        AlarmScheduler.computeNextTrigger(alarm, now)?.let { candidates += alarm to it }
                    }
                    // Review 1.0.3 finding 6: a pending snooze is the real next ring.
                    scheduler.snoozeTrigger(alarm)?.let { candidates += alarm to it }
                    candidates
                }
                .minByOrNull { it.second }

            val views = RemoteViews(context.packageName, R.layout.widget_next_alarm)
            views.setTextViewText(
                R.id.widget_title,
                if (arabic) "المنبه القادم" else "Next alarm"
            )
            if (next == null) {
                views.setTextViewText(R.id.widget_time, "--:--")
                views.setTextViewText(
                    R.id.widget_label,
                    if (arabic) "لا يوجد منبه قادم" else "No upcoming alarm"
                )
            } else {
                val (alarm, triggerAt) = next
                // Honour the app's own clock format instead of always showing 24h (finding A5).
                // Show the actual trigger time so a snooze is displayed at its own clock time.
                val triggerCal = java.util.Calendar.getInstance().apply { timeInMillis = triggerAt }
                views.setTextViewText(
                    R.id.widget_time,
                    com.magd.malarm.data.TimeUtils.formatClock(
                        alarm.copy(
                            hour = triggerCal.get(java.util.Calendar.HOUR_OF_DAY),
                            minute = triggerCal.get(java.util.Calendar.MINUTE)
                        ),
                        settings.use24Hour, arabic
                    )
                )
                val remaining = com.magd.malarm.data.TimeUtils.formatCountdown(triggerAt - now, arabic)
                val label = alarm.label.ifBlank { if (arabic) "منبه" else "Alarm" }
                views.setTextViewText(
                    R.id.widget_label,
                    if (arabic) "$label · بعد $remaining" else "$label · in $remaining"
                )
            }

            val openApp = PendingIntent.getActivity(
                context,
                4242,
                Intent(context, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            manager.updateAppWidget(widgetId, views)
        }
    }
}
