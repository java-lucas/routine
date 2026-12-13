package com.cuda.routine.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

fun today(): LocalDate = LocalDate.now()
fun nowMin(): Int = LocalDateTime.now().let { it.hour * 60 + it.minute }

fun fmtTime(min: Int, use24h: Boolean = Prefs.use24h): String {
    val h = (min / 60) % 24
    val m = min % 60
    return if (use24h) "%02d:%02d".format(h, m)
    else "%d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")
}

fun fmtTime(millis: Long): String {
    val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
    return fmtTime(t.hour * 60 + t.minute)
}

fun fmtDuration(min: Int): String = if (min >= 60) "${min / 60}h ${"%02d".format(min % 60)}m" else "${min}m"

fun dayShort(dow: Int, locale: Locale = Locale.getDefault()): String =
    DayOfWeek.of(dow).getDisplayName(TextStyle.SHORT, locale).trimEnd('.')

fun dayLong(dow: Int, locale: Locale = Locale.getDefault()): String =
    DayOfWeek.of(dow).getDisplayName(TextStyle.FULL, locale)

fun monthLong(m: Int, locale: Locale = Locale.getDefault()): String =
    java.time.Month.of(m).getDisplayName(TextStyle.FULL_STANDALONE, locale)

fun fmtDate(d: LocalDate, locale: Locale = Locale.getDefault()): String =
    "${dayShort(d.dayOfWeek.value, locale)}, ${d.dayOfMonth}. ${java.time.Month.of(d.monthValue).getDisplayName(TextStyle.SHORT, locale).trimEnd('.')}"

