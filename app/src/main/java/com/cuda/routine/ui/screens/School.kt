package com.cuda.routine.ui.screens

import androidx.compose.material.icons.rounded.School
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Grade
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.Exam
import com.cuda.routine.data.Grade
import com.cuda.routine.data.Holiday
import com.cuda.routine.data.Homework
import com.cuda.routine.data.Lesson
import com.cuda.routine.data.PeriodTime
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.School
import com.cuda.routine.data.Subject
import com.cuda.routine.data.date
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.daysUntil
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.today
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.Check
import com.cuda.routine.ui.ColorPicker
import com.cuda.routine.ui.DateField
import com.cuda.routine.ui.Empty
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.Hx
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Nav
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
import com.cuda.routine.ui.tag
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.Btn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState

@Composable
fun SchoolScreen(nav: Nav) {
    val ctx = LocalContext.current
    val s = db().school()
    val subjects by s.subjects().collectAsState(emptyList())
    val periods by s.periods().collectAsState(emptyList())
    val lessons by s.lessons().collectAsState(emptyList())
    val holidays by s.holidays().collectAsState(emptyList())
    val homework by s.homework().collectAsState(emptyList())
    val thisWeek = School.weekType(today())
    var viewWeek by remember { mutableIntStateOf(if (thisWeek == 0) 1 else thisWeek) }
    var cell by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val subj = subjects.associateBy { it.id }
    val showSat = lessons.any { it.day == 6 }
    val dayCount = if (showSat) 6 else 5
    val now = minuteTick()

    Page(
        title = stringResource(R.string.timetable), accent = Hue.School,
        sub = if (Prefs.abWeeks) stringResource(R.string.this_week_is, if (thisWeek == 1) "A" else "B") else null,
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickLink(stringResource(R.string.subjects), Icons.Rounded.Book) { nav.go("subjects") }
                QuickLink(stringResource(R.string.homework) + (homework.count { !it.done }.takeIf { it > 0 }?.let { " $it" } ?: ""), Icons.Rounded.EditNote) { nav.go("homework") }
                QuickLink(stringResource(R.string.exams), Icons.Rounded.EventNote) { nav.go("exams") }
                QuickLink(stringResource(R.string.grades), Icons.Rounded.Grade) { nav.go("grades") }
                QuickLink(stringResource(R.string.periods), Icons.Rounded.Schedule) { nav.go("periods") }
                QuickLink(stringResource(R.string.holidays), Icons.Rounded.BeachAccess) { nav.go("holidays") }
            }
            Spacer(Modifier.height(16.dp))
        }
        if (Prefs.abWeeks) item {
            PillRow(listOf(stringResource(R.string.week_a), stringResource(R.string.week_b)), viewWeek - 1, { viewWeek = it + 1 })
            Spacer(Modifier.height(14.dp))
        }
        if (subjects.isEmpty()) item {
            Card(Modifier.padding(bottom = 14.dp), onClick = { nav.go("subjects") }) {
                Text(stringResource(R.string.add_subjects_first), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.add_subjects_hint), color = C.Dim)
            }
        }
        // Grid
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Spacer(Modifier.width(44.dp))
                for (d in 1..dayCount) Text(
                    dayShort(d).take(2), modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    color = if (today().dayOfWeek.value == d) C.Text else C.Dim, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        items(periods, key = { it.number }) { p ->
            val active = today().dayOfWeek.value <= dayCount && now in p.start until p.end
            Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(44.dp)) {
                    Text("${p.number}", style = MaterialTheme.typography.titleMedium, color = if (active) C.Text else C.Dim)
                    Text(fmtTime(p.start), fontSize = 10.sp, color = C.Faint)
                }
                for (d in 1..dayCount) {
                    val l = lessons.firstOrNull { it.day == d && it.period == p.number && (it.week == 0 || !Prefs.abWeeks || it.week == viewWeek) }
                    val sb = l?.let { subj[it.subjectId] }
                    val isNow = active && today().dayOfWeek.value == d
                    Box(
                        Modifier.weight(1f).height(58.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (sb != null) tag(sb.color).copy(alpha = if (isNow) 1f else 0.18f) else C.Surface)
                            .then(if (isNow) Modifier.border(1.5.dp, C.Text, RoundedCornerShape(12.dp)) else Modifier)
                            .press(haptic = Hx.TICK) { cell = d to p.number },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sb != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                sb.short.ifBlank { sb.name.take(3) }, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                                color = if (isNow) C.Bg else C.Text, overflow = TextOverflow.Clip,
                            )
                            val room = l.room.ifBlank { sb.room }
                            if (room.isNotBlank()) Text(room, fontSize = 10.sp, color = if (isNow) C.Bg else C.Dim, maxLines = 1)
                        }
                    }
                }
            }
        }
        val hol = School.holidayOn(today(), holidays)
        if (hol != null) item { Text(stringResource(R.string.holiday_today, hol.name), color = C.Dim, modifier = Modifier.padding(top = 14.dp)) }
    }

    cell?.let { (day, period) ->
        LessonEditor(
            day, period, viewWeek, lessons.filter { it.day == day && it.period == period }, subjects,
            onDismiss = { cell = null },
        )
    }
}

