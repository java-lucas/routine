package com.cuda.routine.extra

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.SleepLog
import com.cuda.routine.data.agendaFor
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.nowMin
import com.cuda.routine.data.today
import com.cuda.routine.ui.MainActivity
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * A quiet card on the lock screen: what's on now, what's next, the next alarm, and a sleep
 * button. It's a normal ongoing notification, so it shows on the lock screen like any other.
 */
object NowCard {
    const val ID = 4242
    const val CH = "now_card"

    private fun receiver(ctx: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, NowReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun refresh(ctx: Context) { App.io.launch { runCatching { build(ctx) } } }

    @SuppressLint("MissingPermission")
    private suspend fun build(ctx: Context) {
        Prefs.init(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        if (!Prefs.nowCard) { nm.cancel(ID); return }
        val db = AppDb.get(ctx)
        val s = db.school()
        val d = today()
        val agenda = agendaFor(d, db.events().all(), db.routine().all(), s.allLessons(), s.allSubjects(), s.allPeriods(), s.allHolidays())
        val now = nowMin()
        val cur = agenda.firstOrNull { it.start != null && it.end != null && now in it.start until it.end }
        val next = agenda.firstOrNull { it.start != null && it.start > now }
        val alarm = AlarmScheduler.nextOverall(ctx)
        val steps = db.track().day(d.toEpochDay())?.steps ?: 0

        val title: String
        val text: String
        val b = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setOngoing(true).setSilent(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(PendingIntent.getActivity(ctx, ID, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        if (Prefs.sleepStart > 0) {
            title = ctx.getString(R.string.sleeping_since, fmtTime(Prefs.sleepStart))
            text = alarm?.let { ctx.getString(R.string.card_alarm, fmtTime(it.second.hour * 60 + it.second.minute)) } ?: ""
            b.addAction(0, ctx.getString(R.string.woke_up), receiver(ctx, NowReceiver.WAKE, 1))
            b.addAction(0, ctx.getString(R.string.cancel_sleep), receiver(ctx, NowReceiver.CANCEL, 2))
        } else {
            title = when {
                cur != null -> ctx.getString(R.string.card_now, cur.title, cur.end!! - now)
                next != null -> ctx.getString(R.string.card_next, fmtTime(next.start!!), next.title)
                else -> ctx.getString(R.string.nothing_today)
            }
            text = listOfNotNull(
                alarm?.let { ctx.getString(R.string.card_alarm, fmtTime(it.second.hour * 60 + it.second.minute)) },
                if (steps > 0) ctx.getString(R.string.card_steps, steps) else null,
            ).joinToString("  /  ")
            b.addAction(0, ctx.getString(R.string.going_to_sleep), receiver(ctx, NowReceiver.SLEEP, 3))
        }
        b.setContentTitle(title).setContentText(text)
        if (cur != null && Prefs.sleepStart == 0L) b.setProgress(cur.end!! - cur.start!!, now - cur.start, false)
        nm.notify(ID, b.build())

        // Refresh again at the next start or end of something today.
        val marks = agenda.flatMap { listOfNotNull(it.start, it.end) }.filter { it > now }
        val nextMark = (marks.minOrNull() ?: (24 * 60)).coerceAtMost(now + 30)
        val at = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).plusMinutes(nextMark.toLong()).toInstant().toEpochMilli()
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = receiver(ctx, NowReceiver.TICK, 0)
        if (AlarmScheduler.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC, at, pi) else am.set(AlarmManager.RTC, at, pi)
    }
}

class NowReceiver : BroadcastReceiver() {
    companion object {
        const val TICK = "com.cuda.routine.NOW_TICK"
        const val SLEEP = "com.cuda.routine.NOW_SLEEP"
        const val WAKE = "com.cuda.routine.NOW_WAKE"
        const val CANCEL = "com.cuda.routine.NOW_CANCEL"
        const val WATER = "com.cuda.routine.NOW_WATER"
    }
    override fun onReceive(ctx: Context, intent: Intent) {
        Prefs.init(ctx)
        when (intent.action) {
            SLEEP -> if (Prefs.sleepStart == 0L) Prefs.sleepStart = System.currentTimeMillis()
            CANCEL -> Prefs.sleepStart = 0
            WAKE -> Sleep.wake(ctx)
            WATER -> App.save(ctx) {
                val day = com.cuda.routine.data.today().toEpochDay()
                val log = track().day(day) ?: com.cuda.routine.data.DayLog(day)
                track().upsertDay(log.copy(water = log.water + 1))
            }
        }
        NowCard.refresh(ctx)
        App.io.launch { kotlinx.coroutines.delay(300); runCatching { com.cuda.routine.widget.Widgets.updateAll(ctx.applicationContext) } }
    }
}

object Sleep {
    /** Ends the running sleep and logs it, when it's a believable length. */
    fun wake(ctx: Context) {
        val start = Prefs.sleepStart
        if (start <= 0) return
        Prefs.sleepStart = 0
        val now = System.currentTimeMillis()
        if (now - start in 30 * 60_000L..16 * 3600_000L) App.save(ctx) { misc().upsertSleep(SleepLog(start = start, end = now)) }
    }
    fun toggle(ctx: Context) {
        if (Prefs.sleepStart > 0) wake(ctx) else Prefs.sleepStart = System.currentTimeMillis()
        NowCard.refresh(ctx)
    }
}
