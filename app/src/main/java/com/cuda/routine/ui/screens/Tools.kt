package com.cuda.routine.ui.screens

import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.ClockTimer
import com.cuda.routine.data.Days
import com.cuda.routine.data.FocusSession
import com.cuda.routine.data.Habit
import com.cuda.routine.data.HabitLog
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.SleepLog
import com.cuda.routine.data.Todo
import com.cuda.routine.data.bestStreak
import com.cuda.routine.data.date
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtDuration
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.habitStreak
import com.cuda.routine.data.today
import com.cuda.routine.ui.Btn
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.Check
import com.cuda.routine.ui.ColorPicker
import com.cuda.routine.ui.DateField
import com.cuda.routine.ui.DayPicker
import com.cuda.routine.ui.Empty
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.Hx
import com.cuda.routine.ui.IconBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.Pill
import com.cuda.routine.ui.PillRow
import com.cuda.routine.ui.Sheet
import com.cuda.routine.ui.SheetActions
import com.cuda.routine.ui.SheetTitle
import com.cuda.routine.ui.Stat
import com.cuda.routine.ui.Stepper
import com.cuda.routine.ui.TimeField
import com.cuda.routine.ui.press
import com.cuda.routine.ui.rememberHaptic
import com.cuda.routine.ui.tag
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

// ---------- To-dos ----------

@Composable
fun TodosScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val todos by db().todos().flow().collectAsState(emptyList())
    var editing by remember { mutableStateOf<Todo?>(null) }
    var filter by remember { mutableIntStateOf(0) }
    var quick by remember { mutableStateOf("") }
    val t = today().toEpochDay()
    val shown = when (filter) {
        0 -> todos.filter { !it.done }
        1 -> todos.filter { !it.done && it.due != null && it.due <= t }
        2 -> todos.filter { !it.done && it.due != null && it.due in (t + 1)..(t + 7) }
        else -> todos.filter { it.done }
    }
    Page(
        stringResource(R.string.todos), onBack = back, accent = Hue.Todo,
        sub = stringResource(R.string.n_open, todos.count { !it.done }),
        actions = { if (filter == 3) IconBtn(Icons.Rounded.DeleteSweep, stringResource(R.string.clear_done)) { App.save(ctx) { todos().clearDone() } } },
        onAdd = { editing = Todo() },
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Field(quick, { quick = it }, stringResource(R.string.quick_add)) }
                Spacer(Modifier.width(8.dp))
                IconBtn(Icons.Rounded.PlayArrow, filled = quick.isNotBlank(), size = 52.dp) {
                    if (quick.isNotBlank()) { val title = quick.trim(); quick = ""; App.save(ctx) { todos().upsert(Todo(title = title)) } }
                }
            }
            Spacer(Modifier.height(14.dp))
            PillRow(
                listOf(stringResource(R.string.all), stringResource(R.string.today), stringResource(R.string.next_7_days), stringResource(R.string.done)),
                filter, { filter = it },
            )
            Spacer(Modifier.height(8.dp))
        }
        if (shown.isEmpty()) item { Empty(stringResource(R.string.nothing_here), icon = Icons.Rounded.Checklist, accent = com.cuda.routine.ui.Hue.Todo) }
        items(shown, key = { it.id }) { todo ->
            val sub = listOfNotNull(
                todo.due?.let { d -> if (d < t && !todo.done) stringResource(R.string.overdue) else fmtDate(d.date()) + (todo.dueTime?.let { " " + fmtTime(it) } ?: "") },
                if (todo.priority == 2) stringResource(R.string.high_priority) else null,
                todo.note.ifBlank { null },
            ).joinToString("  /  ")
            ListRow(
                todo.title, sub, strike = todo.done,
                lead = { Check(todo.done) { v -> App.save(ctx) { todos().upsert(todo.copy(done = v, doneAt = if (v) System.currentTimeMillis() else null)) } } },
                trail = {
                    com.cuda.routine.ui.AppIcons.get(todo.icon)?.let { Icon(it, null, tint = C.Dim) }
                    if (todo.priority == 2) Icon(Icons.Rounded.Flag, null, tint = C.Red)
                },
                onClick = { editing = todo },
            )
        }
    }
    editing?.let { init ->
        var e by remember(init) { mutableStateOf(init) }
        Sheet({ editing = null }) {
            SheetTitle(stringResource(if (init.id == 0L) R.string.new_todo else R.string.edit_todo))
            Field(e.title, { e = e.copy(title = it) }, stringResource(R.string.title))
            Field(e.note, { e = e.copy(note = it) }, stringResource(R.string.note), singleLine = false)
            DateField(stringResource(R.string.due_date), e.due, { e = e.copy(due = it) }, clearable = true)
            if (e.due != null) TimeField(stringResource(R.string.time), e.dueTime, { e = e.copy(dueTime = it) }, clearable = true)
            Label(stringResource(R.string.priority))
            PillRow(listOf(stringResource(R.string.low), stringResource(R.string.normal), stringResource(R.string.high)), e.priority, { e = e.copy(priority = it) })
            Label(stringResource(R.string.icon))
            com.cuda.routine.ui.IconPicker(e.icon) { e = e.copy(icon = it) }
            SheetActions(
                saveEnabled = e.title.isNotBlank(),
                onSave = { val v = e; App.save(ctx) { todos().upsert(v) }; editing = null },
                onDelete = if (init.id == 0L) null else ({ App.save(ctx) { todos().delete(init) }; editing = null }),
            )
        }
    }
}

