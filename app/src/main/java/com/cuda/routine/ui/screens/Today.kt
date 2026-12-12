package com.cuda.routine.ui.screens

import android.content.Context
import android.os.PowerManager
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.AgendaItem
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Days
import com.cuda.routine.data.HabitLog
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.School
import com.cuda.routine.data.agendaFor
import com.cuda.routine.data.date
import com.cuda.routine.data.daysUntil
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtDuration
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.nowMin
import com.cuda.routine.data.today
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.Check
import com.cuda.routine.ui.Dot
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.IconBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Nav
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Pill
import com.cuda.routine.ui.press
import com.cuda.routine.ui.tag
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.ZonedDateTime

@Composable
fun db(): AppDb = AppDb.get(LocalContext.current.applicationContext)

/** Ticks once a minute so time-based UI stays current. */
@Composable
fun minuteTick(): Int {
    var t by remember { mutableIntStateOf(nowMin()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); t = nowMin() } }
    return t
}

fun alarmsHealthy(ctx: Context): Boolean {
    val pm = ctx.getSystemService(PowerManager::class.java)
    return AlarmScheduler.canExact(ctx) && NotificationManagerCompat.from(ctx).areNotificationsEnabled() &&
        pm.isIgnoringBatteryOptimizations(ctx.packageName)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodayScreen(nav: Nav) {
    val ctx = LocalContext.current
    val db = db()
    val now = minuteTick()
    val d = today()
    val events by db.events().flow().collectAsState(emptyList())
    val routine by db.routine().flow().collectAsState(emptyList())
    val lessons by db.school().lessons().collectAsState(emptyList())
    val subjects by db.school().subjects().collectAsState(emptyList())
    val periods by db.school().periods().collectAsState(emptyList())
    val holidays by db.school().holidays().collectAsState(emptyList())
    val todos by db.todos().flow().collectAsState(emptyList())
    val homework by db.school().homework().collectAsState(emptyList())
    val exams by db.school().exams().collectAsState(emptyList())
    val habits by db.habits().habits().collectAsState(emptyList())
    val logs by db.habits().logs().collectAsState(emptyList())
    val alarms by db.alarms().flow().collectAsState(emptyList())

    val next = remember(alarms, holidays, now) {
        alarms.filter { it.enabled }.mapNotNull { a -> AlarmScheduler.nextTrigger(a, holidays)?.let { a to it } }.minByOrNull { it.second }
    }
    val agenda = remember(events, routine, lessons, subjects, periods, holidays, d) { agendaFor(d, events, routine, lessons, subjects, periods, holidays) }
    val healthy by produceState(true, now) { value = alarmsHealthy(ctx) }
    val subjName = subjects.associate { it.id to it.name }

    val greet = when (now / 60) {
        in 5..10 -> R.string.good_morning
        in 11..17 -> R.string.good_afternoon
        in 18..22 -> R.string.good_evening
        else -> R.string.good_night
    }
    val title = stringResource(greet) + if (Prefs.name.isNotBlank()) ", ${Prefs.name}" else ""

    Page(
        title = title,
        sub = fmtDate(d),
        actions = {
            IconBtn(Icons.Rounded.Search, stringResource(R.string.search)) { nav.go("search") }
            IconBtn(Icons.Rounded.Apps, stringResource(R.string.more)) { nav.go("more") }
        },
    ) {
        if (!healthy) item {
            Card(Modifier.padding(bottom = 12.dp), onClick = { nav.go("settings") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = C.Text)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.fix_alarms_title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.fix_alarms_text), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // Next alarm
        item {
            Card(Modifier.padding(bottom = 12.dp), onClick = { nav.tab("alarms") }) {
                Label(stringResource(R.string.next_alarm))
                Spacer(Modifier.height(6.dp))
                if (next == null) Text(stringResource(R.string.no_alarms_set), style = MaterialTheme.typography.headlineSmall, color = C.Dim)
                else {
                    val (a, t) = next
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(fmtTime(t.hour * 60 + t.minute), style = MaterialTheme.typography.displayMedium)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            stringResource(R.string.in_time, fmtDuration(Duration.between(ZonedDateTime.now(), t).toMinutes().toInt().coerceAtLeast(0) + 1)),
                            color = C.Dim, modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    if (a.label.isNotBlank()) Text(a.label, color = C.Dim)
                }
            }
        }

        // Holiday
        val hol = School.holidayOn(d, holidays)
        val nextHol = holidays.filter { it.start > d.toEpochDay() }.minByOrNull { it.start }
        if (hol != null || nextHol != null) item {
            Card(Modifier.padding(bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.BeachAccess, null, tint = C.Text)
                    Spacer(Modifier.width(12.dp))
                    if (hol != null) Text(stringResource(R.string.holiday_today, hol.name), style = MaterialTheme.typography.titleMedium)
                    else nextHol?.let {
                        val n = daysUntil(it.start.date()).toInt()
                        Text(it.name + "  " + pluralStringResource(R.plurals.in_days, n, n), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        // Now / next
        val current = agenda.firstOrNull { it.start != null && it.end != null && now in it.start until it.end }
        val upcoming = agenda.firstOrNull { it.start != null && it.start > now }
        if (current != null || upcoming != null) item {
            Card(Modifier.padding(bottom = 12.dp).animateContentSize()) {
                if (current != null) {
                    Label(stringResource(R.string.now_label))
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Dot(tag(current.color)); Spacer(Modifier.width(10.dp))
                        Text(current.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.min_left, current.end!! - now), color = C.Dim)
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { (now - current.start!!).toFloat() / (current.end!! - current.start!!).coerceAtLeast(1) },
                        color = C.Text, trackColor = C.Line, gapSize = 0.dp, drawStopIndicator = {}, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    )
                    if (upcoming != null) Spacer(Modifier.height(16.dp))
                }
                if (upcoming != null) {
                    Label(stringResource(R.string.up_next))
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(fmtTime(upcoming.start!!), style = MaterialTheme.typography.titleMedium, color = C.Dim, modifier = Modifier.width(64.dp))
                        Text(upcoming.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (upcoming.sub.isNotBlank()) Text(upcoming.sub, color = C.Dim, maxLines = 1)
                    }
                }
            }
        }

        // Agenda
        item { Label(stringResource(R.string.today_agenda), Modifier.padding(top = 12.dp, bottom = 4.dp)) }
        if (agenda.isEmpty()) item { Text(stringResource(R.string.nothing_today), color = C.Faint, modifier = Modifier.padding(vertical = 12.dp)) }
        items(agenda, key = { "${it.kind}${it.id}" }) { AgendaRow(it, now) }

        // Habits
        if (habits.isNotEmpty()) {
            val todayLogs = logs.filter { it.date == d.toEpochDay() }.map { it.habitId }.toSet()
            val due = habits.filter { Days.has(it.days, d.dayOfWeek.value) }
            if (due.isNotEmpty()) {
                item { Label(stringResource(R.string.habits_today), Modifier.padding(top = 20.dp, bottom = 10.dp)) }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        due.forEach { h ->
                            val done = h.id in todayLogs
                            Pill(h.name, done) {
                                App.save(ctx) { val l = HabitLog(h.id, d.toEpochDay()); if (done) habits().unlog(l) else habits().log(l) }
                            }
                        }
                    }
                }
            }
        }

        // Due to-dos and homework
        val dueTodos = todos.filter { !it.done && it.due != null && it.due <= d.toEpochDay() }
        val dueHw = homework.filter { !it.done && it.due <= d.plusDays(1).toEpochDay() }
        if (dueTodos.isNotEmpty() || dueHw.isNotEmpty()) {
            item { Label(stringResource(R.string.due), Modifier.padding(top = 20.dp, bottom = 4.dp)) }
            items(dueTodos, key = { "t${it.id}" }) { t ->
                ListRow(
                    t.title,
                    if (t.due!! < d.toEpochDay()) stringResource(R.string.overdue) else t.dueTime?.let { fmtTime(it) } ?: stringResource(R.string.today),
                    lead = { Check(false) { App.save(ctx) { todos().upsert(t.copy(done = true, doneAt = System.currentTimeMillis())) } } },
                )
            }
            items(dueHw, key = { "h${it.id}" }) { h ->
                ListRow(
                    listOfNotNull(h.subjectId?.let { subjName[it] }, h.title).joinToString(": "),
                    if (h.due < d.toEpochDay()) stringResource(R.string.overdue) else if (h.due == d.toEpochDay()) stringResource(R.string.today) else stringResource(R.string.tomorrow),
                    lead = { Check(false) { App.save(ctx) { school().upsertHomework(h.copy(done = true, doneAt = System.currentTimeMillis())) } } },
                )
            }
        }

        // Exams
        val upcomingExams = exams.filter { it.date >= d.toEpochDay() }.take(3)
        if (upcomingExams.isNotEmpty()) {
            item { Label(stringResource(R.string.exams), Modifier.padding(top = 20.dp, bottom = 10.dp)) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    upcomingExams.forEach { e ->
                        val n = daysUntil(e.date.date()).toInt()
                        Card(Modifier.weight(1f), pad = 14.dp, onClick = { nav.tab("school"); nav.go("exams") }) {
                            Text("$n", style = MaterialTheme.typography.displayMedium)
                            Text(pluralStringResource(R.plurals.days, n), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(e.subjectId?.let { subjName[it] } ?: e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Sleep
        if (Prefs.sleepStart > 0 || now >= 20 * 60 || now < 3 * 60) item {
            Spacer(Modifier.height(20.dp))
            if (Prefs.sleepStart > 0) {
                Card {
                    Text(stringResource(R.string.sleeping_since, fmtTime(Prefs.sleepStart)), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    GhostBtn(stringResource(R.string.cancel_sleep)) { Prefs.sleepStart = 0 }
                }
            } else {
                GhostBtn(stringResource(R.string.going_to_sleep), Modifier.fillMaxWidth(), icon = Icons.Rounded.Bedtime) { Prefs.sleepStart = System.currentTimeMillis() }
            }
        }
    }
}

@Composable
fun AgendaRow(it: AgendaItem, now: Int) {
    val past = it.end != null && it.end <= now
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(64.dp)) {
            Text(it.start?.let { fmtTime(it) } ?: stringResource(R.string.all_day), style = MaterialTheme.typography.titleMedium, color = if (past) C.Faint else C.Text)
            if (it.end != null) Text(fmtTime(it.end), style = MaterialTheme.typography.bodyMedium, color = C.Faint)
        }
        Box(Modifier.width(3.dp).height(40.dp).clip(RoundedCornerShape(2.dp)).background(if (past) C.Line2 else tag(it.color)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(it.title, style = MaterialTheme.typography.titleMedium, color = if (past) C.Faint else C.Text)
            val kind = when (it.kind) {
                AgendaItem.Kind.LESSON -> stringResource(R.string.kind_lesson)
                AgendaItem.Kind.ROUTINE -> stringResource(R.string.kind_routine)
                AgendaItem.Kind.EVENT -> stringResource(R.string.kind_event)
            }
            Text(listOf(kind, it.sub).filter { s -> s.isNotBlank() }.joinToString("  /  "), style = MaterialTheme.typography.bodyMedium, color = C.Dim, maxLines = 1)
        }
    }
}

@Composable
fun MoreScreen(nav: Nav) {
    val tiles: List<Triple<String, ImageVector, Int>> = listOf(
        Triple("todos", Icons.Rounded.Checklist, R.string.todos),
        Triple("habits", Icons.Rounded.TrackChanges, R.string.habits),
        Triple("focus", Icons.Rounded.CenterFocusStrong, R.string.focus),
        Triple("clock", Icons.Rounded.Timer, R.string.clock),
        Triple("homework", Icons.Rounded.EditNote, R.string.homework),
        Triple("exams", Icons.Rounded.EventNote, R.string.exams),
        Triple("grades", Icons.Rounded.Grade, R.string.grades),
        Triple("holidays", Icons.Rounded.BeachAccess, R.string.holidays),
        Triple("sleep", Icons.Rounded.Bedtime, R.string.sleep),
        Triple("stats", Icons.Rounded.BarChart, R.string.stats),
        Triple("search", Icons.Rounded.Search, R.string.search),
        Triple("settings", Icons.Rounded.Settings, R.string.settings),
    )
    Page(stringResource(R.string.more), onBack = { nav.back() }) {
        items(tiles.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (route, icon, label) ->
                    Column(
                        Modifier.weight(1f).aspectRatio(1.35f).clip(RoundedCornerShape(22.dp)).background(C.Surface)
                            .press { nav.go(route) }.padding(18.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Icon(icon, null, tint = C.Text, modifier = Modifier.size(28.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}
