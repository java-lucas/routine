package com.cuda.routine.reminder

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Events
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.School
import com.cuda.routine.data.fmtTime
import com.cuda.routine.ui.MainActivity
import com.cuda.routine.widget.Widgets
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch

/** Keeps alarms, reminders and widgets in step with the database. */
object Sync {
    suspend fun all(ctx: Context) {
        Prefs.init(ctx)
        AlarmScheduler.rescheduleAll(ctx)
        Reminders.rescheduleAll(ctx)
        Widgets.updateAll(ctx)
        runCatching { com.cuda.routine.track.Places.sync(ctx) }
        com.cuda.routine.extra.NowCard.refresh(ctx)
    }

    fun schedulePeriodic(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(3, TimeUnit.HOURS).build(),
        )
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "track", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<TrackWorker>(15, TimeUnit.MINUTES).build(),
        )
    }
}

/** Every 15 minutes: steps, your app limits, widgets and the lock screen card. */
class TrackWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        Prefs.init(c)
        runCatching { com.cuda.routine.track.Steps.sample(c) }
        runCatching { com.cuda.routine.track.Limits.check(c) }
        Widgets.updateAll(c)
        com.cuda.routine.extra.NowCard.refresh(c)
        return Result.success()
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result { Sync.all(applicationContext); return Result.success() }
}

/**
 * Notifications for upcoming things: events, routine blocks, lessons, homework, to-dos,
 * exams and the bedtime reminder. The next 48 hours are scheduled with AlarmManager.
 */
object Reminders {
    private const val BASE = 3_000_000
    private const val MAX = 80
    const val EXTRA_TITLE = "t"
    const val EXTRA_TEXT = "x"
    const val EXTRA_KIND = "k"
    const val EXTRA_KEY = "key"

    private data class Rem(val key: String, val at: Long, val title: String, val text: String, val kind: String)

    suspend fun rescheduleAll(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        // Cancel what was scheduled before.
        Prefs.scheduledReminders.split(',').mapNotNull { it.toIntOrNull() }.forEach { code ->
            am.cancel(pi(ctx, code, Intent()))
        }
        val list = compute(ctx).sortedBy { it.at }.take(MAX)
        val codes = mutableListOf<Int>()
        list.forEachIndexed { i, r ->
            val code = BASE + i
            val intent = Intent().putExtra(EXTRA_TITLE, r.title).putExtra(EXTRA_TEXT, r.text)
                .putExtra(EXTRA_KIND, r.kind).putExtra(EXTRA_KEY, r.key)
            val p = pi(ctx, code, intent)
            if (AlarmScheduler.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, p)
            codes += code
        }
        Prefs.scheduledReminders = codes.joinToString(",")
    }