// ---------- Habits ----------

@Composable
fun HabitsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val habits by db().habits().habits().collectAsState(emptyList())
    val logs by db().habits().logs().collectAsState(emptyList())
    var editing by remember { mutableStateOf<Habit?>(null) }
    val byHabit = logs.groupBy { it.habitId }.mapValues { e -> e.value.map { it.date }.toSet() }
    val days = (0..6).map { today().minusDays((6 - it).toLong()) }
    Page(accent = Hue.Habit, title = stringResource(R.string.habits), onBack = back, sub = stringResource(R.string.habits_sub), onAdd = { editing = Habit(color = habits.size % 8 + 1) }) {
        if (habits.isEmpty()) item { Empty(stringResource(R.string.no_habits), icon = Icons.Rounded.TrackChanges, accent = com.cuda.routine.ui.Hue.Habit) }
        items(habits, key = { it.id }) { h ->
            val set = byHabit[h.id] ?: emptySet()
            val streak = habitStreak(h, set)
            Card(Modifier.padding(bottom = 10.dp), onClick = { editing = h }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (h.icon.isNotBlank()) { com.cuda.routine.ui.IconChip(h.icon, tag(h.color)); Spacer(Modifier.width(12.dp)) }
                    Column(Modifier.weight(1f)) {
                        Text(h.name, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.streak_best, streak, bestStreak(h, set)), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                    }
                    com.cuda.routine.ui.DotText("$streak", dot = 4.dp, color = if (streak >= 7) C.Red else C.Text)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    days.forEach { d ->
                        val done = d.toEpochDay() in set
                        val scheduled = Days.has(h.days, d.dayOfWeek.value)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(dayShort(d.dayOfWeek.value).take(2), fontSize = 11.sp, color = C.Faint)
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (done) tag(h.color) else if (scheduled) C.Surface2 else C.Bg)
                                    .press(haptic = Hx.CONFIRM) {
                                        App.save(ctx) { val l = HabitLog(h.id, d.toEpochDay()); if (done) habits().unlog(l) else habits().log(l) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) { Text("${d.dayOfMonth}", fontSize = 12.sp, color = if (done) C.Bg else C.Dim) }
                        }
                    }
                }
            }
        }
    }
    editing?.let { init ->
        var h by remember(init) { mutableStateOf(init) }
        Sheet({ editing = null }) {
            SheetTitle(stringResource(if (init.id == 0L) R.string.new_habit else R.string.edit_habit))
            Field(h.name, { h = h.copy(name = it) }, stringResource(R.string.name))
            Label(stringResource(R.string.days))
            DayPicker(h.days) { h = h.copy(days = it) }
            Label(stringResource(R.string.color))
            ColorPicker(h.color) { h = h.copy(color = it) }
            Label(stringResource(R.string.icon))
            com.cuda.routine.ui.IconPicker(h.icon) { h = h.copy(icon = it) }
            SheetActions(
                saveEnabled = h.name.isNotBlank() && h.days != 0,
                onSave = { val v = h; App.save(ctx) { habits().upsert(v) }; editing = null },
                onDelete = if (init.id == 0L) null else ({ App.save(ctx) { habits().deleteLogsOf(init.id); habits().delete(init) }; editing = null }),
            )
        }
    }
}

