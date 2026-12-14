package com.cuda.routine.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.AgendaItem
import com.cuda.routine.data.Event
import com.cuda.routine.data.Events
import com.cuda.routine.data.School
import com.cuda.routine.data.agendaFor
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.mondayOf
import com.cuda.routine.data.monthLong
import com.cuda.routine.data.today
import com.cuda.routine.ui.C
import com.cuda.routine.ui.ColorPicker
import com.cuda.routine.ui.DateField
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.Hx
import com.cuda.routine.ui.IconBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.PillRow
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.SettingRow
import com.cuda.routine.ui.Sheet
import com.cuda.routine.ui.SheetActions
import com.cuda.routine.ui.SheetTitle
import com.cuda.routine.ui.TimeField
import com.cuda.routine.ui.press
import com.cuda.routine.ui.tag
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen() {
    val db = db()
    val events by db.events().flow().collectAsState(emptyList())
    val routine by db.routine().flow().collectAsState(emptyList())
    val lessons by db.school().lessons().collectAsState(emptyList())
    val subjects by db.school().subjects().collectAsState(emptyList())
    val periods by db.school().periods().collectAsState(emptyList())
    val holidays by db.school().holidays().collectAsState(emptyList())
    val exams by db.school().exams().collectAsState(emptyList())
    var mode by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf(today()) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var editing by remember { mutableStateOf<Event?>(null) }
    val now = minuteTick()

    fun agenda(d: LocalDate) = agendaFor(d, events, routine, lessons, subjects, periods, holidays)

    fun shift(dir: Int) {
        when (mode) {
            0 -> month = month.plusMonths(dir.toLong())
            1 -> selected = selected.plusWeeks(dir.toLong())
            else -> selected = selected.plusDays(dir.toLong())
        }
        if (mode != 0) month = YearMonth.from(selected)
    }

    val headline = when (mode) {
        0 -> "${monthLong(month.monthValue)} ${month.year}"
        1 -> { val m = mondayOf(selected); "${m.dayOfMonth}. - ${m.plusDays(6).dayOfMonth}. ${monthLong(m.plusDays(6).monthValue)}" }
        else -> fmtDate(selected)
    }

    Page(
        title = stringResource(R.string.tab_calendar), accent = Hue.Calendar,
        actions = { IconBtn(Icons.Rounded.Today, stringResource(R.string.today)) { selected = today(); month = YearMonth.now() } },
        onAdd = { editing = Event(date = selected.toEpochDay(), start = 9 * 60, end = 10 * 60) },
    ) {
        item {
            PillRow(listOf(stringResource(R.string.month), stringResource(R.string.week), stringResource(R.string.day)), mode, { mode = it })
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(headline, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, size = 40.dp) { shift(-1) }
                Spacer(Modifier.width(8.dp))
                IconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowRight, size = 40.dp) { shift(1) }
            }
            Spacer(Modifier.height(14.dp))
        }
        item {
            val swipe = Modifier.pointerInput(mode) {
                var total = 0f
                detectHorizontalDragGestures(onDragStart = { total = 0f }, onDragEnd = { if (total > 120) shift(-1) else if (total < -120) shift(1) }) { _, d -> total += d }
            }
            AnimatedContent(
                targetState = Triple(mode, month, if (mode == 0) null else if (mode == 1) mondayOf(selected) else selected),
                transitionSpec = { (fadeIn() + slideInHorizontally { it / 10 }) togetherWith fadeOut() },
                label = "cal",
                modifier = swipe,
            ) { (m, ym, _) ->
                when (m) {
                    0 -> MonthGrid(ym, selected, { selected = it }) { d -> Events.on(d, events).size + (if (exams.any { it.date == d.toEpochDay() }) 1 else 0) to (School.holidayOn(d, holidays) != null) }
                    1 -> WeekGrid(mondayOf(selected), ::agenda, now) { selected = it; mode = 2 }
                    else -> DayTimeline(agenda(selected), selected == today(), now) { item ->
                        if (item.kind == AgendaItem.Kind.EVENT) events.firstOrNull { it.id == item.id }?.let { editing = it }
                    }
                }
            }
        }
        if (mode == 0) {
            item { Label(fmtDate(selected), Modifier.padding(top = 18.dp, bottom = 4.dp)) }
            val list = agenda(selected)
            if (list.isEmpty()) item { Text(stringResource(R.string.nothing_planned), color = C.Faint, modifier = Modifier.padding(vertical = 12.dp)) }
            items(list, key = { "${it.kind}${it.id}" }) { a ->
                Box(Modifier.press(enabled = a.kind == AgendaItem.Kind.EVENT) { events.firstOrNull { it.id == a.id }?.let { editing = it } }) { AgendaRow(a, if (selected == today()) now else -1) }
            }
            exams.filter { it.date == selected.toEpochDay() }.forEach { e ->
                item(key = "x${e.id}") {
                    Text(stringResource(R.string.exam) + ": " + (subjects.firstOrNull { it.id == e.subjectId }?.name ?: e.title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 10.dp))
                }
            }
        }
    }
    editing?.let { EventEditor(it) { editing = null } }
}

