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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
            val arabic = repo.state.value.settings.language == AppLanguage.AR
            val now = System.currentTimeMillis()
            val next = repo.state.value.alarms
                .filter { it.enabled && !it.skipNext }
                .mapNotNull { alarm -> AlarmScheduler.computeNextTrigger(alarm, now)?.let { alarm to it } }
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
                val format = SimpleDateFormat("HH:mm", Locale.US)
                views.setTextViewText(R.id.widget_time, format.format(Date(triggerAt)))
                views.setTextViewText(
                    R.id.widget_label,
                    alarm.label.ifBlank { if (arabic) "منبه" else "Alarm" }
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