// ---------- Focus / Pomodoro ----------

@Composable
private fun Ring(progress: Float, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val p by animateFloatAsState(progress, tween(600), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(260.dp)) {
            val w = 6.dp.toPx()
            drawArc(C.Line, 0f, 360f, false, style = Stroke(w))
            drawArc(C.Text, -90f, 360f * p, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

fun fmtClock(ms: Long, showMs: Boolean = false): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
    val base = if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    return if (showMs) base + ".%02d".format((ms % 1000) / 10) else base
}

@Composable
fun FocusScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val sessions by db().misc().focus().collectAsState(emptyList())
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    val phaseMin = when (Prefs.focusPhase) { 0 -> Prefs.focusMin; 1 -> Prefs.shortBreakMin; else -> Prefs.longBreakMin }
    val running = Prefs.focusEndAt > 0
    val left = if (running) Prefs.focusEndAt - now else if (Prefs.focusPausedLeft > 0) Prefs.focusPausedLeft else phaseMin * 60_000L
    val haptic = rememberHaptic()

    fun advance(completed: Boolean) {
        if (completed && Prefs.focusPhase == 0) {
            val mins = Prefs.focusMin
            App.save(ctx) { misc().insertFocus(FocusSession(start = System.currentTimeMillis() - mins * 60_000L, minutes = mins)) }
            Prefs.focusRound = Prefs.focusRound + 1
        }
        Prefs.focusPhase = if (Prefs.focusPhase == 0) (if (Prefs.focusRound % 4 == 0 && Prefs.focusRound > 0) 2 else 1) else 0
        Prefs.focusEndAt = 0; Prefs.focusPausedLeft = 0
        FocusTimer.cancel(ctx)
    }
    LaunchedEffect(running, left <= 0) { if (running && left <= 0) { haptic(Hx.LONG); advance(true) } }

    val todayMin = sessions.filter { Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).toLocalDate() == today() }.sumOf { it.minutes }

    Page(accent = Hue.Focus, title = stringResource(R.string.focus), onBack = back, sub = stringResource(R.string.focus_today, fmtDuration(todayMin))) {
        item {
            PillRow(
                listOf(stringResource(R.string.focus), stringResource(R.string.short_break), stringResource(R.string.long_break)),
                Prefs.focusPhase, { if (!running) { Prefs.focusPhase = it; Prefs.focusPausedLeft = 0 } },
            )
            Spacer(Modifier.height(24.dp))
            Ring(1f - left.toFloat() / (phaseMin * 60_000L), Modifier.fillMaxWidth()) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(fmtClock(left), style = MaterialTheme.typography.displayLarge)
                    Text(stringResource(R.string.round_n, Prefs.focusRound % 4 + 1), color = C.Dim)
                }
            }
            Spacer(Modifier.height(28.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.Rounded.Refresh, stringResource(R.string.reset), size = 56.dp) {
                    Prefs.focusEndAt = 0; Prefs.focusPausedLeft = 0; FocusTimer.cancel(ctx)
                }
                IconBtn(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, filled = true, size = 80.dp) {
                    if (running) { Prefs.focusPausedLeft = Prefs.focusEndAt - System.currentTimeMillis(); Prefs.focusEndAt = 0; FocusTimer.cancel(ctx) }
                    else { Prefs.focusEndAt = System.currentTimeMillis() + left; Prefs.focusPausedLeft = 0; FocusTimer.schedule(ctx, Prefs.focusEndAt) }
                }
                IconBtn(Icons.Rounded.SkipNext, stringResource(R.string.skip), size = 56.dp) { advance(false) }
            }
            Spacer(Modifier.height(28.dp))
            Card {
                Stepper(stringResource(R.string.focus), Prefs.focusMin, 5..120, 5, { "${it}m" }) { Prefs.focusMin = it }
                Stepper(stringResource(R.string.short_break), Prefs.shortBreakMin, 1..30, 1, { "${it}m" }) { Prefs.shortBreakMin = it }
                Stepper(stringResource(R.string.long_break), Prefs.longBreakMin, 5..60, 5, { "${it}m" }) { Prefs.longBreakMin = it }
            }
        }
    }
}