@Composable
private fun MonthGrid(ym: YearMonth, selected: LocalDate, onSelect: (LocalDate) -> Unit, info: (LocalDate) -> Pair<Int, Boolean>) {
    val first = ym.atDay(1)
    val start = mondayOf(first)
    val weeks = ((first.dayOfWeek.value - 1) + ym.lengthOfMonth() + 6) / 7
    Column {
        Row(Modifier.fillMaxWidth()) {
            for (d in 1..7) Text(dayShort(d).take(2), color = C.Faint, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f).padding(bottom = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        for (w in 0 until weeks) {
            Row(Modifier.fillMaxWidth()) {
                for (i in 0..6) {
                    val d = start.plusDays((w * 7 + i).toLong())
                    val inMonth = d.month == ym.month
                    val isSel = d == selected
                    val isToday = d == today()
                    val (count, holiday) = info(d)
                    Box(
                        Modifier.weight(1f).aspectRatio(0.9f).padding(2.dp).clip(RoundedCornerShape(14.dp))
                            .background(if (isSel) C.Text else if (holiday) C.Surface2 else C.Bg)
                            .then(if (isToday && !isSel) Modifier.border(1.dp, C.Text, RoundedCornerShape(14.dp)) else Modifier)
                            .press(haptic = Hx.TICK) { onSelect(d) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "${d.dayOfMonth}", fontSize = 16.sp,
                                color = if (isSel) C.Bg else if (inMonth) C.Text else C.Faint,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(8.dp).padding(top = 3.dp)) {
                                repeat(count.coerceAtMost(3)) { Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSel) C.Bg else C.Text)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val FROM = 6 * 60
private const val TO = 24 * 60

@Composable
private fun WeekGrid(monday: LocalDate, agenda: (LocalDate) -> List<AgendaItem>, now: Int, onDay: (LocalDate) -> Unit) {
    val hourH = 34.dp
    val hours = (TO - FROM) / 60
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.width(30.dp).padding(top = 30.dp)) {
            for (h in 0 until hours step 2) Text("%02d".format(FROM / 60 + h), color = C.Faint, fontSize = 10.sp, modifier = Modifier.height(hourH * 2))
        }
        for (i in 0..6) {
            val d = monday.plusDays(i.toLong())
            Column(Modifier.weight(1f).press(haptic = Hx.TICK) { onDay(d) }) {
                Box(Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "${dayShort(d.dayOfWeek.value).take(2)} ${d.dayOfMonth}", fontSize = 11.sp,
                        color = if (d == today()) C.Text else C.Dim, style = MaterialTheme.typography.labelLarge,
                    )
                }
                BoxWithConstraints(
                    Modifier.fillMaxWidth().height(hourH * hours).padding(horizontal = 1.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (d == today()) C.Surface2 else C.Surface),
                ) {
                    val total = maxHeight
                    agenda(d).filter { it.start != null }.forEach { a ->
                        val s = (a.start!! - FROM).coerceIn(0, TO - FROM)
                        val e = ((a.end ?: (a.start + 60)) - FROM).coerceIn(0, TO - FROM)
                        if (e > s) Box(
                            Modifier.offset(y = total * (s.toFloat() / (TO - FROM))).fillMaxWidth().height(total * ((e - s).toFloat() / (TO - FROM)))
                                .padding(1.dp).clip(RoundedCornerShape(4.dp)).background(tag(a.color).copy(alpha = 0.85f)).padding(2.dp),
                        ) { Text(a.title, color = C.Bg, fontSize = 9.sp, maxLines = 3, overflow = TextOverflow.Clip, lineHeight = 10.sp) }
                    }
                    if (d == today() && now in FROM until TO) {
                        Box(Modifier.offset(y = total * ((now - FROM).toFloat() / (TO - FROM))).fillMaxWidth().height(2.dp).background(C.Text))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayTimeline(items: List<AgendaItem>, isToday: Boolean, now: Int, onClick: (AgendaItem) -> Unit) {
    val hourH = 64.dp
    val hours = (TO - FROM) / 60
    val allDay = items.filter { it.start == null }
    Column {
        allDay.forEach { a ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).clip(RoundedCornerShape(12.dp)).background(C.Surface).press { onClick(a) }.padding(12.dp)) {
                Text(stringResource(R.string.all_day), color = C.Dim, modifier = Modifier.width(80.dp))
                Text(a.title, style = MaterialTheme.typography.titleMedium)
            }
        }
        Box(Modifier.fillMaxWidth().height(hourH * hours)) {
            for (h in 0 until hours) {
                Row(Modifier.offset(y = hourH * h).fillMaxWidth()) {
                    Text("%02d:00".format(FROM / 60 + h), color = C.Faint, fontSize = 11.sp, modifier = Modifier.width(52.dp))
                    Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(1.dp).background(C.Line))
                }
            }
            items.filter { it.start != null }.forEach { a ->
                val s = (a.start!! - FROM).coerceIn(0, TO - FROM)
                val e = ((a.end ?: (a.start + 60)) - FROM).coerceIn(0, TO - FROM)
                if (e > s) Row(
                    Modifier.offset(x = 56.dp, y = hourH * (s / 60f) + 7.dp).padding(end = 56.dp).fillMaxWidth()
                        .height((hourH * ((e - s) / 60f) - 2.dp).coerceAtLeast(22.dp))
                        .clip(RoundedCornerShape(12.dp)).background(C.Surface2).press { onClick(a) },
                ) {
                    Box(Modifier.width(4.dp).height(400.dp).background(tag(a.color)))
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(a.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text("${fmtTime(a.start)} - ${fmtTime(a.end ?: (a.start + 60))}" + if (a.sub.isNotBlank()) "  /  ${a.sub}" else "", color = C.Dim, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
            if (isToday && now in FROM until TO) {
                Row(Modifier.offset(y = hourH * ((now - FROM) / 60f) + 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(46.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(C.Text))
                    Box(Modifier.fillMaxWidth().height(2.dp).background(C.Text))
                }
            }
        }
    }
}

@Composable
fun EventEditor(initial: Event, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var e by remember { mutableStateOf(initial) }
    val reminders = listOf(-1, 0, 5, 15, 30, 60, 1440)
    val remLabels = reminders.map {
        when (it) { -1 -> stringResource(R.string.none); 0 -> stringResource(R.string.at_start); 1440 -> stringResource(R.string.one_day); else -> stringResource(R.string.n_min, it) }
    }
    Sheet(onDismiss) {
        SheetTitle(stringResource(if (initial.id == 0L) R.string.new_event else R.string.edit_event))
        Field(e.title, { e = e.copy(title = it) }, stringResource(R.string.title))
        Field(e.location, { e = e.copy(location = it) }, stringResource(R.string.location))
        DateField(stringResource(R.string.date), e.date, { it?.let { v -> e = e.copy(date = v) } })
        SettingRow(stringResource(R.string.all_day), null, e.start == null) { allDay ->
            e = if (allDay) e.copy(start = null, end = null) else e.copy(start = 9 * 60, end = 10 * 60)
        }
        if (e.start != null) {
            TimeField(stringResource(R.string.start), e.start, { it?.let { v -> e = e.copy(start = v, end = maxOf(e.end ?: 0, v + 15)) } })
            TimeField(stringResource(R.string.end), e.end, { it?.let { v -> e = e.copy(end = v) } })
        }
        Label(stringResource(R.string.repeat))
        PillRow(
            listOf(stringResource(R.string.never), stringResource(R.string.daily), stringResource(R.string.weekly), stringResource(R.string.monthly), stringResource(R.string.yearly)),
            e.repeat, { e = e.copy(repeat = it) },
        )
        Label(stringResource(R.string.reminder))
        PillRow(remLabels, reminders.indexOf(e.remindMin).coerceAtLeast(0), { e = e.copy(remindMin = reminders[it]) })
        Label(stringResource(R.string.color))
        ColorPicker(e.color) { e = e.copy(color = it) }
        Label(stringResource(R.string.icon))
        com.cuda.routine.ui.IconPicker(e.icon) { e = e.copy(icon = it) }
        Field(e.note, { e = e.copy(note = it) }, stringResource(R.string.note), singleLine = false)
        SheetActions(
            saveEnabled = e.title.isNotBlank(),
            onSave = { val v = e; App.save(ctx) { events().upsert(v) }; onDismiss() },
            onDelete = if (initial.id == 0L) null else ({ App.save(ctx) { events().delete(initial) }; onDismiss() }),
        )
    }
}
