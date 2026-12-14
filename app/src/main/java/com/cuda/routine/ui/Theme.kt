package com.cuda.routine.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.cuda.routine.data.TagColors

object C {
    val Bg = Color(0xFF000000)
    val Surface = Color(0xFF111111)
    val Surface2 = Color(0xFF1A1A1A)
    val Line = Color(0xFF222222)
    val Line2 = Color(0xFF333333)
    val Text = Color(0xFFFFFFFF)
    val Body = Color(0xFFE8E8E8)
    val Dim = Color(0xFF999999)
    val Faint = Color(0xFF666666)
    /** The one signal colour. Now, alarms, over limit. Never decoration. */
    val Red = Color(0xFFD71921)
    val Danger = Red
    val Good = Color(0xFF4A9E5C)
    val Warn = Color(0xFFD4A843)
}

fun tag(i: Int) = Color(TagColors[i.coerceIn(0, TagColors.size - 1)])

/**
 * One hue per feature. Every screen, tile and widget of a feature wears its hue, so you can tell
 * them apart at a glance. Red stays reserved for "now" and alarms going off.
 */
object Hue {
    val Alarm = Color(0xFFFFA94D)
    val Sleep = Color(0xFF9D8CFF)
    val Steps = Color(0xFF69DB7C)
    val Focus = Color(0xFFFF8787)
    val Habit = Color(0xFFFFD43B)
    val School = Color(0xFF4DABF7)
    val Screen = Color(0xFFF783AC)
    val Water = Color(0xFF3BC9DB)
    val Todo = Color(0xFFE9ECEF)
    val Calendar = Color(0xFF74C0FC)
    val Week = Color(0xFFB197FC)
    val Place = Color(0xFF63E6BE)
    val Blocker = Color(0xFFADB5BD)
    val Stats = Color(0xFFFFC078)
    val Clock = Color(0xFFDEE2E6)
    val Exam = Color(0xFFFF922B)
    val Grade = Color(0xFF94D82D)

    fun of(route: String): Color = when (route) {
        "alarms", "alarm" -> Alarm
        "sleep", "bedtime", "nap" -> Sleep
        "steps" -> Steps
        "focus" -> Focus
        "habits" -> Habit
        "school", "subjects", "periods", "lesson", "holidays", "homework" -> School
        "exams", "exam" -> Exam
        "grades" -> Grade
        "screentime" -> Screen
        "journal" -> Water
        "todos", "todo" -> Todo
        "calendar", "event" -> Calendar
        "week", "routine" -> Week
        "places" -> Place
        "blocker" -> Blocker
        "stats", "briefing" -> Stats
        "clock" -> Clock
        else -> C.Text
    }
}

/** A hue laid over black at low strength, for tinted surfaces that stay OLED-dark. */
fun Color.wash(a: Float = 0.10f) = copy(alpha = a)

private val Sans = FontFamily.SansSerif
val Mono = FontFamily.Monospace

val AppType = Typography(
    displayLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 64.sp, letterSpacing = (-3).sp, lineHeight = 66.sp),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 44.sp, letterSpacing = (-2).sp, lineHeight = 48.sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-1.2).sp, lineHeight = 38.sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, letterSpacing = (-0.5).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-0.2).sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelSmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 11.sp, letterSpacing = 1.2.sp),
    labelMedium = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 13.sp, letterSpacing = 0.6.sp),
)

private val Scheme = darkColorScheme(
    primary = C.Text, onPrimary = C.Bg,
    secondary = C.Text, onSecondary = C.Bg,
    background = C.Bg, onBackground = C.Text,
    surface = C.Surface, onSurface = C.Text,
    surfaceVariant = C.Surface2, onSurfaceVariant = C.Dim,
    surfaceContainer = C.Surface, surfaceContainerHigh = C.Surface2, surfaceContainerHighest = C.Surface2,
    surfaceContainerLow = C.Surface, surfaceContainerLowest = C.Bg,
    outline = C.Line2, outlineVariant = C.Line,
    error = C.Danger, primaryContainer = C.Surface2, onPrimaryContainer = C.Text,
    secondaryContainer = C.Surface2, onSecondaryContainer = C.Text,
    tertiary = C.Text, onTertiary = C.Bg,
)

@Composable
fun RoutineTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = AppType) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides C.Text, content = content)
    }
}
