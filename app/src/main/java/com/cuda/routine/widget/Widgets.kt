package com.cuda.routine.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.agendaFor
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.nowMin
import com.cuda.routine.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate

object Widgets {
    suspend fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val alarmIds = mgr.getAppWidgetIds(ComponentName(ctx, NextAlarmWidget::class.java))
        val todayIds = mgr.getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))
        if (alarmIds.isNotEmpty()) {
            val v = alarmViews(ctx)
            alarmIds.forEach { mgr.updateAppWidget(it, v) }
        }
        if (todayIds.isNotEmpty()) {
            val v = todayViews(ctx)
            todayIds.forEach { mgr.updateAppWidget(it, v) }
        }
        DotWidgets.update(ctx)
        FeatureWidgets.update(ctx)
    }

    private fun open(ctx: Context, tab: String) = PendingIntent.getActivity(
        ctx, tab.hashCode(), Intent(ctx, MainActivity::class.java).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private suspend fun alarmViews(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_alarm)
        val next = AlarmScheduler.nextOverall(ctx)
        if (next == null) {
            v.setTextViewText(R.id.w_time, "--:--")
            v.setTextViewText(R.id.w_sub, ctx.getString(R.string.no_alarms_set))
        } else {
            val (a, t) = next
            v.setTextViewText(R.id.w_time, fmtTime(t.hour * 60 + t.minute))
            val day = fmtDate(t.toLocalDate())
            v.setTextViewText(R.id.w_sub, listOf(day, a.label).filter { it.isNotBlank() }.joinToString("  /  "))
        }
        v.setOnClickPendingIntent(R.id.w_root, open(ctx, "alarms"))
        return v
    }

    private suspend fun todayViews(ctx: Context): RemoteViews {
        val db = AppDb.get(ctx)
        val s = db.school()
        val d = LocalDate.now()
        val items = agendaFor(d, db.events().all(), db.routine().all(), s.allLessons(), s.allSubjects(), s.allPeriods(), s.allHolidays())
        val now = nowMin()
        val upcoming = items.filter { (it.end ?: it.start ?: 0) >= now || it.start == null }
        val v = RemoteViews(ctx.packageName, R.layout.widget_today)
        v.setTextViewText(R.id.w_title, fmtDate(d))
        val text = if (upcoming.isEmpty()) ctx.getString(R.string.nothing_left_today)
        else upcoming.take(6).joinToString("\n") { (it.start?.let { m -> fmtTime(m) } ?: ctx.getString(R.string.all_day)) + "   " + it.title }
        v.setTextViewText(R.id.w_list, text)
        v.setOnClickPendingIntent(R.id.w_root, open(ctx, "today"))
        return v
    }
}

abstract class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Prefs.init(ctx)
        val p = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { Widgets.updateAll(ctx) } finally { p.finish() }
        }
    }
}

class NextAlarmWidget : BaseWidget()
class TodayWidget : BaseWidget()
