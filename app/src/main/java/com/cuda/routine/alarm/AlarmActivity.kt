package com.cuda.routine.alarm

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuda.routine.R
import com.cuda.routine.ui.Btn
import com.cuda.routine.ui.C
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.Hx
import com.cuda.routine.ui.RoutineTheme
import com.cuda.routine.ui.press
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.sqrt
import kotlin.random.Random

/** Full-screen ringing screen, shown over the lock screen. */
class AlarmActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
        )
        enableEdgeToEdge()
        setContent {
            RoutineTheme {
                val state by AlarmService.ringing.collectAsState()
                var seen by remember { mutableStateOf(false) }
                LaunchedEffect(state) {
                    if (state != null) seen = true
                    else { if (seen) finish() else { delay(4000); if (AlarmService.ringing.value == null) finish() } }
                }
                state?.let { st ->
                    RingScreen(st) {
                        // Stopped for real: show the morning briefing once the phone is unlocked.
                        AlarmService.dismiss(this@AlarmActivity)
                        if (!st.isTimer) runCatching {
                            startActivity(android.content.Intent(this@AlarmActivity, com.cuda.routine.ui.MainActivity::class.java)
                                .putExtra("tab", "briefing").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                } ?: Box(Modifier.fillMaxSize().background(C.Bg))
            }
        }
    }
}

@Composable
private fun RingScreen(s: RingState, onStop: () -> Unit) {
    val ctx = LocalContext.current
    var solving by remember(s.id) { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); delay(1000) } }
    val pulse = rememberInfiniteTransition(label = "pulse")
    val sc by pulse.animateFloat(1f, 1.08f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "sc")

    Box(Modifier.fillMaxSize().background(C.Bg)) {
    if (!solving) DotSunrise(Modifier.fillMaxSize())
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(40.dp))
        Text(s.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = C.Dim)
        Spacer(Modifier.height(20.dp))
        com.cuda.routine.ui.DotText(com.cuda.routine.data.fmtTime(now.hour * 60 + now.minute), dot = 8.dp, modifier = Modifier.scale(if (solving) 0.8f else sc * 0.96f))
        Spacer(Modifier.weight(1f))
        if (solving) {
            when (s.challenge) {
                1 -> MathChallenge(s.difficulty) { onStop() }
                2 -> ShakeChallenge(s.difficulty) { onStop() }
            }
            Spacer(Modifier.weight(1f))
        } else {
            if (s.canSnooze) {
                Box(
                    Modifier.size(180.dp).clip(CircleShape).border(1.dp, C.Line2, CircleShape).press(haptic = Hx.CONFIRM) { AlarmService.snooze(ctx) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.snooze), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.n_min, s.snoozeMin), color = C.Dim)
                    }
                }
                Spacer(Modifier.height(40.dp))
            }
            Btn(
                stringResource(if (s.isTimer) R.string.stop else if (s.challenge == 0) R.string.dismiss else R.string.solve_to_stop),
                Modifier.fillMaxWidth().height(64.dp),
            ) { if (s.challenge == 0) onStop() else solving = true }
            Spacer(Modifier.height(16.dp))
        }
    }
}
}

@Composable
private fun MathChallenge(difficulty: Int, onDone: () -> Unit) {
    val total = difficulty + 1
    var solved by remember { mutableIntStateOf(0) }
    fun make(): Pair<String, Int> {
        val r = Random
        return when (difficulty) {
            1 -> { val a = r.nextInt(5, 30); val b = r.nextInt(5, 30); "$a + $b" to a + b }
            2 -> { val a = r.nextInt(11, 40); val b = r.nextInt(3, 10); val c = r.nextInt(10, 60); "$a x $b + $c" to a * b + c }
            else -> { val a = r.nextInt(13, 50); val b = r.nextInt(11, 30); val c = r.nextInt(50, 300); "$a x $b - $c" to a * b - c }
        }
    }
    var q by remember { mutableStateOf(make()) }
    var input by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { solved / total.toFloat() }, color = C.Text, trackColor = C.Line, gapSize = 0.dp, drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.height(20.dp))
        Text(q.first, style = MaterialTheme.typography.displayMedium)
        Text(
            input.ifEmpty { "?" }, style = MaterialTheme.typography.headlineLarge,
            color = if (wrong) C.Danger else C.Text, modifier = Modifier.padding(vertical = 12.dp),
        )
        val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "-", "0", "<")
        keys.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.weight(1f).aspectRatio(2.2f).clip(RoundedCornerShape(18.dp)).background(C.Surface2)
                            .press(haptic = Hx.TAP) {
                                wrong = false
                                input = when (k) { "<" -> input.dropLast(1); "-" -> if (input.startsWith("-")) input.drop(1) else "-$input"; else -> (input + k).take(6) }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text(k, style = MaterialTheme.typography.headlineSmall) }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Btn(stringResource(R.string.check), Modifier.fillMaxWidth()) {
            if (input.toIntOrNull() == q.second) {
                solved++
                if (solved >= total) onDone() else { q = make(); input = "" }
            } else { wrong = true; input = "" }
        }
    }
}

@Composable
private fun ShakeChallenge(difficulty: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val goal = when (difficulty) { 1 -> 15; 2 -> 30; else -> 50 }
    var count by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var last = 0L
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2]) / SensorManager.GRAVITY_EARTH
                val t = System.currentTimeMillis()
                if (g > 2.2f && t - last > 250) {
                    last = t; count++
                    if (count >= goal) onDone()
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (acc != null) sm.registerListener(l, acc, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm.unregisterListener(l) }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.shake_it), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        Text("${(goal - count).coerceAtLeast(0)}", style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { count / goal.toFloat() }, color = C.Text, trackColor = C.Line, gapSize = 0.dp, drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
        )
        // Only for phones without an accelerometer, so the alarm can still be stopped.
        val hasSensor = remember { ctx.getSystemService(SensorManager::class.java).getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null }
        if (!hasSensor) {
            Spacer(Modifier.height(24.dp))
            GhostBtn(stringResource(R.string.no_sensor_fallback)) { count = (count + 1).coerceAtMost(goal); if (count >= goal) onDone() }
        }
    }
}


/** A sunrise drawn with dots: they light up from the bottom while the alarm rings. */
@Composable
private fun DotSunrise(modifier: Modifier) {
    val t = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(45_000, easing = androidx.compose.animation.core.LinearEasing)) }
    val breathe = rememberInfiniteTransition(label = "sun")
    val b by breathe.animateFloat(0.85f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "b")
    androidx.compose.foundation.Canvas(modifier) {
        val step = 18.dp.toPx()
        val r = 2.2.dp.toPx()
        val cx = size.width / 2f
        val cy = size.height * 1.05f
        val reach = size.height * (0.25f + 0.55f * t.value)
        var y = size.height - step / 2
        while (y > 0) {
            var x = step / 2
            while (x < size.width) {
                val d = kotlin.math.hypot(x - cx, y - cy)
                val k = (1f - d / reach).coerceIn(0f, 1f)
                if (k > 0f) drawCircle(
                    if (k > 0.82f) C.Red.copy(alpha = k * b) else C.Text.copy(alpha = k * 0.35f * b),
                    r * (0.6f + k), androidx.compose.ui.geometry.Offset(x, y),
                )
                x += step
            }
            y -= step
        }
    }
}
