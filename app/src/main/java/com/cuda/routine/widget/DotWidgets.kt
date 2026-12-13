package com.cuda.routine.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.RemoteViews
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.today
import com.cuda.routine.ui.DotFont
import com.cuda.routine.ui.MainActivity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Nothing-style widgets: dot-matrix numbers drawn into bitmaps, mono labels, one red dot. */
object DotWidgets {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val RED = 0xFFD71921.toInt()

    private fun open(ctx: Context, tab: String) = PendingIntent.getActivity(
        ctx, ("dot$tab").hashCode(), Intent(ctx, MainActivity::class.java).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    suspend fun update(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val clock = mgr.getAppWidgetIds(ComponentName(ctx, DotClockWidget::class.java))
        val steps = mgr.getAppWidgetIds(ComponentName(ctx, StepsWidget::class.java))
        if (clock.isNotEmpty()) { val v = clockViews(ctx); clock.forEach { mgr.updateAppWidget(it, v) } }
        if (steps.isNotEmpty()) { val v = stepViews(ctx); steps.forEach { mgr.updateAppWidget(it, v) } }
    }

    private suspend fun clockViews(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_dot)
        val next = AlarmScheduler.nextOverall(ctx)
        v.setTextViewText(R.id.w_label, ctx.getString(R.string.next_alarm_caps))
        if (next == null) {
            v.setImageViewBitmap(R.id.w_dots, DotFont.bitmap("--:--", 14, WHITE))
            v.setTextViewText(R.id.w_sub, ctx.getString(R.string.no_alarms_set))
        } else {
            val (a, t) = next
            v.setImageViewBitmap(R.id.w_dots, DotFont.bitmap(fmtTime(t.hour * 60 + t.minute), 14, WHITE))
            v.setTextViewText(R.id.w_sub, listOf(fmtDate(t.toLocalDate()), a.label).filter { it.isNotBlank() }.joinToString(" / ").uppercase())
        }
        v.setOnClickPendingIntent(R.id.w_root, open(ctx, "alarms"))
        return v
    }

    private suspend fun stepViews(ctx: Context): RemoteViews {
        val steps = AppDb.get(ctx).track().day(today().toEpochDay())?.steps ?: 0
        val v = RemoteViews(ctx.packageName, R.layout.widget_ring)
        v.setImageViewBitmap(R.id.w_dots, ring(steps, Prefs.stepGoal))
        v.setOnClickPendingIntent(R.id.w_root, open(ctx, "steps"))
        return v
    }

    /** Ring of 36 dots filled to the goal, the step count in the middle as dot-matrix. */
    fun ring(steps: Int, goal: Int): Bitmap {
        val size = 420
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val dots = 36
        val lit = ((steps.toFloat() / goal.coerceAtLeast(1)) * dots).toInt().coerceIn(0, dots)
        val r = size / 2f - 22f
        for (i in 0 until dots) {
            val a = -PI / 2 + 2 * PI * i / dots
            p.color = when { i < lit && i == lit - 1 && lit < dots -> RED; i < lit -> WHITE; else -> 0x33FFFFFF }
            c.drawCircle((size / 2f + r * cos(a)).toFloat(), (size / 2f + r * sin(a)).toFloat(), 10f, p)
        }
        val label = if (steps >= 10_000) "${steps / 1000}K" else steps.toString()
        val num = DotFont.bitmap(label, if (label.length > 4) 9 else 11, WHITE, null)
        c.drawBitmap(num, (size - num.width) / 2f, (size - num.height) / 2f - 10f, null)
        p.color = 0xFF999999.toInt(); p.textSize = 26f; p.typeface = android.graphics.Typeface.MONOSPACE; p.textAlign = Paint.Align.CENTER
        c.drawText("/ $goal", size / 2f, size / 2f + num.height / 2f + 34f, p)
        return bmp
    }
}

class DotClockWidget : BaseWidget()
class StepsWidget : BaseWidget()
