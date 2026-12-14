package com.cuda.routine.ui.screens

import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import android.Manifest
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.AppLimit
import com.cuda.routine.data.DayLog
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.date
import com.cuda.routine.data.today
import com.cuda.routine.track.ScreenTime
import com.cuda.routine.track.Steps
import com.cuda.routine.ui.Btn
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.DotRing
import com.cuda.routine.ui.DotText
import com.cuda.routine.ui.Empty
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.Hx
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.SegBar
import com.cuda.routine.ui.Stat
import com.cuda.routine.ui.Stepper
import com.cuda.routine.ui.appear
import com.cuda.routine.ui.press
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun StepsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val days by db().track().days().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(Steps.permitted(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val todayLog = days.firstOrNull { it.date == today().toEpochDay() }
    var live by remember { mutableIntStateOf(-1) }
    val steps = if (live >= 0) live else todayLog?.steps ?: 0

    // Live count while the screen is open.
    DisposableEffect(allowed) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { val t = e.values[0].toLong(); scope.launch { live = withContext(Dispatchers.IO) { Steps.record(ctx, t) } } }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (allowed && sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }

    Page(accent = Hue.Steps, title = stringResource(R.string.steps), onBack = back) {
        if (!Steps.available(ctx)) item { Empty(stringResource(R.string.no_step_sensor), icon = Icons.AutoMirrored.Rounded.DirectionsWalk, accent = com.cuda.routine.ui.Hue.Steps) }
        else if (!allowed) item {
            Card(Modifier.padding(bottom = 16.dp)) {
                Text(stringResource(R.string.steps_perm), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Btn(stringResource(R.string.allow)) { if (Build.VERSION.SDK_INT >= 29) ask.launch(Manifest.permission.ACTIVITY_RECOGNITION) }
            }
        }
        item {
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).appear(), contentAlignment = Alignment.Center) {
                DotRing(steps.toFloat() / Prefs.stepGoal, size = 260.dp, dots = 48, accentEnd = true)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DotText(if (steps >= 100_000) "${steps / 1000}K" else "$steps", dot = 5.dp)
                    Spacer(Modifier.height(8.dp))
                    Label("/ ${Prefs.stepGoal}")
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).appear(1)) {
                Stat(String.format(Locale.getDefault(), "%.1f", Steps.km(steps)), "km", Modifier.weight(1f))
                Stat("${Steps.kcal(steps)}", "kcal", Modifier.weight(1f))
                Stat("${(steps * 100 / Prefs.stepGoal.coerceAtLeast(1))}%", stringResource(R.string.of_goal), Modifier.weight(1f))
            }
        }
        item { Stepper(stringResource(R.string.daily_goal), Prefs.stepGoal, 1000..40000, 500) { Prefs.stepGoal = it } }
        item {
            Label(stringResource(R.string.last_7_days), Modifier.padding(top = 20.dp, bottom = 10.dp))
            val week = (6 downTo 0).map { today().minusDays(it.toLong()) }
            val map = days.associateBy { it.date }
            BarChart(week.map { (map[it.toEpochDay()]?.steps ?: 0).toFloat() }, week.map { dayShort(it.dayOfWeek.value).take(2) }, Prefs.stepGoal.toFloat())
        }
        val hits = days.count { it.steps >= Prefs.stepGoal }
        item { Text(stringResource(R.string.goal_days, hits), color = C.Dim, modifier = Modifier.padding(top = 16.dp)) }
    }
}

