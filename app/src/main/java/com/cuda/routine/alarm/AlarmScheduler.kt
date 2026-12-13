package com.cuda.routine.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.cuda.routine.data.Alarm
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.ClockTimer
import com.cuda.routine.data.Days
import com.cuda.routine.data.Holiday
import com.cuda.routine.ui.MainActivity
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Schedules alarms through AlarmManager.setAlarmClock, the same path stock clock apps use.
 * The system treats these as user-visible alarms: they fire exactly, wake the device from
 * Doze, and are let through by Do Not Disturb and Digital Wellbeing bedtime mode.
 */
object AlarmScheduler {
    const val ACTION_FIRE = "com.cuda.routine.ALARM_FIRE"
    const val ACTION_TIMER = "com.cuda.routine.TIMER_FIRE"
    const val EXTRA_ALARM = "alarm_id"
    const val EXTRA_TIMER = "timer_id"
    const val EXTRA_SNOOZE = "snooze_count"
    private const val SNOOZE_BASE = 2_000_000
    private const val TIMER_BASE = 1_000_000

    fun nextTrigger(a: Alarm, holidays: List<Holiday>, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime? {
        val zone = ZoneId.systemDefault()
        if (a.days == 0 && a.date != null) {
            val t = LocalDate.ofEpochDay(a.date).atTime(a.hour, a.minute).atZone(zone)
            return if (t.isAfter(now)) t else null
        }
        val base = now.toLocalDate()
        for (i in 0..400) {
            val day = base.plusDays(i.toLong())
            val t = day.atTime(a.hour, a.minute).atZone(zone)
            if (!t.isAfter(now)) continue
            if (t.toInstant().toEpochMilli() <= a.skipUntil) continue
            if (a.days != 0 && !Days.has(a.days, day.dayOfWeek.value)) continue
            if (a.skipHolidays && holidays.any { day.toEpochDay() in it.start..it.end }) continue
            return t
        }
        return null
    }

    private fun am(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    fun canExact(ctx: Context) = Build.VERSION.SDK_INT < 31 || am(ctx).canScheduleExactAlarms()

    private fun showIntent(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).putExtra("tab", "alarms"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun firePi(ctx: Context, id: Long, code: Int, snooze: Int = 0): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, code,
            Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE)
                .putExtra(EXTRA_ALARM, id).putExtra(EXTRA_SNOOZE, snooze),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun timerPi(ctx: Context, id: Long): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, TIMER_BASE + id.toInt(),
            Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_TIMER).putExtra(EXTRA_TIMER, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun setClock(ctx: Context, at: Long, pi: PendingIntent) {
        val am = am(ctx)
        if (canExact(ctx)) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(ctx)), pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    fun schedule(ctx: Context, a: Alarm, holidays: List<Holiday>) {
        val pi = firePi(ctx, a.id, a.id.toInt())
        val next = if (a.enabled) nextTrigger(a, holidays) else null
        if (next == null) am(ctx).cancel(pi) else setClock(ctx, next.toInstant().toEpochMilli(), pi)
    }

    fun cancel(ctx: Context, id: Long) {
        am(ctx).cancel(firePi(ctx, id, id.toInt()))
        am(ctx).cancel(firePi(ctx, id, SNOOZE_BASE + id.toInt()))
    }

    fun snooze(ctx: Context, a: Alarm, count: Int) {
        val at = System.currentTimeMillis() + a.snoozeMin * 60_000L
        setClock(ctx, at, firePi(ctx, a.id, SNOOZE_BASE + a.id.toInt(), count))
        SnoozeState.set(ctx, a.id, at)
    }

    /** Rings this alarm in a few seconds, to try out sound and challenge. */
    fun test(ctx: Context, a: Alarm, seconds: Int = 5) {
        setClock(ctx, System.currentTimeMillis() + seconds * 1000L, firePi(ctx, a.id, SNOOZE_BASE + a.id.toInt(), -1))
    }

    /** Rings again in [minutes] unless the wake check is answered. Uses the snooze slot. */
    fun wakeCheck(ctx: Context, a: Alarm, minutes: Int) {
        setClock(ctx, System.currentTimeMillis() + minutes * 60_000L, firePi(ctx, a.id, SNOOZE_BASE + a.id.toInt(), 50))
    }

    fun clearSnooze(ctx: Context, id: Long) {
        am(ctx).cancel(firePi(ctx, id, SNOOZE_BASE + id.toInt()))
        SnoozeState.set(ctx, id, 0)
    }

    fun scheduleTimer(ctx: Context, t: ClockTimer) {
        val pi = timerPi(ctx, t.id)
        if (t.endAt == null) am(ctx).cancel(pi) else setClock(ctx, t.endAt, pi)
    }

    fun cancelTimer(ctx: Context, id: Long) = am(ctx).cancel(timerPi(ctx, id))

    /** Re-arm every alarm and running timer. Called after boot, time changes and edits. */
    suspend fun rescheduleAll(ctx: Context) {
        val db = AppDb.get(ctx)
        val holidays = db.school().allHolidays()
        val now = System.currentTimeMillis()
        db.alarms().all().forEach { a ->
            // One-off alarms whose time passed while the phone was off get turned off.
            if (a.enabled && a.days == 0 && nextTrigger(a, holidays) == null) {
                db.alarms().upsert(a.copy(enabled = false))
                cancel(ctx, a.id)
            } else schedule(ctx, a, holidays)
            val snoozeAt = SnoozeState.get(ctx, a.id)
            if (snoozeAt > now) setClock(ctx, snoozeAt, firePi(ctx, a.id, SNOOZE_BASE + a.id.toInt(), 1))
        }
        db.misc().allTimers().forEach { t ->
            if (t.endAt != null) {
                if (t.endAt <= now) db.misc().upsertTimer(t.copy(endAt = null, pausedLeft = null))
                else scheduleTimer(ctx, t)
            }
        }
    }

    /** Next ring time across all enabled alarms, for the UI and widget. */
    suspend fun nextOverall(ctx: Context): Pair<Alarm, ZonedDateTime>? {
        val db = AppDb.get(ctx)
        val holidays = db.school().allHolidays()
        return db.alarms().all().filter { it.enabled }
            .mapNotNull { a -> nextTrigger(a, holidays)?.let { a to it } }
            .minByOrNull { it.second }
    }
}

object SnoozeState {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("snooze", Context.MODE_PRIVATE)
    fun set(ctx: Context, id: Long, at: Long) = sp(ctx).edit().putLong("s$id", at).apply()
    fun get(ctx: Context, id: Long) = sp(ctx).getLong("s$id", 0)
}