@Composable
private fun QuickLink(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(50)).border(1.dp, C.Line2, RoundedCornerShape(50)).press(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = C.Text, modifier = Modifier.padding(end = 6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LessonEditor(day: Int, period: Int, viewWeek: Int, existing: List<Lesson>, subjects: List<Subject>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cur = existing.firstOrNull { it.week == 0 || !Prefs.abWeeks || it.week == viewWeek }
    var subjectId by remember { mutableStateOf(cur?.subjectId) }
    var room by remember { mutableStateOf(cur?.room ?: "") }
    var week by remember { mutableIntStateOf(cur?.week ?: 0) }
    Sheet(onDismiss) {
        SheetTitle("${dayShort(day)}, ${stringResource(R.string.period_n, period)}")
        if (subjects.isEmpty()) Empty(stringResource(R.string.add_subjects_first), icon = Icons.Rounded.School, accent = com.cuda.routine.ui.Hue.School)
        Label(stringResource(R.string.subject))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            subjects.forEach { sb -> Pill(sb.name, subjectId == sb.id) { subjectId = sb.id } }
        }
        Field(room, { room = it }, stringResource(R.string.room_optional))
        if (Prefs.abWeeks) {
            Label(stringResource(R.string.which_weeks))
            PillRow(listOf(stringResource(R.string.every_week), stringResource(R.string.week_a), stringResource(R.string.week_b)), week, { week = it })
        }
        SheetActions(
            saveEnabled = subjectId != null,
            onSave = {
                val l = (cur ?: Lesson(day = day, period = period)).copy(subjectId = subjectId!!, room = room, week = if (Prefs.abWeeks) week else 0)
                App.save(ctx) {
                    // Every-week lessons replace any A/B lesson in the same slot.
                    if (l.week == 0) existing.filter { it.id != l.id }.forEach { school().deleteLesson(it) }
                    else existing.filter { it.id != l.id && (it.week == l.week || it.week == 0) }.forEach { school().deleteLesson(it) }
                    school().upsertLesson(l)
                }
                onDismiss()
            },
            onDelete = cur?.let { c -> { App.save(ctx) { school().deleteLesson(c) }; onDismiss() } },
        )
    }
}

@Composable
fun SubjectsScreen(back: () -> Unit) {
    val subjects by db().school().subjects().collectAsState(emptyList())
    var editing by remember { mutableStateOf<Subject?>(null) }
    Page(accent = Hue.School, title = stringResource(R.string.subjects), onBack = back, onAdd = { editing = Subject(color = (subjects.size % 8) + 1) }) {
        if (subjects.isEmpty()) item { Empty(stringResource(R.string.no_subjects), icon = Icons.Rounded.School, accent = com.cuda.routine.ui.Hue.School) }
        items(subjects, key = { it.id }) { s ->
            ListRow(s.name, listOf(s.teacher, s.room).filter { it.isNotBlank() }.joinToString("  /  "), color = tag(s.color), onClick = { editing = s })
        }
    }
    editing?.let { SubjectEditor(it) { editing = null } }
}

@Composable
private fun SubjectEditor(initial: Subject, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var s by remember { mutableStateOf(initial) }
    Sheet(onDismiss) {
        SheetTitle(stringResource(if (initial.id == 0L) R.string.new_subject else R.string.edit_subject))
        Field(s.name, { s = s.copy(name = it) }, stringResource(R.string.name))
        Field(s.short, { s = s.copy(short = it.take(4)) }, stringResource(R.string.short_name))
        Field(s.teacher, { s = s.copy(teacher = it) }, stringResource(R.string.teacher))
        Field(s.room, { s = s.copy(room = it) }, stringResource(R.string.room))
        Label(stringResource(R.string.color))
        ColorPicker(s.color) { s = s.copy(color = it) }
        SheetActions(
            saveEnabled = s.name.isNotBlank(),
            onSave = { val v = s; App.save(ctx) { school().upsertSubject(v) }; onDismiss() },
            onDelete = if (initial.id == 0L) null else ({ App.save(ctx) { school().deleteLessonsOf(initial.id); school().deleteSubject(initial) }; onDismiss() }),
        )
    }
}

@Composable
fun PeriodsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val periods by db().school().periods().collectAsState(emptyList())
    Page(accent = Hue.School, title = stringResource(R.string.periods), sub = stringResource(R.string.periods_sub), onBack = back, onAdd = {
        val last = periods.lastOrNull()
        val start = (last?.end ?: (8 * 60 - 5)) + 5
        App.save(ctx) { school().upsertPeriod(PeriodTime((last?.number ?: 0) + 1, start, start + 45)) }
    }) {
        items(periods, key = { it.number }) { p ->
            Card(Modifier.padding(bottom = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.period_n, p.number), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (p.number == periods.last().number) GhostBtn(stringResource(R.string.remove)) { App.save(ctx) { school().deletePeriod(p) } }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { TimeField(stringResource(R.string.start), p.start, { it?.let { v -> App.save(ctx) { school().upsertPeriod(p.copy(start = v)) } } }) }
                    Box(Modifier.weight(1f)) { TimeField(stringResource(R.string.end), p.end, { it?.let { v -> App.save(ctx) { school().upsertPeriod(p.copy(end = v)) } } }) }
                }
            }
        }
    }
}

