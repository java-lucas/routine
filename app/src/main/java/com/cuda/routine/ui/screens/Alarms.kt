package com.cuda.routine.ui.screens

import androidx.compose.material.icons.rounded.Alarm
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.alarm.AlarmScheduler
import com.cuda.routine.data.Alarm
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Days
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.fmtDuration
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.date
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.DateField
import com.cuda.routine.ui.DayPicker
import com.cuda.routine.ui.Empty
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Pill
import com.cuda.routine.ui.PillRow
import com.cuda.routine.ui.SettingRow
import com.cuda.routine.ui.Sheet
import com.cuda.routine.ui.SheetActions
import com.cuda.routine.ui.SheetTitle
import com.cuda.routine.ui.Stepper
import com.cuda.routine.ui.TimeWheel
import com.cuda.routine.ui.Toggle
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

@Composable
fun daysText(mask: Int): String = when (mask) {
    0 -> stringResource(R.string.once)
    Days.ALL -> stringResource(R.string.every_day)
    Days.WEEKDAYS -> stringResource(R.string.weekdays)
    Days.WEEKEND -> stringResource(R.string.weekend)
    else -> (1..7).filter { Days.has(mask, it) }.joinToString(" ") { dayShort(it) }
}

@Composable
fun AlarmsScreen() {
    val ctx = LocalContext.current
    val db = db()
    val alarms by db.alarms().flow().collectAsState(emptyList())
    val holidays by db.school().holidays().collectAsState(emptyList())
    var editing by remember { mutableStateOf<Alarm?>(null) }
    val now = minuteTick()
    val next = remember(alarms, holidays, now) {
        alarms.filter { it.enabled }.mapNotNull { a -> AlarmScheduler.nextTrigger(a, holidays)?.let { a to it } }.minByOrNull { it.second }
    }

    Page(
        title = stringResource(R.string.tab_alarms), accent = Hue.Alarm,
        sub = next?.let { stringResource(R.string.rings_in, fmtDuration(Duration.between(ZonedDateTime.now(), it.second).toMinutes().toInt() + 1)) }
            ?: stringResource(R.string.no_alarms_set),
        onAdd = { editing = Alarm(snoozeMin = Prefs.defSnooze, rampSec = Prefs.defRamp) },
    ) {
        item {
            Label(stringResource(R.string.quick_nap), Modifier.padding(bottom = 10.dp))
            Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 30, 45, 90).forEach { m ->
                    Pill(stringResource(R.string.n_min, m), false) {
                        val t = LocalDateTime.now().plusMinutes(m.toLong())
                        App.save(ctx) {
                            alarms().upsert(Alarm(hour = t.hour, minute = t.minute, date = t.toLocalDate().toEpochDay(), label = ctx.getString(R.string.nap), rampSec = 10))
                        }
                        Toast.makeText(ctx, ctx.getString(R.string.alarm_set_for, fmtTime(t.hour * 60 + t.minute)), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        if (alarms.isEmpty()) item { Empty(stringResource(R.string.no_alarms_yet), icon = Icons.Rounded.Alarm, accent = com.cuda.routine.ui.Hue.Alarm) }
        items(alarms, key = { it.id }) { a ->
            val nt = remember(a, holidays, now) { AlarmScheduler.nextTrigger(a, holidays) }
            Card(Modifier.padding(bottom = 10.dp).animateContentSize(), onClick = { editing = a }, accent = if (a.enabled) Hue.Alarm else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            fmtTime(a.hour * 60 + a.minute), style = MaterialTheme.typography.displayMedium,
                            color = if (a.enabled) C.Text else C.Faint,
                        )
                        val parts = listOfNotNull(
                            a.label.ifBlank { null },
                            if (a.days == 0 && a.date != null) fmtDate(a.date.date()) else daysText(a.days),
                            if (a.challenge == 1) stringResource(R.string.math) else if (a.challenge == 2) stringResource(R.string.shake) else null,
                        )
                        Text(parts.joinToString("  /  "), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                        if (a.enabled && a.skipUntil > System.currentTimeMillis() - 86_400_000L && a.days != 0) {
                            Text(stringResource(R.string.next_skipped), color = C.Dim, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Toggle(a.enabled) { on -> App.save(ctx) { alarms().upsert(a.copy(enabled = on, skipUntil = 0)) } }
                }
                if (a.enabled && a.days != 0 && nt != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(stringResource(R.string.skip_next), false) {
                            App.save(ctx) { alarms().upsert(a.copy(skipUntil = nt.toInstant().toEpochMilli())) }
                        }
                        if (a.skipUntil > 0) Pill(stringResource(R.string.undo_skip), false) { App.save(ctx) { alarms().upsert(a.copy(skipUntil = 0)) } }
                    }
                }
            }
        }
    }
    editing?.let { AlarmEditor(it) { editing = null } }
}

@Composable
private fun AlarmEditor(initial: Alarm, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var a by remember { mutableStateOf(initial) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val ringtone = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            a = a.copy(sound = uri?.toString())
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            a = a.copy(sound = uri.toString())
        }
    }
    val soundName = remember(a.sound) {
        if (a.sound == null) null
        else runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(a.sound))?.getTitle(ctx) }.getOrNull() ?: Uri.parse(a.sound).lastPathSegment
    }

    Sheet(onDismiss) {
        SheetTitle(stringResource(if (initial.id == 0L) R.string.new_alarm else R.string.edit_alarm))
        TimeWheel(a.hour * 60 + a.minute) { a = a.copy(hour = it / 60, minute = it % 60) }
        Field(a.label, { a = a.copy(label = it) }, stringResource(R.string.label))

        Label(stringResource(R.string.repeat))
        val presets = listOf(0, Days.WEEKDAYS, Days.WEEKEND, Days.ALL)
        PillRow(
            listOf(stringResource(R.string.once), stringResource(R.string.weekdays), stringResource(R.string.weekend), stringResource(R.string.every_day)),
            presets.indexOf(a.days), { a = a.copy(days = presets[it]) },
        )
        DayPicker(a.days) { a = a.copy(days = it) }
        if (a.days == 0) DateField(stringResource(R.string.on_date), a.date, { a = a.copy(date = it) }, clearable = true)
        else SettingRow(stringResource(R.string.skip_holidays), stringResource(R.string.skip_holidays_sub), a.skipHolidays) { a = a.copy(skipHolidays = it) }

        Label(stringResource(R.string.sound))
        ListRow(
            soundName ?: stringResource(R.string.default_sound), null,
            lead = { androidx.compose.material3.Icon(Icons.Rounded.MusicNote, null, tint = C.Text) },
            onClick = {
                ringtone.launch(
                    Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, a.sound?.let { Uri.parse(it) }),
                )
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.own_file), false) { file.launch(arrayOf("audio/*")) }
            if (a.sound != null) Pill(stringResource(R.string.use_default), false) { a = a.copy(sound = null) }
        }
        Stepper(stringResource(R.string.volume), a.volume, 10..100, 10, { "$it%" }) { a = a.copy(volume = it) }
        Stepper(stringResource(R.string.fade_in), a.rampSec, 0..120, 10, { if (it == 0) ctx.getString(R.string.off) else "${it}s" }) { a = a.copy(rampSec = it) }
        SettingRow(stringResource(R.string.vibrate), null, a.vibrate) { a = a.copy(vibrate = it) }
        SettingRow(stringResource(R.string.wake_check), stringResource(R.string.wake_check_sub), a.wakeCheck) { a = a.copy(wakeCheck = it) }

        Label(stringResource(R.string.snooze))
        Stepper(stringResource(R.string.snooze_length), a.snoozeMin, 1..30, 1, { ctx.getString(R.string.n_min, it) }) { a = a.copy(snoozeMin = it) }
        Stepper(stringResource(R.string.max_snoozes), a.maxSnoozes, 0..10, 1, { if (it == 0) "-" else "$it" }) { a = a.copy(maxSnoozes = it) }

        Label(stringResource(R.string.challenge))
        PillRow(listOf(stringResource(R.string.none), stringResource(R.string.math), stringResource(R.string.shake)), a.challenge, { a = a.copy(challenge = it) })
        if (a.challenge != 0) PillRow(
            listOf(stringResource(R.string.easy), stringResource(R.string.medium), stringResource(R.string.hard)),
            a.difficulty - 1, { a = a.copy(difficulty = it + 1) },
        )

        GhostBtn(stringResource(R.string.test_alarm), Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow) {
            val v = a.copy(enabled = a.enabled)
            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val id = AppDb.get(ctx).alarms().upsert(v)
                val saved = v.copy(id = if (v.id == 0L) id else v.id)
                a = saved
                com.cuda.routine.reminder.Sync.all(ctx.applicationContext)
                AlarmScheduler.test(ctx, saved)
            }
            Toast.makeText(ctx, ctx.getString(R.string.test_in_5), Toast.LENGTH_SHORT).show()
        }

        SheetActions(
            onSave = { val v = a.copy(enabled = true, skipUntil = 0); App.save(ctx) { alarms().upsert(v) }; onDismiss() },
            onDelete = if (a.id == 0L) null else ({
                val id = a.id
                App.save(ctx) { alarms().get(id)?.let { alarms().delete(it) } }
                AlarmScheduler.cancel(ctx, id)
                onDismiss()
            }),
        )
        Spacer(Modifier.width(1.dp))
    }
}
