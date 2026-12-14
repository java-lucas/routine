package com.cuda.routine.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.cuda.routine.R
import com.cuda.routine.ui.screens.AlarmsScreen
import com.cuda.routine.ui.screens.CalendarScreen
import com.cuda.routine.ui.screens.ClockScreen
import com.cuda.routine.ui.screens.ExamsScreen
import com.cuda.routine.ui.screens.FocusScreen
import com.cuda.routine.ui.screens.GradesScreen
import com.cuda.routine.ui.screens.HabitsScreen
import com.cuda.routine.ui.screens.HolidaysScreen
import com.cuda.routine.ui.screens.HomeworkScreen
import com.cuda.routine.ui.screens.MoreScreen
import com.cuda.routine.ui.screens.PeriodsScreen
import com.cuda.routine.ui.screens.SchoolScreen
import com.cuda.routine.ui.screens.SearchScreen
import com.cuda.routine.ui.screens.SettingsScreen
import com.cuda.routine.ui.screens.SleepScreen
import com.cuda.routine.ui.screens.StepsScreen
import com.cuda.routine.ui.screens.ScreenTimeScreen
import com.cuda.routine.ui.screens.JournalScreen
import com.cuda.routine.ui.screens.BlockerScreen
import com.cuda.routine.ui.screens.PlacesScreen
import com.cuda.routine.ui.screens.BriefingScreen
import com.cuda.routine.ui.screens.StatsScreen
import com.cuda.routine.ui.screens.SubjectsScreen
import com.cuda.routine.ui.screens.TodayScreen
import com.cuda.routine.ui.screens.TodosScreen
import com.cuda.routine.ui.screens.WeekScreen

/** Simple back stack. The first entry is always one of the bottom tabs. */
class Nav {
    val stack = mutableStateListOf("today")
    val current get() = stack.last()
    val tab get() = stack.first()
    fun go(route: String) { if (current != route) stack.add(route) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun tab(t: String) { stack.clear(); stack.add(t) }
}

val Tabs = listOf("today", "week", "calendar", "school", "alarms")

class MainActivity : AppCompatActivity() {
    private val nav = Nav()
    private val pendingTab = mutableStateOf<String?>(null)

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        savedInstanceState?.getStringArrayList("stack")?.let { if (it.isNotEmpty()) { nav.stack.clear(); nav.stack.addAll(it) } }
        handle(intent)
        setContent { RoutineTheme { Root(nav) } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("stack", ArrayList(nav.stack))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        when (val t = i?.getStringExtra("tab")) {
            null -> {}
            "event" -> nav.tab("calendar")
            "routine" -> nav.tab("week")
            "lesson" -> nav.tab("school")
            "homework" -> { nav.tab("school"); nav.go("homework") }
            "exam" -> { nav.tab("school"); nav.go("exams") }
            "todo" -> { nav.tab("today"); nav.go("todos") }
            "bedtime" -> { nav.tab("today"); nav.go("sleep") }
            "steps", "screentime", "blocker", "places", "journal", "briefing", "focus", "habits", "todos", "clock", "sleep", "stats" -> { nav.tab("today"); nav.go(t) }
            "exams", "grades" -> { nav.tab("school"); nav.go(t) }
            "nap" -> nav.tab("alarms")
            else -> if (t in Tabs) nav.tab(t)
        }
    }
}

@Composable
fun Root(nav: Nav) {
    BackHandler(enabled = nav.stack.size > 1) { nav.back() }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        AnimatedContent(
            targetState = nav.current,
            transitionSpec = {
                val tabSwitch = initialState in Tabs && targetState in Tabs
                if (tabSwitch) fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                else {
                    val forward = nav.stack.size > 1 && targetState == nav.current && targetState !in Tabs
                    (slideInHorizontally(tween(320)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(320)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(180)))
                }
            },
            label = "nav",
        ) { route ->
            androidx.compose.runtime.CompositionLocalProvider(LocalBarInset provides if (route in Tabs) 76.dp else 0.dp) { Screen(route, nav) }
        }

        AnimatedVisibility(
            visible = nav.current in Tabs,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) { BottomBar(nav) }
    }
}

@Composable
private fun Screen(route: String, nav: Nav) {
    val back: () -> Unit = { nav.back() }
    when (route) {
        "today" -> TodayScreen(nav)
        "week" -> WeekScreen()
        "calendar" -> CalendarScreen()
        "school" -> SchoolScreen(nav)
        "alarms" -> AlarmsScreen()
        "more" -> MoreScreen(nav)
        "todos" -> TodosScreen(back)
        "homework" -> HomeworkScreen(back)
        "exams" -> ExamsScreen(back)
        "grades" -> GradesScreen(back)
        "habits" -> HabitsScreen(back)
        "focus" -> FocusScreen(back)
        "clock" -> ClockScreen(back)
        "sleep" -> SleepScreen(back)
        "stats" -> StatsScreen(back)
        "search" -> SearchScreen(back, nav)
        "settings" -> SettingsScreen(back, nav)
        "holidays" -> HolidaysScreen(back)
        "subjects" -> SubjectsScreen(back)
        "periods" -> PeriodsScreen(back)
        "steps" -> StepsScreen(back)
        "screentime" -> ScreenTimeScreen(back)
        "journal" -> JournalScreen(back)
        "blocker" -> BlockerScreen(back)
        "places" -> PlacesScreen(back)
        "briefing" -> BriefingScreen(back, nav)
        else -> TodayScreen(nav)
    }
}

@Composable
private fun BottomBar(nav: Nav) {
    val items: List<Triple<String, ImageVector, Int>> = listOf(
        Triple("today", Icons.Rounded.Today, R.string.tab_today),
        Triple("week", Icons.Rounded.ViewWeek, R.string.tab_week),
        Triple("calendar", Icons.Rounded.CalendarMonth, R.string.tab_calendar),
        Triple("school", Icons.Rounded.School, R.string.tab_school),
        Triple("alarms", Icons.Rounded.Alarm, R.string.tab_alarms),
    )
    Column(Modifier.fillMaxWidth().background(C.Bg)) {
        Divider()
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            items.forEach { (route, icon, label) ->
                val sel = nav.tab == route
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).press(haptic = Hx.TICK) { nav.tab(route) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.width(56.dp).height(30.dp).clip(RoundedCornerShape(50))
                            .background(if (sel) C.Text else C.Bg),
                        contentAlignment = Alignment.Center,
                    ) { Icon(icon, null, tint = if (sel) C.Bg else C.Dim, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(label), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified), color = if (sel) C.Text else C.Dim, maxLines = 1)
                }
            }
        }
    }
}