@Composable
fun HolidaysScreen(back: () -> Unit) {
    val holidays by db().school().holidays().collectAsState(emptyList())
    var editing by remember { mutableStateOf<Holiday?>(null) }
    Page(accent = Hue.School, title = stringResource(R.string.holidays), sub = stringResource(R.string.holidays_sub), onBack = back, onAdd = {
        editing = Holiday(start = today().toEpochDay(), end = today().plusDays(6).toEpochDay())
    }) {
        if (holidays.isEmpty()) item { Empty(stringResource(R.string.no_holidays), icon = Icons.Rounded.BeachAccess, accent = com.cuda.routine.ui.Hue.School) }
        items(holidays, key = { it.id }) { h ->
            val past = h.end < today().toEpochDay()
            val n = daysUntil(h.start.date()).toInt()
            ListRow(
                h.name, "${fmtDate(h.start.date())} - ${fmtDate(h.end.date())}", strike = past,
                trail = { if (n > 0) Text(pluralStringResource(R.plurals.in_days, n, n), color = C.Dim) },
                onClick = { editing = h },
            )
        }
    }
    editing?.let { HolidayEditor(it) { editing = null } }
}

@Composable
private fun HolidayEditor(initial: Holiday, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var h by remember { mutableStateOf(initial) }
    Sheet(onDismiss) {
        SheetTitle(stringResource(R.string.holidays))
        Field(h.name, { h = h.copy(name = it) }, stringResource(R.string.name))
        DateField(stringResource(R.string.from), h.start, { it?.let { v -> h = h.copy(start = v, end = maxOf(h.end, v)) } })
        DateField(stringResource(R.string.until), h.end, { it?.let { v -> h = h.copy(end = v) } })
        SheetActions(
            saveEnabled = h.name.isNotBlank() && h.end >= h.start,
            onSave = { val v = h; App.save(ctx) { school().upsertHoliday(v) }; onDismiss() },
            onDelete = if (initial.id == 0L) null else ({ App.save(ctx) { school().deleteHoliday(initial) }; onDismiss() }),
        )
    }
}

@Composable
private fun SubjectPicker(subjects: List<Subject>, selected: Long?, onSelect: (Long?) -> Unit) {
    if (subjects.isEmpty()) return
    Label(stringResource(R.string.subject))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        subjects.forEach { s -> Pill(s.name, selected == s.id) { onSelect(if (selected == s.id) null else s.id) } }
    }
}