/** Uses the timer path so the end of a focus block rings even with the app closed. */
object FocusTimer {
    private const val ID = 999_000L
    fun schedule(ctx: android.content.Context, at: Long) {
        App.save(ctx) {
            misc().upsertTimer(ClockTimer(id = ID, label = ctx.getString(R.string.focus_done), durationSec = 0, endAt = at))
        }
    }
    fun cancel(ctx: android.content.Context) {
        AlarmScheduler.cancelTimer(ctx, ID)
        App.save(ctx) { misc().timer(ID)?.let { misc().deleteTimer(it) } }
    }
}

// ---------- Clock: stopwatch + timers ----------

@Composable
fun ClockScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val timers by db().misc().timers().collectAsState(emptyList())
    var tab by remember { mutableIntStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(33) } }
    var newMin by remember { mutableIntStateOf(5) }

    Page(accent = Hue.Clock, title = stringResource(R.string.clock), onBack = back) {
        item {
            PillRow(listOf(stringResource(R.string.stopwatch), stringResource(R.string.timers)), tab, { tab = it })
            Spacer(Modifier.height(24.dp))
        }
        if (tab == 0) {
            val running = Prefs.swStart > 0
            val elapsed = Prefs.swAccum + if (running) now - Prefs.swStart else 0
            val laps = Prefs.swLaps.split(',').mapNotNull { it.toLongOrNull() }
            item {
                Text(fmtClock(elapsed, true), style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (running) GhostBtn(stringResource(R.string.lap), Modifier.weight(1f)) { Prefs.swLaps = (listOf(elapsed) + laps).joinToString(",") }
                    else GhostBtn(stringResource(R.string.reset), Modifier.weight(1f)) { Prefs.swAccum = 0; Prefs.swStart = 0; Prefs.swLaps = "" }
                    Btn(stringResource(if (running) R.string.pause else R.string.start), Modifier.weight(1f)) {
                        if (running) { Prefs.swAccum = elapsed; Prefs.swStart = 0 } else Prefs.swStart = System.currentTimeMillis()
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            items(laps.size) { i ->
                val lap = laps[i] - (laps.getOrNull(i + 1) ?: 0)
                ListRow(stringResource(R.string.lap_n, laps.size - i), fmtClock(lap, true), trail = { Text(fmtClock(laps[i], true), color = C.Dim) })
            }
        } else {
            item {
                Card(Modifier.padding(bottom = 16.dp)) {
                    Stepper(stringResource(R.string.new_timer), newMin, 1..240, 1, { "${it}m" }) { newMin = it }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 5, 10, 15, 25).forEach { m -> Pill("${m}m", newMin == m) { newMin = m } }
                    }
                    Spacer(Modifier.height(12.dp))
                    Btn(stringResource(R.string.start), Modifier.fillMaxWidth()) {
                        val m = newMin
                        App.save(ctx) { misc().upsertTimer(ClockTimer(label = "${m} min", durationSec = m * 60, endAt = System.currentTimeMillis() + m * 60_000L)) }
                    }
                }
            }
            val list = timers.filter { it.id != 999_000L }
            if (list.isEmpty()) item { Empty(stringResource(R.string.no_timers), icon = Icons.Rounded.Timer, accent = com.cuda.routine.ui.Hue.Clock) }
            items(list, key = { it.id }) { t ->
                val left = t.endAt?.let { it - now } ?: t.pausedLeft ?: (t.durationSec * 1000L)
                Card(Modifier.padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(fmtClock(left), style = MaterialTheme.typography.displayMedium, color = if (t.endAt != null) C.Text else C.Dim)
                            Text(t.label, color = C.Dim)
                        }
                        IconBtn(if (t.endAt != null) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, filled = true) {
                            App.save(ctx) {
                                if (t.endAt != null) misc().upsertTimer(t.copy(endAt = null, pausedLeft = (t.endAt - System.currentTimeMillis()).coerceAtLeast(0)))
                                else misc().upsertTimer(t.copy(endAt = System.currentTimeMillis() + left.coerceAtLeast(1000), pausedLeft = null))
                            }
                            if (t.endAt != null) AlarmScheduler.cancelTimer(ctx, t.id)
                        }
                        Spacer(Modifier.width(8.dp))
                        IconBtn(Icons.Rounded.Stop) {
                            AlarmScheduler.cancelTimer(ctx, t.id)
                            App.save(ctx) { misc().deleteTimer(t) }
                        }
                    }
                    val p = 1f - left.toFloat() / (t.durationSec * 1000f).coerceAtLeast(1f)
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(C.Line)) {
                        Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).height(4.dp).background(C.Text))
                    }
                }
            }
        }
    }
}

