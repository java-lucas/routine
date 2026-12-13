package com.cuda.routine.ui

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 5x7 dot-matrix glyphs. Each row is 5 bits, top row first. */
object DotFont {
    private val g = mapOf(
        '0' to "01110 10001 10011 10101 11001 10001 01110", '1' to "00100 01100 00100 00100 00100 00100 01110",
        '2' to "01110 10001 00001 00010 00100 01000 11111", '3' to "11110 00001 00001 01110 00001 00001 11110",
        '4' to "00010 00110 01010 10010 11111 00010 00010", '5' to "11111 10000 11110 00001 00001 10001 01110",
        '6' to "00110 01000 10000 11110 10001 10001 01110", '7' to "11111 00001 00010 00100 01000 01000 01000",
        '8' to "01110 10001 10001 01110 10001 10001 01110", '9' to "01110 10001 10001 01111 00001 00010 01100",
        ':' to "0 1 0 0 0 1 0", '.' to "0 0 0 0 0 0 1", '-' to "000 000 000 111 000 000 000", ' ' to "00 00 00 00 00 00 00",
        '%' to "11001 11010 00010 00100 01000 01011 10011", '/' to "00001 00010 00010 00100 01000 01000 10000",
        'A' to "01110 10001 10001 11111 10001 10001 10001", 'B' to "11110 10001 10001 11110 10001 10001 11110",
        'C' to "01110 10001 10000 10000 10000 10001 01110", 'D' to "11110 10001 10001 10001 10001 10001 11110",
        'E' to "11111 10000 10000 11110 10000 10000 11111", 'F' to "11111 10000 10000 11110 10000 10000 10000",
        'G' to "01110 10001 10000 10111 10001 10001 01111", 'H' to "10001 10001 10001 11111 10001 10001 10001",
        'I' to "111 010 010 010 010 010 111", 'J' to "00111 00010 00010 00010 00010 10010 01100",
        'K' to "10001 10010 10100 11000 10100 10010 10001", 'L' to "10000 10000 10000 10000 10000 10000 11111",
        'M' to "10001 11011 10101 10101 10001 10001 10001", 'N' to "10001 10001 11001 10101 10011 10001 10001",
        'O' to "01110 10001 10001 10001 10001 10001 01110", 'P' to "11110 10001 10001 11110 10000 10000 10000",
        'Q' to "01110 10001 10001 10001 10101 10010 01101", 'R' to "11110 10001 10001 11110 10100 10010 10001",
        'S' to "01111 10000 10000 01110 00001 00001 11110", 'T' to "11111 00100 00100 00100 00100 00100 00100",
        'U' to "10001 10001 10001 10001 10001 10001 01110", 'V' to "10001 10001 10001 10001 10001 01010 00100",
        'W' to "10001 10001 10001 10101 10101 10101 01010", 'X' to "10001 10001 01010 00100 01010 10001 10001",
        'Y' to "10001 10001 01010 00100 00100 00100 00100", 'Z' to "11111 00001 00010 00100 01000 10000 11111",
    ).mapValues { (_, v) -> v.split(' ') }

    /** Lit dots as (column, row) for a whole string, plus the total width in columns. */
    fun layout(text: String): Pair<List<Pair<Int, Int>>, Int> {
        val out = mutableListOf<Pair<Int, Int>>()
        var x = 0
        text.uppercase().forEach { ch ->
            val rows = g[ch] ?: g[' ']!!
            rows.forEachIndexed { r, row -> row.forEachIndexed { c, b -> if (b == '1') out += (x + c) to r } }
            x += rows[0].length + 1
        }
        return out to (x - 1).coerceAtLeast(0)
    }

    /** Draws text as round dots onto a bitmap, for widgets. Unlit dots are drawn faint. */
    fun bitmap(text: String, dotPx: Int, color: Int, faint: Int? = 0x1AFFFFFF): Bitmap {
        val (lit, w) = layout(text)
        val step = dotPx * 1.45f
        val bmp = Bitmap.createBitmap((w * step + dotPx).toInt().coerceAtLeast(1), (7 * step).toInt(), Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val on = lit.toHashSet()
        for (x in 0 until w) for (y in 0 until 7) {
            val isOn = (x to y) in on
            if (!isOn && faint == null) continue
            p.color = if (isOn) color else faint!!
            c.drawCircle(x * step + dotPx / 2f, y * step + dotPx / 2f, if (isOn) dotPx / 2f else dotPx / 3.2f, p)
        }
        return bmp
    }
}

/**
 * Text drawn as dot-matrix, Nothing style. Dots light up left to right when the text changes.
 */
@Composable
fun DotText(text: String, modifier: Modifier = Modifier, dot: Dp = 6.dp, color: Color = C.Text, faint: Boolean = true, animate: Boolean = true) {
    val (lit, w) = remember(text) { DotFont.layout(text) }
    val sweep = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(text) { if (animate) { sweep.snapTo(0f); sweep.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) } }
    val step = dot * 1.45f
    val on = remember(lit) { lit.toHashSet() }
    Canvas(modifier.size(step * w + dot, step * 7)) {
        val d = dot.toPx(); val s = step.toPx()
        for (x in 0 until w) for (y in 0 until 7) {
            val isOn = (x to y) in on
            if (!isOn && !faint) continue
            val reveal = ((sweep.value * (w + 6)) - x).coerceIn(0f, 1f)
            if (isOn) drawCircle(color.copy(alpha = 0.15f + 0.85f * reveal), d / 2f, Offset(x * s + d / 2f, y * s + d / 2f))
            else drawCircle(C.Surface2, d / 3.2f, Offset(x * s + d / 2f, y * s + d / 2f))
        }
    }
}

/** A ring made of dots that fill up to [progress]. The last lit dot can be red. */
@Composable
fun DotRing(progress: Float, modifier: Modifier = Modifier, size: Dp = 120.dp, dots: Int = 40, color: Color = C.Text, accentEnd: Boolean = false) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(progress) { anim.animateTo(progress.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing)) }
    val dotR = with(LocalDensity.current) { (size / dots * 1.1f).toPx() }
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f - dotR * 1.5f
        val lit = (anim.value * dots).toInt()
        for (i in 0 until dots) {
            val a = -PI / 2 + 2 * PI * i / dots
            val c = when {
                i < lit && accentEnd && i == lit - 1 -> C.Red
                i < lit -> color
                else -> C.Line2
            }
            drawCircle(c, dotR, Offset(center.x + (r * cos(a)).toFloat(), center.y + (r * sin(a)).toFloat()))
        }
    }
}
