package com.cuda.routine.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuda.routine.R
import com.cuda.routine.data.agendaFor
import com.cuda.routine.data.daysUntil
import com.cuda.routine.data.date
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtDuration
import com.cuda.routine.data.today
import com.cuda.routine.ui.Btn
import com.cuda.routine.ui.C
import com.cuda.routine.ui.DotText
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.Nav
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.Stat
import com.cuda.routine.ui.appear
import java.time.LocalTime

/** What you see after the morning alarm: last night, today's plan, what's due, a first habit. */
@Composable
fun BriefingScreen(back: () -> Unit, nav: Nav) {
    val db = db()
    val d = today()
    val events by db.events().flow().collectAsState(emptyList())
    val routine by db.routine().flow().collectAsState(emptyList())
    val lessons by db.school().lessons().collectAsState(emptyList())
    val subjects by db.school().subjects().collectAsState(emptyList())
    val periods by db.school().periods().collectAsState(emptyList())
    val holidays by db.school().holidays().collectAsState(emptyList())
    val homework by db.school().homework().collectAsState(emptyList())
    val exams by db.school().exams().collectAsState(emptyList())
    val todos by db.todos().flow().collectAsState(emptyList())
    val sleep by db.misc().sleep().collectAsState(emptyList())
    val agenda = agendaFor(d, events, routine, lessons, subjects, periods, holidays)
    val night = sleep.firstOrNull { it.end > System.currentTimeMillis() - 14 * 3600_000L }
    val due = homework.filter { !it.done && it.due <= d.plusDays(1).toEpochDay() }
    val soonExams = exams.filter { daysUntil(it.date.date()) in 0..7 }
    val openTodos = todos.filter { !it.done && (it.due ?: Long.MAX_VALUE) <= d.toEpochDay() }
    val hello = when (LocalTime.now().hour) { in 4..10 -> R.string.good_morning; in 11..17 -> R.string.good_afternoon; else -> R.string.good_evening }

    Page(accent = Hue.Stats, title = stringResource(R.string.briefing), onBack = back) {
        item {
            Label(fmtDate(d).uppercase(), Modifier.appear())
            Spacer(Modifier.height(10.dp))
            Text(stringResource(hello), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.appear(1))
        }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 20.dp).appear(2)) {
                Stat(night?.let { fmtDuration(((it.end - it.start) / 60_000).toInt()) } ?: "--", stringResource(R.string.slept), Modifier.weight(1f))
                Stat("${agenda.size}", stringResource(R.string.on_today), Modifier.weight(1f))
                Stat("${due.size + openTodos.size}", stringResource(R.string.due), Modifier.weight(1f))
            }
        }
        if (soonExams.isNotEmpty()) item {
            val e = soonExams.minBy { it.date }
            val n = daysUntil(e.date.date())
            Label(stringResource(R.string.next_exam), Modifier.padding(bottom = 8.dp))
            Row(Modifier.appear(3)) {
                DotText(if (n == 0L) "0" else "$n", dot = 5.dp, color = if (n <= 2) C.Red else C.Text)
                Spacer(Modifier.padding(start = 14.dp))
                Text(e.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(20.dp))
        }
        if (agenda.isNotEmpty()) item { Label(stringResource(R.string.today_plan), Modifier.padding(bottom = 4.dp)) }
        itemsIndexed(agenda.take(8), key = { _, it -> "${it.kind}${it.id}" }) { i, it -> AgendaRow(it, -1, Modifier.appear(i + 4)) }
        if (due.isNotEmpty() || openTodos.isNotEmpty()) item { Label(stringResource(R.string.due), Modifier.padding(top = 18.dp, bottom = 6.dp)) }
        itemsIndexed(due, key = { _, it -> "h${it.id}" }) { i, h -> Text("- ${h.title}", modifier = Modifier.padding(vertical = 4.dp).appear(i)) }
        itemsIndexed(openTodos, key = { _, it -> "t${it.id}" }) { i, t -> Text("- ${t.title}", modifier = Modifier.padding(vertical = 4.dp).appear(i)) }
        item {
            Spacer(Modifier.height(24.dp))
            Btn(stringResource(R.string.lets_go), Modifier.fillMaxWidth()) { nav.tab("today") }
        }
    }
}