@Composable
fun HomeworkScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val s = db().school()
    val homework by s.homework().collectAsState(emptyList())
    val subjects by s.subjects().collectAsState(emptyList())
    val subj = subjects.associateBy { it.id }
    var editing by remember { mutableStateOf<Homework?>(null) }
    var showDone by remember { mutableStateOf(false) }
    val open = homework.filter { !it.done }
    val done = homework.filter { it.done }
    Page(accent = Hue.School, title = stringResource(R.string.homework), onBack = back, onAdd = { editing = Homework(due = today().plusDays(1).toEpochDay()) }) {
        if (open.isEmpty()) item { Empty(stringResource(R.string.no_homework), icon = Icons.Rounded.EditNote, accent = com.cuda.routine.ui.Hue.School) }
        items(open, key = { it.id }) { h ->
            val n = daysUntil(h.due.date()).toInt()
            ListRow(
                listOfNotNull(h.subjectId?.let { subj[it]?.name }, h.title.ifBlank { null }).joinToString(": "),
                when { n < 0 -> stringResource(R.string.overdue); n == 0 -> stringResource(R.string.today); n == 1 -> stringResource(R.string.tomorrow); else -> fmtDate(h.due.date()) } +
                    if (h.note.isNotBlank()) "  /  ${h.note}" else "",
                lead = { Check(false) { App.save(ctx) { school().upsertHomework(h.copy(done = true, doneAt = System.currentTimeMillis())) } } },
                onClick = { editing = h },
            )
        }
        if (done.isNotEmpty()) item {
            GhostBtn(stringResource(if (showDone) R.string.hide_done else R.string.show_done_n, done.size), Modifier.padding(top = 16.dp)) { showDone = !showDone }
        }
        if (showDone) items(done, key = { "d${it.id}" }) { h ->
            ListRow(
                listOfNotNull(h.subjectId?.let { subj[it]?.name }, h.title.ifBlank { null }).joinToString(": "), fmtDate(h.due.date()), strike = true,
                lead = { Check(true) { App.save(ctx) { school().upsertHomework(h.copy(done = false, doneAt = null)) } } },
                onClick = { editing = h },
            )
        }
    }
    editing?.let { init ->
        var h by remember(init) { mutableStateOf(init) }
        Sheet({ editing = null }) {
            SheetTitle(stringResource(if (init.id == 0L) R.string.new_homework else R.string.homework))
            SubjectPicker(subjects, h.subjectId) { h = h.copy(subjectId = it) }
            Field(h.title, { h = h.copy(title = it) }, stringResource(R.string.task))
            Field(h.note, { h = h.copy(note = it) }, stringResource(R.string.note), singleLine = false)
            DateField(stringResource(R.string.due_date), h.due, { it?.let { v -> h = h.copy(due = v) } })
            SheetActions(
                saveEnabled = h.title.isNotBlank() || h.subjectId != null,
                onSave = { val v = h; App.save(ctx) { school().upsertHomework(v) }; editing = null },
                onDelete = if (init.id == 0L) null else ({ App.save(ctx) { school().deleteHomework(init) }; editing = null }),
            )
        }
    }
}

