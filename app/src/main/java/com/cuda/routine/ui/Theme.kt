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
    val Surface = Color(0xFF0C0C0C)
    val Surface2 = Color(0xFF161616)
    val Line = Color(0xFF1F1F1F)
    val Line2 = Color(0xFF2E2E2E)
    val Text = Color(0xFFFFFFFF)
    val Dim = Color(0xFF8C8C8C)
    val Faint = Color(0xFF555555)
    val Danger = Color(0xFFFF6B6B)
}

fun tag(i: Int) = Color(TagColors[i.coerceIn(0, TagColors.size - 1)])

private val Sans = FontFamily.SansSerif

val AppType = Typography(
    displayLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 64.sp, letterSpacing = (-3).sp, lineHeight = 66.sp),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 44.sp, letterSpacing = (-2).sp, lineHeight = 48.sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-1.2).sp, lineHeight = 38.sp),
    headlineSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, letterSpacing = (-0.5).sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-0.2).sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 1.6.sp),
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
