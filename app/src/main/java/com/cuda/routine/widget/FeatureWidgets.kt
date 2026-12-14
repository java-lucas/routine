package com.cuda.routine.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.cuda.routine.R
import com.cuda.routine.block.BlockerService
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.DayLog
import com.cuda.routine.data.Days
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.School
import com.cuda.routine.data.agendaFor
import com.cuda.routine.data.date
import com.cuda.routine.data.daysUntil
import com.cuda.routine.data.fmtDuration
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.nowMin
import com.cuda.routine.data.taktScore
import com.cuda.routine.data.today
import com.cuda.routine.extra.NowReceiver
import com.cuda.routine.track.ScreenTime
import com.cuda.routine.ui.DotFont
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.MainActivity
import com.cuda.routine.ui.screens.fmtGrade
import kotlin.math.hypot

/**
 * One home and lock screen widget per feature. They all share one layout: a label in the
 * feature's hue, a halftone corner in that hue, a dot-matrix value, a short line, an optional
 * list and an optional button.
 */
object FeatureWidgets {
    private class Kind(val cls: Class<*>, val route: String, val label: Int, val build: suspend (Context, AppDb, RemoteViews) -> Unit)

    private val kinds = listOf(
        Kind(RoutineWidget::class.java, "week", R.string.week_title) { c, db, v -> routine(c, db, v) },
        Kind(CalendarWidget::class.java, "calendar", R.string.tab_calendar) { c, db, v -> calendar(c, db, v) },
        Kind(TimetableWidget::class.java, "school", R.string.timetable) { c, db, v -> timetable(c, db, v) },
        Kind(HomeworkWidget::class.java, "homework", R.string.homework) { c, db, v -> homework(c, db, v) },
        Kind(ExamsWidget::class.java, "exams", R.string.exams) { c, db, v -> exams(c, db, v) },
        Kind(GradesWidget::class.java, "grades", R.string.grades) { c, db, v -> grades(c, db, v) },
        Kind(TodosWidget::class.java, "todos", R.string.todos) { c, db, v -> todos(c, db, v) },
        Kind(HabitsWidget::class.java, "habits", R.string.habits) { c, db, v -> habits(c, db, v) },
        Kind(FocusWidget::class.java, "focus", R.string.focus) { c, db, v -> focus(c, db, v) },
        Kind(TimersWidget::class.java, "clock", R.string.w_timers) { c, db, v -> timers(c, db, v) },
        Kind(SleepWidget::class.java, "sleep", R.string.sleep) { c, db, v -> sleep(c, db, v) },
        Kind(WaterWidget::class.java, "journal", R.string.water) { c, db, v -> water(c, db, v) },
        Kind(ScreenWidget::class.java, "screentime", R.string.screen_time) { c, _, v -> screen(c, v) },
        Kind(BlockerWidget::class.java, "blocker", R.string.blocker_title) { c, _, v -> blocker(c, v) },
        Kind(ScoreWidget::class.java, "stats", R.string.w_score) { c, db, v -> score(c, db, v) },
    )

