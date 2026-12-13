package com.cuda.routine.extra

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.Alarm

/** "Awake?" a few minutes after the alarm. No answer = it rings again. */
object WakeCheck {
    const val MINUTES = 4
    private const val NOTIF = 7070

    @SuppressLint("MissingPermission")
    fun arm(ctx: Context, a: Alarm) {
        AlarmScheduler.wakeCheck(ctx, a, MINUTES)
        val yes = PendingIntent.getBroadcast(
            ctx, 7071, Intent(ctx, WakeCheckReceiver::class.java).putExtra("id", a.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, App.CH_REMIND)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(ctx.getString(R.string.wake_check_q))
            .setContentText(ctx.getString(R.string.wake_check_text, MINUTES))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .addAction(0, ctx.getString(R.string.wake_check_yes), yes)
            .setContentIntent(yes)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF, n) }
    }

    fun answered(ctx: Context, id: Long) {
        AlarmScheduler.clearSnooze(ctx, id)
        NotificationManagerCompat.from(ctx).cancel(NOTIF)
    }
}

class WakeCheckReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        WakeCheck.answered(ctx, intent.getLongExtra("id", -1))
    }
}