fun LocalDate.epoch() = toEpochDay()
fun Long.date(): LocalDate = LocalDate.ofEpochDay(this)
fun daysUntil(d: LocalDate) = ChronoUnit.DAYS.between(today(), d)
fun mondayOf(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

object School {
    /** 1 = A, 2 = B, 0 if A/B weeks are off. */
    fun weekType(d: LocalDate): Int {
        if (!Prefs.abWeeks) return 0
        val ref = mondayOf(Prefs.abRef.date())
        val weeks = ChronoUnit.WEEKS.between(ref, mondayOf(d))
        return if (Math.floorMod(weeks, 2L) == 0L) 1 else 2
    }

    fun holidayOn(d: LocalDate, holidays: List<Holiday>): Holiday? =
        holidays.firstOrNull { d.toEpochDay() in it.start..it.end }

    fun lessonsOn(d: LocalDate, lessons: List<Lesson>, holidays: List<Holiday>): List<Lesson> {
        if (holidayOn(d, holidays) != null) return emptyList()
        val wt = weekType(d)
        return lessons.filter { it.day == d.dayOfWeek.value && (it.week == 0 || wt == 0 || it.week == wt) }
            .sortedBy { it.period }
    }

    fun average(grades: List<Grade>): Double? {
        val w = grades.sumOf { it.weight }
        return if (w <= 0) null else grades.sumOf { it.value * it.weight } / w
    }
}

object Events {
    fun occursOn(e: Event, d: LocalDate): Boolean {
        val start = e.date.date()
        if (d.isBefore(start)) return false
        return when (e.repeat) {
            0 -> d == start
            1 -> true
            2 -> d.dayOfWeek == start.dayOfWeek
            3 -> d.dayOfMonth == start.dayOfMonth
            4 -> d.dayOfMonth == start.dayOfMonth && d.month == start.month
            else -> false
        }
    }

    fun on(d: LocalDate, events: List<Event>): List<Event> =
        events.filter { occursOn(it, d) }.sortedWith(compareBy({ it.start ?: -1 }, { it.title }))
}

/** One thing happening on a given day, used by agenda views. */
data class AgendaItem(
    val kind: Kind,
    val title: String,
    val sub: String,
    val start: Int?,
    val end: Int?,
    val color: Int,
    val id: Long,
    val icon: String = "",
    val placeId: Long? = null,
) {
    enum class Kind { EVENT, ROUTINE, LESSON }
}

fun agendaFor(
    d: LocalDate,
    events: List<Event>,
    routine: List<RoutineBlock>,
    lessons: List<Lesson>,
    subjects: List<Subject>,
    periods: List<PeriodTime>,
    holidays: List<Holiday>,
): List<AgendaItem> {
    val out = mutableListOf<AgendaItem>()
    Events.on(d, events).forEach {
        out += AgendaItem(AgendaItem.Kind.EVENT, it.title, it.location, it.start, it.end, it.color, it.id, it.icon)
    }
    routine.filter { it.day == d.dayOfWeek.value }.forEach {
        out += AgendaItem(
            AgendaItem.Kind.ROUTINE, it.title, it.note, if (it.untimed) null else it.start, if (it.untimed) null else it.end,
            it.color, it.id, it.icon, it.placeId,
        )
    }
    val subj = subjects.associateBy { it.id }
    val per = periods.associateBy { it.number }
    School.lessonsOn(d, lessons, holidays).forEach { l ->
        val s = subj[l.subjectId] ?: return@forEach
        val p = per[l.period]
        out += AgendaItem(
            AgendaItem.Kind.LESSON, s.name, listOf(l.room.ifBlank { s.room }, s.teacher).filter { it.isNotBlank() }.joinToString(" / "),
            p?.start, p?.end, s.color, l.id,
        )
    }
    return out.sortedWith(compareBy({ it.start ?: -1 }, { it.title }))
}

/** Streak of consecutive scheduled days (ending today or yesterday) that were logged. */
fun habitStreak(h: Habit, logs: Set<Long>): Int {
    var d = today()
    if (!logs.contains(d.toEpochDay())) d = d.minusDays(1)
    var n = 0
    var guard = 0
    while (guard++ < 2000) {
        if (Days.has(h.days, d.dayOfWeek.value)) {
            if (logs.contains(d.toEpochDay())) n++ else break
        }
        d = d.minusDays(1)
        if (d.toEpochDay() < h.created / 86_400_000L - 1) break
    }
    return n
}

fun bestStreak(h: Habit, logs: Set<Long>): Int {
    if (logs.isEmpty()) return 0
    var best = 0
    var cur = 0
    var d = logs.min().date()
    val end = today()
    while (!d.isAfter(end)) {
        if (Days.has(h.days, d.dayOfWeek.value)) {
            if (logs.contains(d.toEpochDay())) { cur++; best = maxOf(best, cur) } else if (d != end) cur = 0
        }
        d = d.plusDays(1)
    }
    return best
}

/** Muted colour palette used for tags. Index 0 is white. */
val TagColors = longArrayOf(
    0xFFFFFFFF, 0xFFFF6B6B, 0xFFFFA94D, 0xFFFFD43B, 0xFF69DB7C, 0xFF4DABF7, 0xFF9775FA, 0xFFF783AC, 0xFF868E96,
)


/**
 * The day's "Takt" score, 0..100: how much of your routine you ticked off, your habits, steps,
 * last night's sleep and staying under your screen time goal. Parts you don't use are left out.
 */
data class Score(val total: Int, val parts: List<Pair<String, Float>>)

fun taktScore(
    routineDone: Int, routineAll: Int, habitsDone: Int, habitsAll: Int,
    steps: Int, stepGoal: Int, sleepMin: Int?, sleepGoal: Int, screenMs: Long?, screenGoalMin: Int,
): Score {
    val parts = mutableListOf<Pair<String, Float>>()
    if (routineAll > 0) parts += "routine" to routineDone.toFloat() / routineAll
    if (habitsAll > 0) parts += "habits" to habitsDone.toFloat() / habitsAll
    if (steps > 0) parts += "steps" to (steps.toFloat() / stepGoal.coerceAtLeast(1)).coerceAtMost(1f)
    if (sleepMin != null) parts += "sleep" to (sleepMin.toFloat() / sleepGoal.coerceAtLeast(1)).coerceAtMost(1f)
    if (screenMs != null) parts += "screen" to (1f - ((screenMs / 60_000f) - screenGoalMin).coerceAtLeast(0f) / screenGoalMin.coerceAtLeast(1)).coerceIn(0f, 1f)
    val total = if (parts.isEmpty()) 0 else (parts.sumOf { it.second.toDouble() } / parts.size * 100).toInt()
    return Score(total, parts)
}