// ---------- Sleep ----------

@Composable
fun BarChart(values: List<Float>, labels: List<String>, goal: Float? = null, modifier: Modifier = Modifier) {
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(goal ?: 0f).coerceAtLeast(1f)
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = slot * 0.56f
            values.forEachIndexed { i, v ->
                val h = size.height * (v / max)
                drawRoundRect(
                    if (v > 0) C.Text else C.Line, Offset(i * slot + (slot - bw) / 2, size.height - h.coerceAtLeast(4f)),
                    Size(bw, h.coerceAtLeast(4f)), CornerRadius(6.dp.toPx()),
                )
            }
            goal?.let {
                val y = size.height - size.height * (it / max)
                drawLine(C.Dim, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            labels.forEach { Text(it, Modifier.weight(1f), color = C.Faint, fontSize = 11.sp, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun SleepScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val sleep by db().misc().sleep().collectAsState(emptyList())
    var adding by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val days = (0..6).map { today().minusDays((6 - it).toLong()) }
    val perDay = days.map { d -> sleep.filter { Instant.ofEpochMilli(it.end).atZone(zone).toLocalDate() == d }.sumOf { (it.end - it.start) / 60_000 }.toFloat() / 60f }
    val recorded = perDay.filter { it > 0 }
    val avg = if (recorded.isEmpty()) 0f else recorded.average().toFloat()
    val goal = Prefs.sleepGoalMin / 60f

    Page(accent = Hue.Sleep, title = stringResource(R.string.sleep), onBack = back, onAdd = { adding = true }) {
        item {
            Card(Modifier.padding(bottom = 14.dp)) {
                Row {
                    Stat(if (avg > 0) "%.1fh".format(avg) else "-", stringResource(R.string.avg_7_days), Modifier.weight(1f))
                    Stat("${recorded.count { it >= goal }}/7", stringResource(R.string.goal_reached), Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
                BarChart(perDay, days.map { dayShort(it.dayOfWeek.value).take(2) }, goal)
            }
            if (Prefs.sleepStart > 0) {
                Card(Modifier.padding(bottom = 14.dp)) {
                    Text(stringResource(R.string.sleeping_since, fmtTime(Prefs.sleepStart)), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Btn(stringResource(R.string.im_awake), Modifier.weight(1f)) {
                            val s = Prefs.sleepStart
                            Prefs.sleepStart = 0
                            App.save(ctx) { misc().upsertSleep(SleepLog(start = s, end = System.currentTimeMillis())) }
                        }
                        GhostBtn(stringResource(R.string.cancel)) { Prefs.sleepStart = 0 }
                    }
                }
            } else {
                Btn(stringResource(R.string.going_to_sleep), Modifier.fillMaxWidth().padding(bottom = 14.dp), color = Hue.Sleep) { Prefs.sleepStart = System.currentTimeMillis() }
            }
            Card(Modifier.padding(bottom = 14.dp)) {
                Stepper(stringResource(R.string.sleep_goal), Prefs.sleepGoalMin, 300..720, 30, { fmtDuration(it) }) { Prefs.sleepGoalMin = it }
                com.cuda.routine.ui.SettingRow(stringResource(R.string.bedtime_reminder), stringResource(R.string.bedtime_reminder_sub), Prefs.bedtime) {
                    Prefs.bedtime = it; App.save(ctx) {}
                }
                if (Prefs.bedtime) {
                    TimeField(stringResource(R.string.bedtime), Prefs.bedtimeAt, { it?.let { v -> Prefs.bedtimeAt = v; App.save(ctx) {} } })
                    Stepper(stringResource(R.string.remind_before), Prefs.bedtimeBefore, 0..120, 15, { ctx.getString(R.string.n_min, it) }) { Prefs.bedtimeBefore = it; App.save(ctx) {} }
                }
            }
            Label(stringResource(R.string.history), Modifier.padding(top = 8.dp))
        }
        if (sleep.isEmpty()) item { Empty(stringResource(R.string.no_sleep), icon = Icons.Rounded.Bedtime, accent = com.cuda.routine.ui.Hue.Sleep) }
        items(sleep.take(30), key = { it.id }) { s ->
            val d = Instant.ofEpochMilli(s.end).atZone(zone).toLocalDate()
            ListRow(
                fmtDuration(((s.end - s.start) / 60_000).toInt()), "${fmtDate(d)}  /  ${fmtTime(s.start)} - ${fmtTime(s.end)}",
                trail = { IconBtn(Icons.Rounded.DeleteSweep, size = 36.dp) { App.save(ctx) { misc().deleteSleep(s) } } },
            )
        }
    }
    if (adding) {
        var date by remember { mutableStateOf(today().toEpochDay()) }
        var bed by remember { mutableIntStateOf(23 * 60) }
        var wake by remember { mutableIntStateOf(7 * 60) }
        Sheet({ adding = false }) {
            SheetTitle(stringResource(R.string.add_sleep))
            DateField(stringResource(R.string.woke_up_on), date, { it?.let { v -> date = v } })
            TimeField(stringResource(R.string.went_to_bed), bed, { it?.let { v -> bed = v } })
            TimeField(stringResource(R.string.woke_up), wake, { it?.let { v -> wake = v } })
            SheetActions(onSave = {
                val wakeDay = date.date()
                val bedDay = if (bed > wake) wakeDay.minusDays(1) else wakeDay
                val start = bedDay.atStartOfDay(zone).plusMinutes(bed.toLong()).toInstant().toEpochMilli()
                val end = wakeDay.atStartOfDay(zone).plusMinutes(wake.toLong()).toInstant().toEpochMilli()
                App.save(ctx) { misc().upsertSleep(SleepLog(start = start, end = end)) }
                adding = false
            })
        }
    }
}
