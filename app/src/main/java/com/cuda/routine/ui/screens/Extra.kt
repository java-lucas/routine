package com.cuda.routine.ui.screens

import androidx.compose.material.icons.rounded.Search
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.Backup
import com.cuda.routine.data.Ics
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.School
import com.cuda.routine.data.date
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtDuration
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.mondayOf
import com.cuda.routine.data.today
import com.cuda.routine.reminder.Sync
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Nav
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.PillRow
import com.cuda.routine.ui.SettingRow
import com.cuda.routine.ui.Stat
import com.cuda.routine.ui.Stepper
import com.cuda.routine.ui.TimeField
import com.cuda.routine.ui.tag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

// ---------- Stats ----------

@Composable
fun StatsScreen(back: () -> Unit) {
    val db = db()
    val todos by db.todos().flow().collectAsState(emptyList())
    val homework by db.school().homework().collectAsState(emptyList())
    val focus by db.misc().focus().collectAsState(emptyList())
    val habits by db.habits().habits().collectAsState(emptyList())
    val logs by db.habits().logs().collectAsState(emptyList())
    val sleep by db.misc().sleep().collectAsState(emptyList())
    val lessons by db.school().lessons().collectAsState(emptyList())
    val routine by db.routine().flow().collectAsState(emptyList())
    val events by db.events().flow().collectAsState(emptyList())
    val zone = ZoneId.systemDefault()
    val days = (0..6).map { today().minusDays((6 - it).toLong()) }
    fun dayOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val weekStart = System.currentTimeMillis() - 7 * 86_400_000L

    val doneWeek = todos.count { it.done && (it.doneAt ?: 0) > weekStart } + homework.count { it.done && (it.doneAt ?: 0) > weekStart }
    val focusPerDay = days.map { d -> focus.filter { dayOf(it.start) == d }.sumOf { it.minutes }.toFloat() }
    val habitScheduled = days.sumOf { d -> habits.count { com.cuda.routine.data.Days.has(it.days, d.dayOfWeek.value) } }
    val habitDone = logs.count { l -> l.date in days.first().toEpochDay()..days.last().toEpochDay() }
    val habitRate = if (habitScheduled == 0) null else (100 * habitDone / habitScheduled).coerceAtMost(100)
    val sleepNights = sleep.filter { it.end > weekStart }
    val avgSleep = if (sleepNights.isEmpty()) null else sleepNights.map { (it.end - it.start) / 60_000 }.average().toInt()
    val routineMin = routine.sumOf { (it.end - it.start).coerceAtLeast(0) }
    val doneHabitPerDay = days.map { d -> logs.count { it.date == d.toEpochDay() }.toFloat() }

    Page(accent = Hue.Stats, title = stringResource(R.string.stats), onBack = back, sub = stringResource(R.string.last_7_days)) {
        item {
            Card(Modifier.padding(bottom = 12.dp)) {
                Row {
                    Stat("$doneWeek", stringResource(R.string.tasks_done), Modifier.weight(1f))
                    Stat(fmtDuration(focusPerDay.sum().toInt()), stringResource(R.string.focus_time), Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
                Row {
                    Stat(habitRate?.let { "$it%" } ?: "-", stringResource(R.string.habit_rate), Modifier.weight(1f))
                    Stat(avgSleep?.let { fmtDuration(it) } ?: "-", stringResource(R.string.avg_sleep), Modifier.weight(1f))
                }
            }
            Card(Modifier.padding(bottom = 12.dp)) {
                Label(stringResource(R.string.focus_per_day))
                Spacer(Modifier.height(12.dp))
                BarChart(focusPerDay, days.map { dayShort(it.dayOfWeek.value).take(2) })
            }
            Card(Modifier.padding(bottom = 12.dp)) {
                Label(stringResource(R.string.habits_per_day))
                Spacer(Modifier.height(12.dp))
                BarChart(doneHabitPerDay, days.map { dayShort(it.dayOfWeek.value).take(2) })
            }
            Card {
                Label(stringResource(R.string.your_week))
                Spacer(Modifier.height(12.dp))
                Row {
                    Stat("${lessons.size}", stringResource(R.string.lessons_week), Modifier.weight(1f))
                    Stat(fmtDuration(routineMin), stringResource(R.string.routine_planned), Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
                Row {
                    Stat("${todos.count { !it.done }}", stringResource(R.string.open_todos), Modifier.weight(1f))
                    Stat("${events.size}", stringResource(R.string.events_total), Modifier.weight(1f))
                }
            }
        }
    }
}

// ---------- Search ----------

private data class Hit(val title: String, val sub: String, val kind: String, val color: Int)

@Composable
fun SearchScreen(back: () -> Unit, nav: Nav) {
    val db = db()
    var q by remember { mutableStateOf("") }
    val events by db.events().flow().collectAsState(emptyList())
    val todos by db.todos().flow().collectAsState(emptyList())
    val homework by db.school().homework().collectAsState(emptyList())
    val exams by db.school().exams().collectAsState(emptyList())
    val subjects by db.school().subjects().collectAsState(emptyList())
    val routine by db.routine().flow().collectAsState(emptyList())
    val alarms by db.alarms().flow().collectAsState(emptyList())
    val habits by db.habits().habits().collectAsState(emptyList())
    val subj = subjects.associateBy { it.id }
    val sEvent = stringResource(R.string.kind_event); val sTodo = stringResource(R.string.todos); val sHw = stringResource(R.string.homework)
    val sExam = stringResource(R.string.exam); val sSubj = stringResource(R.string.subject); val sRoutine = stringResource(R.string.kind_routine)
    val sAlarm = stringResource(R.string.alarm); val sHabit = stringResource(R.string.habits)

    val hits = remember(q, events, todos, homework, exams, subjects, routine, alarms, habits) {
        val t = q.trim().lowercase()
        if (t.length < 2) emptyList() else buildList {
            fun m(vararg s: String?) = s.any { it != null && it.lowercase().contains(t) }
            events.filter { m(it.title, it.note, it.location) }.forEach { add(Hit(it.title, "$sEvent  /  ${fmtDate(it.date.date())}", "calendar", it.color)) }
            todos.filter { m(it.title, it.note) }.forEach { add(Hit(it.title, sTodo, "todos", 0)) }
            homework.filter { m(it.title, it.note, it.subjectId?.let { s -> subj[s]?.name }) }.forEach {
                add(Hit(listOfNotNull(it.subjectId?.let { s -> subj[s]?.name }, it.title).joinToString(": "), "$sHw  /  ${fmtDate(it.due.date())}", "homework", 0))
            }
            exams.filter { m(it.title, it.note, it.subjectId?.let { s -> subj[s]?.name }) }.forEach {
                add(Hit(listOfNotNull(it.subjectId?.let { s -> subj[s]?.name }, it.title.ifBlank { null }).joinToString(": "), "$sExam  /  ${fmtDate(it.date.date())}", "exams", 0))
            }
            subjects.filter { m(it.name, it.teacher, it.room, it.short) }.forEach { add(Hit(it.name, "$sSubj  /  ${it.teacher}", "subjects", it.color)) }
            routine.filter { m(it.title, it.note) }.forEach { add(Hit(it.title, "$sRoutine  /  ${dayShort(it.day)} ${fmtTime(it.start)}", "week", it.color)) }
            alarms.filter { m(it.label) }.forEach { add(Hit(it.label, "$sAlarm  /  ${fmtTime(it.hour * 60 + it.minute)}", "alarms", 0)) }
            habits.filter { m(it.name) }.forEach { add(Hit(it.name, sHabit, "habits", it.color)) }
        }
    }

    Page(stringResource(R.string.search), onBack = back) {
        item { Field(q, { q = it }, stringResource(R.string.search_hint)); Spacer(Modifier.height(12.dp)) }
        if (q.trim().length >= 2 && hits.isEmpty()) item { com.cuda.routine.ui.Empty(stringResource(R.string.no_results), icon = Icons.Rounded.Search) }
        items(hits) { h ->
            ListRow(h.title, h.sub, color = tag(h.color), onClick = {
                when (h.kind) {
                    "calendar", "week", "alarms" -> nav.tab(h.kind)
                    "homework", "exams", "subjects" -> { nav.tab("school"); nav.go(h.kind) }
                    else -> { nav.tab("today"); nav.go(h.kind) }
                }
            })
        }
    }
}

// ---------- Settings ----------

private data class Chk(val ok: Boolean, val title: Int, val sub: Int, val fix: (Context) -> Unit)

@SuppressLint("BatteryLife")
private fun checks(ctx: Context): List<Chk> {
    val pm = ctx.getSystemService(PowerManager::class.java)
    val nm = ctx.getSystemService(NotificationManager::class.java)
    val list = mutableListOf(
        Chk(NotificationManagerCompat.from(ctx).areNotificationsEnabled(), R.string.chk_notifications, R.string.chk_notifications_sub) {
            it.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, it.packageName))
        },
        Chk(AlarmScheduler.canExact(ctx), R.string.chk_exact, R.string.chk_exact_sub) {
            if (Build.VERSION.SDK_INT >= 31) it.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${it.packageName}")))
        },
        Chk(pm.isIgnoringBatteryOptimizations(ctx.packageName), R.string.chk_battery, R.string.chk_battery_sub) {
            runCatching { it.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${it.packageName}"))) }
                .onFailure { _ -> it.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
        },
    )
    if (Build.VERSION.SDK_INT >= 34) list += Chk(nm.canUseFullScreenIntent(), R.string.chk_fullscreen, R.string.chk_fullscreen_sub) {
        it.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${it.packageName}")))
    }
    return list
}

@Composable
fun SettingsScreen(back: () -> Unit, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val status = remember(tick) { checks(ctx) }
    fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()
    fun io(ok: String, block: suspend () -> Unit) = scope.launch {
        val r = withContext(Dispatchers.IO) { runCatching { block(); Sync.all(ctx.applicationContext) } }
        toast(if (r.isSuccess) ok else ctx.getString(R.string.failed, r.exceptionOrNull()?.message ?: "?"))
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { io(ctx.getString(R.string.backup_saved)) { Backup.export(ctx, it) } }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { io(ctx.getString(R.string.restored)) { Backup.restore(ctx, it) } }
    }
    val icsOut = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/calendar")) { uri ->
        uri?.let { io(ctx.getString(R.string.ics_exported)) { Ics.export(ctx, it) } }
    }
    val icsIn = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { io(ctx.getString(R.string.ics_imported)) { Ics.import(ctx, it) } }
    }

    val curLang = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val langIdx = when { curLang.startsWith("de") -> 2; curLang.startsWith("en") -> 1; else -> 0 }

    Page(stringResource(R.string.settings), onBack = back) {
        item {
            Label(stringResource(R.string.language))
            Spacer(Modifier.height(10.dp))
            PillRow(listOf(stringResource(R.string.system), "English", "Deutsch"), langIdx, { i ->
                val tags = when (i) { 1 -> "en"; 2 -> "de"; else -> "" }
                AppCompatDelegate.setApplicationLocales(if (tags.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tags))
                App.save(ctx) {} // refresh reminder texts in the new language
            })
            Spacer(Modifier.height(16.dp))
            var name by remember { mutableStateOf(Prefs.name) }
            Field(name, { name = it; Prefs.name = it.trim() }, stringResource(R.string.your_name))
            SettingRow(stringResource(R.string.use_24h), null, Prefs.use24h) { Prefs.use24h = it; App.save(ctx) {} }
            SettingRow(stringResource(R.string.haptics), null, Prefs.haptics) { Prefs.haptics = it }
        }

        item {
            Label(stringResource(R.string.alarm_reliability), Modifier.padding(top = 20.dp, bottom = 6.dp))
            Card {
                status.forEach { c ->
                    ListRow(
                        stringResource(c.title), stringResource(c.sub),
                        lead = { Icon(if (c.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, tint = if (c.ok) C.Text else C.Danger) },
                        trail = { if (!c.ok) GhostBtn(stringResource(R.string.fix)) { runCatching { c.fix(ctx) } } },
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.reliability_note), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
            }
        }

        item {
            Label(stringResource(R.string.alarm_defaults), Modifier.padding(top = 20.dp, bottom = 6.dp))
            Stepper(stringResource(R.string.snooze_length), Prefs.defSnooze, 1..30, 1, { ctx.getString(R.string.n_min, it) }) { Prefs.defSnooze = it }
            Stepper(stringResource(R.string.fade_in), Prefs.defRamp, 0..120, 10, { if (it == 0) ctx.getString(R.string.off) else "${it}s" }) { Prefs.defRamp = it }
            Stepper(stringResource(R.string.auto_silence), Prefs.autoSilenceMin, 1..30, 1, { ctx.getString(R.string.n_min, it) }) { Prefs.autoSilenceMin = it }
        }

        item {
            Label(stringResource(R.string.tab_school), Modifier.padding(top = 20.dp, bottom = 6.dp))
            SettingRow(stringResource(R.string.ab_weeks), stringResource(R.string.ab_weeks_sub), Prefs.abWeeks) { Prefs.abWeeks = it; App.save(ctx) {} }
            if (Prefs.abWeeks) {
                val cur = School.weekType(today())
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(stringResource(R.string.this_week), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    PillRow(listOf("A", "B"), cur - 1, { i ->
                        val monday = mondayOf(today())
                        Prefs.abRef = (if (i == 0) monday else monday.minusWeeks(1)).toEpochDay()
                        App.save(ctx) {}
                    })
                }
            }
            SettingRow(stringResource(R.string.lesson_reminders), null, Prefs.lessonRemind) { Prefs.lessonRemind = it; App.save(ctx) {} }
            if (Prefs.lessonRemind) Stepper(stringResource(R.string.minutes_before), Prefs.lessonRemindMin, 0..30, 1, { ctx.getString(R.string.n_min, it) }) { Prefs.lessonRemindMin = it; App.save(ctx) {} }
            SettingRow(stringResource(R.string.homework_reminders), stringResource(R.string.homework_reminders_sub), Prefs.homeworkRemind) { Prefs.homeworkRemind = it; App.save(ctx) {} }
            if (Prefs.homeworkRemind) TimeField(stringResource(R.string.remind_at), Prefs.homeworkRemindAt, { it?.let { v -> Prefs.homeworkRemindAt = v; App.save(ctx) {} } })
            SettingRow(stringResource(R.string.exam_reminders), stringResource(R.string.exam_reminders_sub), Prefs.examRemind) { Prefs.examRemind = it; App.save(ctx) {} }
        }

        item {
            Label(stringResource(R.string.lock_and_sleep), Modifier.padding(top = 20.dp, bottom = 6.dp))
            var card by remember { mutableStateOf(Prefs.nowCard) }
            var auto by remember { mutableStateOf(Prefs.autoSleep) }
            var nudge by remember { mutableStateOf(Prefs.placeNudgeMin) }
            SettingRow(stringResource(R.string.now_card), stringResource(R.string.now_card_sub), card) { card = it; Prefs.nowCard = it; com.cuda.routine.extra.NowCard.refresh(ctx) }
            SettingRow(stringResource(R.string.auto_sleep), stringResource(R.string.auto_sleep_sub), auto) { auto = it; Prefs.autoSleep = it; App.save(ctx) {} }
            Stepper(stringResource(R.string.place_nudge_after), nudge, 0..60, 5, { if (it == 0) ctx.getString(R.string.off) else "$it min" }) { nudge = it; Prefs.placeNudgeMin = it; App.save(ctx) {} }
            Text(stringResource(R.string.tiles_hint), color = C.Dim, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }

        item {
            Label(stringResource(R.string.data), Modifier.padding(top = 20.dp, bottom = 6.dp))
            Text(stringResource(R.string.data_sub), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostBtn(stringResource(R.string.backup), Modifier.weight(1f)) { backupLauncher.launch("routine-backup-${today()}.json") }
                GhostBtn(stringResource(R.string.restore), Modifier.weight(1f)) { restoreLauncher.launch(arrayOf("application/json", "*/*")) }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostBtn(stringResource(R.string.export_ics), Modifier.weight(1f)) { icsOut.launch("routine-${today()}.ics") }
                GhostBtn(stringResource(R.string.import_ics), Modifier.weight(1f)) { icsIn.launch(arrayOf("text/calendar", "*/*")) }
            }
        }

        item {
            Spacer(Modifier.height(28.dp))
            val v = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
            Text("Routine $v", color = C.Faint, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