    private fun pi(ctx: Context, code: Int, extras: Intent) = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, ReminderReceiver::class.java).setAction("com.cuda.routine.REMIND").putExtras(extras),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private suspend fun compute(ctx: Context): List<Rem> {
        val db = AppDb.get(ctx)
        val s = db.school()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val horizon = now + 48 * 3600_000L
        val out = mutableListOf<Rem>()
        fun at(d: LocalDate, min: Int) = d.atStartOfDay(zone).plusMinutes(min.toLong()).toInstant().toEpochMilli()
        fun add(key: String, t: Long, title: String, text: String, kind: String) {
            if (t in (now + 1000)..horizon) out += Rem(key, t, title, text, kind)
        }
        val today = LocalDate.now()
        val days = listOf(today, today.plusDays(1), today.plusDays(2))

        val events = db.events().all()
        for (d in days) for (e in Events.on(d, events)) {
            if (e.remindMin < 0) continue
            val start = e.start ?: (8 * 60)
            val text = if (e.start != null) fmtTime(e.start) + (if (e.location.isNotBlank()) " - ${e.location}" else "") else ctx.getString(R.string.all_day)
            add("e${e.id}-${d.toEpochDay()}", at(d, start - e.remindMin), e.title, text, "event")
        }

        val routine = db.routine().all()
        for (d in days) for (b in routine.filter { it.remind && !it.untimed && it.day == d.dayOfWeek.value }) {
            add("r${b.id}-${d.toEpochDay()}", at(d, b.start), b.title, "${fmtTime(b.start)} - ${fmtTime(b.end)}", "routine")
        }
        // Place blocks: a nudge if you are not there a few minutes after the start.
        val places = db.track().allPlaces().associateBy { it.id }
        if (Prefs.placeNudgeMin > 0) for (d in days) for (b in routine.filter { it.placeId != null && !it.untimed && it.day == d.dayOfWeek.value }) {
            val pl = places[b.placeId] ?: continue
            add("p${b.id}-${d.toEpochDay()}", at(d, b.start + Prefs.placeNudgeMin), ctx.getString(R.string.place_nudge, pl.name), b.title, "place")
        }

        if (Prefs.lessonRemind) {
            val lessons = s.allLessons(); val holidays = s.allHolidays()
            val subj = s.allSubjects().associateBy { it.id }; val per = s.allPeriods().associateBy { it.number }
            for (d in days) for (l in School.lessonsOn(d, lessons, holidays)) {
                val sub = subj[l.subjectId] ?: continue
                val p = per[l.period] ?: continue
                val room = l.room.ifBlank { sub.room }
                add(
                    "l${l.id}-${d.toEpochDay()}", at(d, p.start - Prefs.lessonRemindMin), sub.name,
                    ctx.getString(R.string.lesson_starts, fmtTime(p.start)) + if (room.isNotBlank()) " - $room" else "", "lesson",
                )
            }
        }

        if (Prefs.homeworkRemind) {
            val subj = s.allSubjects().associateBy { it.id }
            for (h in s.allHomework().filter { !it.done }) {
                val due = LocalDate.ofEpochDay(h.due)
                val name = h.subjectId?.let { subj[it]?.name }
                add("h${h.id}", at(due.minusDays(1), Prefs.homeworkRemindAt), ctx.getString(R.string.homework_due_tomorrow),
                    listOfNotNull(name, h.title).joinToString(": "), "homework")
            }
        }

        for (t in db.todos().all().filter { !it.done && it.due != null }) {
            add("t${t.id}", at(LocalDate.ofEpochDay(t.due!!), t.dueTime ?: (9 * 60)), t.title, ctx.getString(R.string.todo_due), "todo")
        }

        if (Prefs.examRemind) {
            val subj = s.allSubjects().associateBy { it.id }
            for (e in s.allExams()) {
                val d = LocalDate.ofEpochDay(e.date)
                val name = listOfNotNull(e.subjectId?.let { subj[it]?.name }, e.title.ifBlank { null }).joinToString(": ")
                add("x${e.id}-7", at(d.minusDays(7), 18 * 60), ctx.getString(R.string.exam_in_days, 7), name, "exam")
                add("x${e.id}-1", at(d.minusDays(1), 18 * 60), ctx.getString(R.string.exam_tomorrow), name, "exam")
            }
        }

        if (Prefs.autoSleep && Prefs.bedtime) {
            for (d in days) add("s${d.toEpochDay()}", at(d, Prefs.bedtimeAt), "sleep", "", "autosleep")
        }
        if (Prefs.bedtime) {
            for (d in days) add(
                "b${d.toEpochDay()}", at(d, Prefs.bedtimeAt - Prefs.bedtimeBefore), ctx.getString(R.string.bedtime_soon),
                ctx.getString(R.string.bedtime_text, fmtTime(Prefs.bedtimeAt)), "bedtime",
            )
        }
        return out
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Prefs.init(ctx)
        when (intent.action) {
            ACTION_SLEEP -> {
                if (Prefs.sleepStart == 0L) Prefs.sleepStart = System.currentTimeMillis()
                com.cuda.routine.extra.NowCard.refresh(ctx)
                ctx.getSystemService(NotificationManager::class.java).cancel(BEDTIME_ID)
                return
            }
        }
        val title = intent.getStringExtra(Reminders.EXTRA_TITLE) ?: return
        val text = intent.getStringExtra(Reminders.EXTRA_TEXT) ?: ""
        val kind = intent.getStringExtra(Reminders.EXTRA_KIND) ?: ""
        val key = intent.getStringExtra(Reminders.EXTRA_KEY) ?: title
        if (kind == "autosleep") {
            // Starts the sleep log on its own at bedtime, so nothing has to be tapped.
            if (Prefs.sleepStart == 0L) Prefs.sleepStart = System.currentTimeMillis()
            com.cuda.routine.extra.NowCard.refresh(ctx)
            return
        }
        if (kind == "place") {
            // Skip the nudge when the block is already ticked off.
            val id = key.removePrefix("p").substringBefore('-').toLongOrNull()
            val day = key.substringAfter('-').toLongOrNull()
            if (id != null && day != null) {
                val pending = goAsync()
                App.io.launch {
                    try {
                        if (AppDb.get(ctx).track().done(id, day) == null) {
                            com.cuda.routine.track.Places.checkNow(ctx)
                            if (AppDb.get(ctx).track().done(id, day) == null) show(ctx, title, text, "routine", key)
                        }
                    } finally { pending.finish() }
                }
                return
            }
        }
        show(ctx, title, text, kind, key)
    }

    private fun show(ctx: Context, title: String, text: String, kind: String, key: String) {
        val open = PendingIntent.getActivity(
            ctx, key.hashCode(), Intent(ctx, MainActivity::class.java).putExtra("tab", kind).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(ctx, App.CH_REMIND)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(if (kind == "event") NotificationCompat.CATEGORY_EVENT else NotificationCompat.CATEGORY_REMINDER)
        val id = if (kind == "bedtime") BEDTIME_ID else key.hashCode()
        if (kind == "bedtime") {
            val sleep = PendingIntent.getBroadcast(
                ctx, 77, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_SLEEP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(0, ctx.getString(R.string.going_to_sleep), sleep)
        }
        runCatching { ctx.getSystemService(NotificationManager::class.java).notify(id, b.build()) }
    }

    companion object {
        const val ACTION_SLEEP = "com.cuda.routine.SLEEP"
        const val BEDTIME_ID = 5151
    }
}