    suspend fun update(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val db = AppDb.get(ctx)
        for (k in kinds) {
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, k.cls))
            if (ids.isEmpty()) continue
            val v = build(ctx, db, k)
            ids.forEach { mgr.updateAppWidget(it, v) }
        }
    }

    /** Every widget's current views, in picker order. Used for previews. */
    internal suspend fun all(ctx: Context): List<RemoteViews> = AppDb.get(ctx).let { db -> kinds.map { build(ctx, db, it) } }

    private suspend fun build(ctx: Context, db: AppDb, k: Kind): RemoteViews {
        run {
            val hue = Hue.of(k.route).toArgb()
            val v = RemoteViews(ctx.packageName, R.layout.widget_card)
            v.setTextViewText(R.id.w_label, ctx.getString(k.label).uppercase())
            v.setTextColor(R.id.w_label, hue)
            v.setImageViewBitmap(R.id.w_tex, texture(hue))
            v.setOnClickPendingIntent(R.id.w_root, open(ctx, k.route))
            runCatching { k.build(ctx, db, v) }
            if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(R.id.w_btn, "setBackgroundTintList", ColorStateList.valueOf(hue))
            return v
        }
    }

    // ---- shared bits ----

    private fun open(ctx: Context, tab: String) = PendingIntent.getActivity(
        ctx, ("w$tab").hashCode(), Intent(ctx, MainActivity::class.java).putExtra("tab", tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(ctx: Context, action: String) = PendingIntent.getBroadcast(
        ctx, action.hashCode(), Intent(ctx, NowReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun value(v: RemoteViews, text: String, hue: Int? = null) {
        v.setImageViewBitmap(R.id.w_dots, DotFont.bitmap(text, 12, hue ?: 0xFFFFFFFF.toInt(), 0x1FFFFFFF))
    }

    private fun sub(v: RemoteViews, text: String) = v.setTextViewText(R.id.w_sub, text)

    private val rows = intArrayOf(R.id.w_l1, R.id.w_l2, R.id.w_l3, R.id.w_l4, R.id.w_l5)

    private fun list(v: RemoteViews, items: List<String>) {
        rows.forEachIndexed { i, id ->
            val t = items.getOrNull(i)
            v.setViewVisibility(id, if (t == null) View.GONE else View.VISIBLE)
            if (t != null) v.setTextViewText(id, t)
        }
    }

    private fun button(v: RemoteViews, text: String, intent: PendingIntent) {
        v.setViewVisibility(R.id.w_btn, View.VISIBLE)
        v.setTextViewText(R.id.w_btn, text)
        v.setOnClickPendingIntent(R.id.w_btn, intent)
    }

    private val texCache = HashMap<Int, Bitmap>()

    /** The halftone corner: dots in the feature's hue, growing toward the top right. */
    private fun texture(hue: Int): Bitmap = texCache.getOrPut(hue) {
        val w = 240; val h = 176; val st = 16f
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val reach = hypot(w.toFloat(), h.toFloat()) * 0.8f
        var y = st / 2
        while (y < h) {
            var x = st / 2
            while (x < w) {
                val d = hypot(w - x, y) / reach
                if (d < 1f) {
                    val k = 1f - d
                    p.color = hue and 0x00FFFFFF or (((0.08f + 0.42f * k) * 255).toInt() shl 24)
                    c.drawCircle(x, y, st * 0.36f * (0.25f + 0.75f * k), p)
                }
                x += st
            }
            y += st
        }
        b
    }

    private fun clockOf(min: Int) = "${min / 60}:${"%02d".format(min % 60)}"

    // ---- the widgets ----

    private suspend fun agendaToday(db: AppDb) = today().let { d ->
        agendaFor(d, db.events().all(), db.routine().all(), db.school().allLessons(), db.school().allSubjects(), db.school().allPeriods(), db.school().allHolidays())
    }

    private suspend fun routine(ctx: Context, db: AppDb, v: RemoteViews) {
        val now = nowMin()
        val d = today()
        val blocks = db.routine().all().filter { it.day == d.dayOfWeek.value }.sortedBy { it.start }
        val cur = blocks.firstOrNull { !it.untimed && now in it.start until it.end }
        val next = blocks.firstOrNull { !it.untimed && it.start > now }
        v.setViewVisibility(R.id.w_now, if (cur != null) View.VISIBLE else View.GONE)
        when {
            cur != null -> { value(v, clockOf(cur.end - now)); sub(v, cur.title) }
            next != null -> { value(v, fmtTime(next.start)); sub(v, next.title) }
            else -> { value(v, "--:--"); sub(v, ctx.getString(R.string.nothing_today)) }
        }
        list(v, blocks.filter { it.untimed || it.end > now }.filter { it != cur && it != next }.map { if (it.untimed) it.title else "${fmtTime(it.start)}  ${it.title}" })
    }

    private suspend fun calendar(ctx: Context, db: AppDb, v: RemoteViews) {
        val d = today()
        val events = db.events().all()
        val up = (0..13).flatMap { i ->
            val day = d.plusDays(i.toLong())
            com.cuda.routine.data.Events.on(day, events).sortedBy { it.start ?: -1 }.map { day to it }
        }
        val first = up.firstOrNull()
        if (first == null) { value(v, "--"); sub(v, ctx.getString(R.string.nothing_planned)); list(v, emptyList()); return }
        val (day, e) = first
        value(v, if (day == d) (e.start?.let { fmtTime(it) } ?: dayShort(day.dayOfWeek.value).uppercase()) else "${day.dayOfMonth}.${day.monthValue}.")
        sub(v, e.title)
        list(v, up.drop(1).map { (dd, ev) -> "${dayShort(dd.dayOfWeek.value)} ${dd.dayOfMonth}.  ${ev.start?.let { fmtTime(it) + "  " } ?: ""}${ev.title}" })
    }

    private suspend fun timetable(ctx: Context, db: AppDb, v: RemoteViews) {
        val now = nowMin()
        var d = today()
        val lessons = db.school().allLessons(); val holidays = db.school().allHolidays()
        val subjects = db.school().allSubjects().associateBy { it.id }
        val periods = db.school().allPeriods().associateBy { it.number }
        var on = School.lessonsOn(d, lessons, holidays).sortedBy { it.period }
        if (on.isEmpty() || on.all { (periods[it.period]?.end ?: 0) <= now }) {
            for (i in 1..7) { val n = d.plusDays(i.toLong()); val l = School.lessonsOn(n, lessons, holidays); if (l.isNotEmpty()) { d = n; on = l.sortedBy { it.period }; break } }
        }
        val isToday = d == today()
        val left = if (isToday) on.filter { (periods[it.period]?.end ?: 0) > now } else on
        val first = left.firstOrNull()
        if (first == null) { value(v, "--"); sub(v, ctx.getString(R.string.nothing_today)); list(v, emptyList()); return }
        val s = subjects[first.subjectId]
        val curr = isToday && periods[first.period]?.let { now >= it.start } == true
        v.setViewVisibility(R.id.w_now, if (curr) View.VISIBLE else View.GONE)
        value(v, (s?.short?.ifBlank { null } ?: s?.name?.take(3) ?: "?").uppercase())
        sub(v, listOfNotNull(if (isToday) null else dayShort(d.dayOfWeek.value), periods[first.period]?.let { fmtTime(it.start) }, s?.name, first.room.ifBlank { null }).joinToString("  "))
        list(v, left.drop(1).map { l -> "${l.period}  ${subjects[l.subjectId]?.name ?: "?"}${if (l.room.isNotBlank()) "  ${l.room}" else ""}" })
    }

    private suspend fun homework(ctx: Context, db: AppDb, v: RemoteViews) {
        val subj = db.school().allSubjects().associate { it.id to it.name }
        val open = db.school().allHomework().filter { !it.done }.sortedBy { it.due }
        val d = today().toEpochDay()
        value(v, "${open.size}")
        sub(v, if (open.isEmpty()) ctx.getString(R.string.no_homework) else ctx.getString(R.string.n_open, open.size))
        list(v, open.map { h -> "${dayShort(h.due.date().dayOfWeek.value)}  ${listOfNotNull(h.subjectId?.let { subj[it] }, h.title.ifBlank { null }).joinToString(": ")}${if (h.due < d) "  !" else ""}" })
    }

    private suspend fun exams(ctx: Context, db: AppDb, v: RemoteViews) {
        val subj = db.school().allSubjects().associate { it.id to it.name }
        val d = today().toEpochDay()
        val up = db.school().allExams().filter { it.date >= d }.sortedBy { it.date }
        val first = up.firstOrNull()
        if (first == null) { value(v, "--"); sub(v, ctx.getString(R.string.no_exams)); list(v, emptyList()); return }
        val n = daysUntil(first.date.date()).toInt()
        value(v, "$n", Hue.Exam.toArgb())
        sub(v, (first.subjectId?.let { subj[it] } ?: first.title) + "  " + ctx.resources.getQuantityString(R.plurals.in_days, n, n))
        list(v, up.drop(1).map { e -> "${daysUntil(e.date.date())}d  ${e.subjectId?.let { subj[it] } ?: e.title}" })
    }

    private suspend fun grades(ctx: Context, db: AppDb, v: RemoteViews) {
        val grades = db.school().allGrades()
        val per = db.school().allSubjects().mapNotNull { s -> School.average(grades.filter { it.subjectId == s.id })?.let { s to it } }
        val overall = if (per.isEmpty()) null else per.map { it.second }.average()
        value(v, overall?.let { "%.1f".format(java.util.Locale.ROOT, it) } ?: "-.-")
        sub(v, ctx.getString(R.string.average))
        list(v, per.sortedBy { it.first.name }.map { (s, a) -> "${fmtGrade(a)}  ${s.name}" })
    }

    private suspend fun todos(ctx: Context, db: AppDb, v: RemoteViews) {
        val d = today().toEpochDay()
        val open = db.todos().all().filter { !it.done }.sortedWith(compareBy({ it.due ?: Long.MAX_VALUE }, { -it.priority }))
        value(v, "${open.size}")
        sub(v, if (open.isEmpty()) ctx.getString(R.string.nothing_here) else ctx.getString(R.string.n_open, open.size))
        list(v, open.map { t -> (if (t.due != null && t.due < d) "!  " else "\u25CB  ") + t.title })
    }

    private suspend fun habits(ctx: Context, db: AppDb, v: RemoteViews) {
        val d = today()
        val due = db.habits().allHabits().filter { Days.has(it.days, d.dayOfWeek.value) }
        val done = db.habits().allLogs().filter { it.date == d.toEpochDay() }.map { it.habitId }.toSet()
        val n = due.count { it.id in done }
        value(v, "$n/${due.size}")
        sub(v, if (due.isEmpty()) ctx.getString(R.string.no_habits) else ctx.getString(R.string.habits_today))
        list(v, due.sortedBy { it.id in done }.map { (if (it.id in done) "●  " else "○  ") + it.name })
    }

    private suspend fun focus(ctx: Context, db: AppDb, v: RemoteViews) {
        val start = today().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val all = db.misc().allFocus()
        val todayMin = all.filter { it.start >= start }.sumOf { it.minutes }
        value(v, clockOf(todayMin))
        sub(v, ctx.getString(R.string.focus_today, fmtDuration(todayMin)))
        val week = (6 downTo 0).map { i ->
            val dd = today().minusDays(i.toLong())
            val s = dd.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            dd to all.filter { it.start in s until s + 86_400_000L }.sumOf { it.minutes }
        }
        list(v, week.filter { it.second > 0 }.reversed().drop(1).take(4).map { (dd, m) -> "${dayShort(dd.dayOfWeek.value)}  ${fmtDuration(m)}" })
    }

    private suspend fun timers(ctx: Context, db: AppDb, v: RemoteViews) {
        val now = System.currentTimeMillis()
        val running = db.misc().allTimers().filter { (it.endAt ?: 0) > now }.sortedBy { it.endAt }
        val first = running.firstOrNull()
        v.setViewVisibility(R.id.w_now, if (first != null) View.VISIBLE else View.GONE)
        if (first == null) { value(v, "--:--"); sub(v, ctx.getString(R.string.no_timers)); list(v, emptyList()); return }
        val left = ((first.endAt!! - now) / 60_000).toInt() + 1
        value(v, clockOf(left))
        sub(v, first.label.ifBlank { fmtTime(java.time.Instant.ofEpochMilli(first.endAt).atZone(java.time.ZoneId.systemDefault()).let { it.hour * 60 + it.minute }) })
        list(v, running.drop(1).map { t -> "${fmtDuration(((t.endAt!! - now) / 60_000).toInt() + 1)}  ${t.label}" })
    }

    private suspend fun sleep(ctx: Context, db: AppDb, v: RemoteViews) {
        if (Prefs.sleepStart > 0) {
            v.setViewVisibility(R.id.w_now, View.VISIBLE)
            value(v, clockOf(((System.currentTimeMillis() - Prefs.sleepStart) / 60_000).toInt()))
            sub(v, ctx.getString(R.string.sleeping_since, fmtTime(Prefs.sleepStart)))
            button(v, ctx.getString(R.string.woke_up), action(ctx, NowReceiver.WAKE))
        } else {
            v.setViewVisibility(R.id.w_now, View.GONE)
            val last = db.misc().allSleep().maxByOrNull { it.end }
            val min = last?.let { ((it.end - it.start) / 60_000).toInt() }
            value(v, min?.let { clockOf(it) } ?: "-:--")
            sub(v, min?.let { "${fmtDuration(it)} / ${fmtDuration(Prefs.sleepGoalMin)}" } ?: ctx.getString(R.string.no_sleep))
            button(v, ctx.getString(R.string.going_to_sleep), action(ctx, NowReceiver.SLEEP))
        }
        list(v, emptyList())
    }

    private suspend fun water(ctx: Context, db: AppDb, v: RemoteViews) {
        val log = db.track().day(today().toEpochDay())
        val n = log?.water ?: 0
        value(v, "$n/${Prefs.waterGoal}")
        sub(v, "●".repeat(n.coerceAtMost(Prefs.waterGoal)) + "○".repeat((Prefs.waterGoal - n).coerceAtLeast(0)))
        button(v, ctx.getString(R.string.w_add_water), action(ctx, NowReceiver.WATER))
        list(v, emptyList())
    }

    private fun screen(ctx: Context, v: RemoteViews) {
        if (!ScreenTime.permitted(ctx)) { value(v, "-:--"); sub(v, ctx.getString(R.string.screen_time)); list(v, emptyList()); return }
        val day = ScreenTime.day(ctx, today())
        val min = (day.totalMs / 60_000).toInt()
        val over = min > Prefs.screenGoalMin
        value(v, clockOf(min), if (over) com.cuda.routine.ui.C.Red.toArgb() else null)
        sub(v, "${fmtDuration(min)} / ${fmtDuration(Prefs.screenGoalMin)}")
        list(v, day.apps.sortedByDescending { it.ms }.take(5).map { "${ScreenTime.fmt(it.ms)}  ${it.label}" })
    }

    private fun blocker(ctx: Context, v: RemoteViews) {
        val on = Prefs.blocker && BlockerService.running
        value(v, ctx.getString(if (on) R.string.w_on else R.string.off).uppercase(), if (on) null else 0xFF666666.toInt())
        sub(v, ctx.getString(R.string.blocker_sub))
        list(v, emptyList())
    }

    private suspend fun score(ctx: Context, db: AppDb, v: RemoteViews) {
        val d = today(); val day = d.toEpochDay()
        val blocks = db.routine().all().filter { it.day == d.dayOfWeek.value }
        val done = db.track().allDone().filter { it.date == day }.map { it.blockId }.toSet()
        val due = db.habits().allHabits().filter { Days.has(it.days, d.dayOfWeek.value) }
        val logs = db.habits().allLogs().filter { it.date == day }.map { it.habitId }.toSet()
        val sleep = db.misc().allSleep().firstOrNull { it.end > System.currentTimeMillis() - 20 * 3600_000L }
        val steps = (db.track().day(day) ?: DayLog(day)).steps
        val screen = if (ScreenTime.permitted(ctx)) ScreenTime.day(ctx, d).totalMs else null
        val s = taktScore(
            blocks.count { it.id in done }, blocks.size, due.count { it.id in logs }, due.size,
            steps, Prefs.stepGoal, sleep?.let { ((it.end - it.start) / 60_000).toInt() }, Prefs.sleepGoalMin, screen, Prefs.screenGoalMin,
        )
        value(v, "${s.total}", Hue.Stats.toArgb())
        sub(v, ctx.getString(R.string.w_score))
        list(v, emptyList())
    }
}

class RoutineWidget : BaseWidget()
class CalendarWidget : BaseWidget()
class TimetableWidget : BaseWidget()
class HomeworkWidget : BaseWidget()
class ExamsWidget : BaseWidget()
class GradesWidget : BaseWidget()
class TodosWidget : BaseWidget()
class HabitsWidget : BaseWidget()
class FocusWidget : BaseWidget()
class TimersWidget : BaseWidget()
class SleepWidget : BaseWidget()
class WaterWidget : BaseWidget()
class ScreenWidget : BaseWidget()
class BlockerWidget : BaseWidget()
class ScoreWidget : BaseWidget()