@Composable
fun ExamsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val s = db().school()
    val exams by s.exams().collectAsState(emptyList())
    val subjects by s.subjects().collectAsState(emptyList())
    val subj = subjects.associateBy { it.id }
    var editing by remember { mutableStateOf<Exam?>(null) }
    val upcoming = exams.filter { it.date >= today().toEpochDay() }
    val past = exams.filter { it.date < today().toEpochDay() }.reversed()
    Page(accent = Hue.Exam, title = stringResource(R.string.exams), onBack = back, onAdd = { editing = Exam(date = today().plusDays(7).toEpochDay()) }) {
        if (exams.isEmpty()) item { Empty(stringResource(R.string.no_exams), icon = Icons.Rounded.EventNote, accent = com.cuda.routine.ui.Hue.Exam) }
        items(upcoming, key = { it.id }) { e ->
            val n = daysUntil(e.date.date()).toInt()
            Card(Modifier.padding(bottom = 10.dp), onClick = { editing = e }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(listOfNotNull(e.subjectId?.let { subj[it]?.name }, e.title.ifBlank { null }).joinToString(": "), style = MaterialTheme.typography.titleMedium)
                        Text(fmtDate(e.date.date()) + (e.time?.let { "  " + fmtTime(it) } ?: ""), color = C.Dim)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(if (n == 0) stringResource(R.string.today) else "$n", style = MaterialTheme.typography.headlineLarge)
                        if (n > 0) Text(pluralStringResource(R.plurals.days, n), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (past.isNotEmpty()) item { Label(stringResource(R.string.past), Modifier.padding(top = 16.dp)) }
        items(past, key = { "p${it.id}" }) { e ->
            ListRow(listOfNotNull(e.subjectId?.let { subj[it]?.name }, e.title.ifBlank { null }).joinToString(": "), fmtDate(e.date.date()), strike = true, onClick = { editing = e })
        }
    }
    editing?.let { init ->
        var e by remember(init) { mutableStateOf(init) }
        Sheet({ editing = null }) {
            SheetTitle(stringResource(if (init.id == 0L) R.string.new_exam else R.string.exam))
            SubjectPicker(subjects, e.subjectId) { e = e.copy(subjectId = it) }
            Field(e.title, { e = e.copy(title = it) }, stringResource(R.string.topic))
            DateField(stringResource(R.string.date), e.date, { it?.let { v -> e = e.copy(date = v) } })
            TimeField(stringResource(R.string.time), e.time, { e = e.copy(time = it) }, clearable = true)
            Field(e.note, { e = e.copy(note = it) }, stringResource(R.string.note), singleLine = false)
            SheetActions(
                saveEnabled = e.title.isNotBlank() || e.subjectId != null,
                onSave = { val v = e; App.save(ctx) { school().upsertExam(v) }; editing = null },
                onDelete = if (init.id == 0L) null else ({ App.save(ctx) { school().deleteExam(init) }; editing = null }),
            )
        }
    }
}

fun fmtGrade(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.2f".format(v).trimEnd('0').trimEnd(',', '.')

@Composable
fun GradesScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val s = db().school()
    val grades by s.grades().collectAsState(emptyList())
    val subjects by s.subjects().collectAsState(emptyList())
    var editing by remember { mutableStateOf<Grade?>(null) }
    var openSubject by remember { mutableStateOf<Long?>(null) }
    val points = Prefs.gradeSystem == 1
    val perSubject = subjects.mapNotNull { sb -> School.average(grades.filter { it.subjectId == sb.id })?.let { sb to it } }
    val overall = if (perSubject.isEmpty()) null else perSubject.map { it.second }.average()

    Page(accent = Hue.Grade, title = stringResource(R.string.grades), onBack = back, onAdd = if (subjects.isEmpty()) null else ({
        editing = Grade(subjectId = openSubject ?: subjects.first().id, value = if (points) 10.0 else 2.0, date = today().toEpochDay())
    })) {
        item {
            PillRow(listOf(stringResource(R.string.grades_1_6), stringResource(R.string.points_0_15)), Prefs.gradeSystem, { Prefs.gradeSystem = it })
            Spacer(Modifier.height(16.dp))
            Card(Modifier.padding(bottom = 16.dp)) {
                Row {
                    Stat(overall?.let { "%.2f".format(it) } ?: "-", stringResource(R.string.average), Modifier.weight(1f))
                    Stat("${grades.size}", stringResource(R.string.grades_count), Modifier.weight(1f))
                }
            }
        }
        if (subjects.isEmpty()) item { Empty(stringResource(R.string.add_subjects_first), icon = Icons.Rounded.School, accent = com.cuda.routine.ui.Hue.School) }
        items(subjects, key = { it.id }) { sb ->
            val list = grades.filter { it.subjectId == sb.id }
            val avg = School.average(list)
            Column {
                ListRow(
                    sb.name, if (list.isEmpty()) stringResource(R.string.no_grades) else list.joinToString("  ") { fmtGrade(it.value) },
                    color = tag(sb.color),
                    trail = { Text(avg?.let { "%.2f".format(it) } ?: "-", style = MaterialTheme.typography.headlineSmall) },
                    onClick = { openSubject = if (openSubject == sb.id) null else sb.id },
                )
                if (openSubject == sb.id) list.forEach { g ->
                    ListRow(
                        g.label.ifBlank { stringResource(R.string.grade) } + "  x${fmtGrade(g.weight)}", fmtDate(g.date.date()),
                        Modifier.padding(start = 24.dp),
                        trail = { Text(fmtGrade(g.value), style = MaterialTheme.typography.titleMedium) },
                        onClick = { editing = g },
                    )
                }
            }
        }
    }
    editing?.let { init ->
        var g by remember(init) { mutableStateOf(init) }
        var valueText by remember(init) { mutableStateOf(fmtGrade(init.value)) }
        Sheet({ editing = null }) {
            SheetTitle(stringResource(if (init.id == 0L) R.string.new_grade else R.string.grade))
            SubjectPicker(subjects, g.subjectId) { it?.let { v -> g = g.copy(subjectId = v) } }
            Field(valueText, { valueText = it }, stringResource(if (points) R.string.points else R.string.grade), number = true)
            Field(g.label, { g = g.copy(label = it) }, stringResource(R.string.grade_label))
            Stepper(stringResource(R.string.weight), (g.weight * 2).toInt(), 1..8, format = { fmtGrade(it / 2.0) + "x" }) { g = g.copy(weight = it / 2.0) }
            DateField(stringResource(R.string.date), g.date, { it?.let { v -> g = g.copy(date = v) } })
            val value = valueText.replace(',', '.').toDoubleOrNull()
            val valid = value != null && if (points) value in 0.0..15.0 else value in 1.0..6.0
            SheetActions(
                saveEnabled = valid,
                onSave = { val v = g.copy(value = value!!); App.save(ctx) { school().upsertGrade(v) }; editing = null },
                onDelete = if (init.id == 0L) null else ({ App.save(ctx) { school().deleteGrade(init) }; editing = null }),
            )
        }
    }
}