@Composable
fun ScreenTimeScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val limits by db().track().limits().collectAsState(emptyList())
    var tick by remember { mutableIntStateOf(0) }
    val allowed by produceState(ScreenTime.permitted(ctx), tick) { value = ScreenTime.permitted(ctx) }
    val day by produceState<ScreenTime.Day?>(null, allowed, tick) { value = if (allowed) withContext(Dispatchers.IO) { ScreenTime.day(ctx, today()) } else null }
    val week by produceState<List<Long>>(emptyList(), allowed) {
        value = if (allowed) withContext(Dispatchers.IO) { (6 downTo 0).map { ScreenTime.day(ctx, today().minusDays(it.toLong())).totalMs } } else emptyList()
    }
    var limitFor by remember { mutableStateOf<ScreenTime.AppUse?>(null) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); tick++ } }

    Page(accent = Hue.Screen, title = stringResource(R.string.screen_time), onBack = back) {
        if (!allowed) {
            item {
                Card {
                    Text(stringResource(R.string.usage_perm), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.usage_perm_text), color = C.Dim, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(12.dp))
                    Btn(stringResource(R.string.open_settings)) { ctx.startActivity(ScreenTime.settingsIntent(ctx)); tick++ }
                }
            }
            return@Page
        }
        val d = day ?: run { item { Label("[LOADING]") }; return@Page }
        val over = d.totalMs > Prefs.screenGoalMin * 60_000L
        item {
            Column(Modifier.appear()) {
                Label(stringResource(R.string.today))
                Spacer(Modifier.height(12.dp))
                DotText(ScreenTime.fmt(d.totalMs).replace(" ", ""), dot = 6.dp, color = if (over) C.Red else C.Text)
                Spacer(Modifier.height(14.dp))
                SegBar(d.totalMs / (Prefs.screenGoalMin * 60_000f), over = over)
                Spacer(Modifier.height(8.dp))
                Row {
                    Label(stringResource(R.string.goal_x, ScreenTime.fmt(Prefs.screenGoalMin * 60_000L)), Modifier.weight(1f))
                    Label(stringResource(R.string.unlocks_x, d.unlocks))
                }
            }
        }
        item { Stepper(stringResource(R.string.daily_goal), Prefs.screenGoalMin, 15..720, 15, { ScreenTime.fmt(it * 60_000L) }) { Prefs.screenGoalMin = it } }
        if (week.isNotEmpty()) item {
            Label(stringResource(R.string.last_7_days), Modifier.padding(top = 20.dp, bottom = 10.dp))
            val days = (6 downTo 0).map { today().minusDays(it.toLong()) }
            BarChart(week.map { it / 60_000f }, days.map { dayShort(it.dayOfWeek.value).take(2) }, Prefs.screenGoalMin.toFloat())
        }
        item { Label(stringResource(R.string.apps), Modifier.padding(top = 24.dp, bottom = 4.dp)) }
        val lim = limits.associateBy { it.pkg }
        itemsIndexed(d.apps.take(30), key = { _, a -> a.pkg }) { i, a ->
            val l = lim[a.pkg]
            val bmp = remember(a.pkg) { ScreenTime.icon(ctx, a.pkg)?.toBitmap(96, 96)?.asImageBitmap() }
            ListRow(
                a.label,
                if (l != null) stringResource(R.string.limit_x, ScreenTime.fmt(l.minutes * 60_000L)) else null,
                modifier = Modifier.appear(i),
                lead = { if (bmp != null) Image(bmp, null, Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))) else Box(Modifier.size(32.dp)) },
                trail = { Text(ScreenTime.fmt(a.ms), style = MaterialTheme.typography.labelMedium, color = if (l != null && a.ms > l.minutes * 60_000L) C.Red else C.Dim) },
                onClick = { limitFor = a },
            )
        }
    }

    limitFor?.let { a ->
        val cur = limits.firstOrNull { it.pkg == a.pkg }
        var min by remember(a.pkg) { mutableIntStateOf(cur?.minutes ?: 60) }
        AlertDialog(
            onDismissRequest = { limitFor = null },
            containerColor = C.Surface,
            title = { Text(a.label) },
            text = {
                Column {
                    Text(stringResource(R.string.limit_explain), color = C.Dim)
                    Spacer(Modifier.height(12.dp))
                    Stepper(stringResource(R.string.per_day), min, 5..600, 5, { ScreenTime.fmt(it * 60_000L) }) { min = it }
                }
            },
            confirmButton = { TextButton(onClick = { App.save(ctx) { track().upsertLimit(AppLimit(a.pkg, min)) }; limitFor = null }) { Text(stringResource(R.string.save), color = C.Text) } },
            dismissButton = {
                TextButton(onClick = { if (cur != null) App.save(ctx) { track().deleteLimit(cur) }; limitFor = null }) {
                    Text(stringResource(if (cur != null) R.string.remove_limit else R.string.cancel), color = C.Dim)
                }
            },
        )
    }
}

/** Water, mood and one line about the day. */
@Composable
fun JournalScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val days by db().track().days().collectAsState(emptyList())
    val key = today().toEpochDay()
    val d = days.firstOrNull { it.date == key } ?: DayLog(key)
    var note by remember(d.date) { mutableStateOf(d.note) }
    val moods = listOf(R.string.mood_0, R.string.mood_1, R.string.mood_2, R.string.mood_3, R.string.mood_4)
    fun save(x: DayLog) = App.save(ctx) { track().upsertDay(x) }

    Page(accent = Hue.Water, title = stringResource(R.string.journal), onBack = back) {
        item { Label(stringResource(R.string.water), Modifier.padding(bottom = 12.dp)) }
        item {
            Row(Modifier.fillMaxWidth().appear(), verticalAlignment = Alignment.CenterVertically) {
                DotText("${d.water}/${Prefs.waterGoal}", dot = 5.dp, modifier = Modifier.weight(1f))
                com.cuda.routine.ui.IconBtn(Icons.Rounded.Remove) { save(d.copy(water = (d.water - 1).coerceAtLeast(0))) }
                Spacer(Modifier.width(10.dp))
                com.cuda.routine.ui.IconBtn(Icons.Rounded.Add, filled = true) { save(d.copy(water = d.water + 1)) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(Prefs.waterGoal.coerceAtMost(12)) { i ->
                    Icon(Icons.Outlined.WaterDrop, null, tint = if (i < d.water) C.Text else C.Line2, modifier = Modifier.size(24.dp))
                }
            }
        }
        item { Stepper(stringResource(R.string.glasses_goal), Prefs.waterGoal, 1..16) { Prefs.waterGoal = it } }
        item { Label(stringResource(R.string.mood), Modifier.padding(top = 24.dp, bottom = 12.dp)) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                moods.forEachIndexed { i, r ->
                    val on = d.mood == i
                    Column(Modifier.press(haptic = Hx.TICK) { save(d.copy(mood = if (on) -1 else i)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(if (on) C.Text else C.Bg).border(1.dp, if (on) C.Text else C.Line2, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { DotText("${i + 1}", dot = 3.dp, color = if (on) C.Bg else C.Text, faint = false, animate = false) }
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(r), style = MaterialTheme.typography.labelSmall, color = if (on) C.Text else C.Dim)
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            Field(note, { note = it; save(d.copy(note = it)) }, stringResource(R.string.one_line), singleLine = false)
        }
        val past = days.filter { it.date != key && (it.note.isNotBlank() || it.mood >= 0) }.take(30)
        if (past.isNotEmpty()) item { Label(stringResource(R.string.earlier), Modifier.padding(top = 24.dp, bottom = 4.dp)) }
        itemsIndexed(past, key = { _, it -> it.date }) { i, p ->
            ListRow(
                fmtDate(p.date.date()), listOfNotNull(if (p.mood >= 0) ctx.getString(moods[p.mood]) else null, p.note.ifBlank { null }).joinToString("  /  "),
                modifier = Modifier.appear(i),
            )
        }
    }
}
