package com.cuda.routine.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuda.routine.R
import com.cuda.routine.data.Days
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.TagColors
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.fmtDate
import com.cuda.routine.data.date
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalDate

/** Height taken by the bottom tab bar on tab screens. */
val LocalBarInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

@Composable
fun rememberHaptic(): (Int) -> Unit {
    val view = LocalView.current
    return remember(view) { { type: Int -> if (Prefs.haptics) view.performHapticFeedback(type) } }
}

object Hx {
    const val TAP = HapticFeedbackConstants.VIRTUAL_KEY
    const val TICK = HapticFeedbackConstants.CLOCK_TICK
    const val LONG = HapticFeedbackConstants.LONG_PRESS
    val CONFIRM = if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
}

/** Pressable modifier with a subtle spring scale and haptic tick. */
@Composable
fun Modifier.press(enabled: Boolean = true, haptic: Int = Hx.TAP, onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.97f else 1f, androidx.compose.animation.core.tween(if (pressed) 90 else 200, easing = androidx.compose.animation.core.FastOutSlowInEasing), label = "press")
    val h = rememberHaptic()
    return this.scale(s).clickable(src, null, enabled) { h(haptic); onClick() }
}

@Composable
fun Btn(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, color: Color = C.Text, onClick: () -> Unit) {
    Row(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) color else C.Surface2)
            .press(enabled, Hx.CONFIRM, onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, tint = if (enabled) C.Bg else C.Faint, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = if (enabled) C.Bg else C.Faint, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun GhostBtn(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = C.Text, onClick: () -> Unit) {
    Row(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .border(1.dp, if (color == C.Text) C.Line2 else color.wash(0.45f), RoundedCornerShape(50))
            .press(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun IconBtn(icon: ImageVector, desc: String? = null, modifier: Modifier = Modifier, filled: Boolean = false, size: Dp = 44.dp, onClick: () -> Unit) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .then(if (filled) Modifier.background(C.Text) else Modifier.border(1.dp, C.Line2, CircleShape))
            .press(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (filled) C.Bg else C.Text, modifier = Modifier.size(size * 0.48f)) }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: Dp = 18.dp, accent: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.Surface)
            .then(if (accent != null) Modifier.background(accent.wash(0.09f)) else Modifier)
            .border(1.dp, accent?.wash(0.28f) ?: C.Line, shape)
            .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)
            .padding(pad),
        content = content,
    )
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = C.Dim, modifier = modifier)
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Divider() = HorizontalDivider(color = C.Line, thickness = 1.dp)

@Composable
fun ListRow(
    title: String,
    sub: String? = null,
    modifier: Modifier = Modifier,
    color: Color? = null,
    lead: (@Composable () -> Unit)? = null,
    strike: Boolean = false,
    trail: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier)
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) { lead(); Spacer(Modifier.width(14.dp)) }
        else if (color != null) { Dot(color); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) {
            Text(
                title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (strike) C.Faint else C.Text,
                textDecoration = if (strike) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
            )
            if (!sub.isNullOrBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = C.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trail != null) { Spacer(Modifier.width(10.dp)); trail() }
    }
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    val h = rememberHaptic()
    Switch(
        checked = checked,
        onCheckedChange = { h(Hx.TICK); onChange(it) },
        colors = SwitchDefaults.colors(
            checkedThumbColor = C.Bg, checkedTrackColor = C.Text, checkedBorderColor = C.Text,
            uncheckedThumbColor = C.Dim, uncheckedTrackColor = C.Bg, uncheckedBorderColor = C.Line2,
        ),
    )
}

@Composable
fun SettingRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListRow(title, sub, trail = { Toggle(checked, onChange) }, onClick = { onChange(!checked) })
}

@Composable
fun Pill(text: String, selected: Boolean, modifier: Modifier = Modifier, pad: Dp = 16.dp, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) C.Text else C.Bg, label = "pill")
    val fg by animateColorAsState(if (selected) C.Bg else C.Text, label = "pillfg")
    Box(
        modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, if (selected) C.Text else C.Line2, RoundedCornerShape(50))
            .press(haptic = Hx.TICK, onClick = onClick)
            .padding(horizontal = pad),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}

@Composable
fun PillRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, s -> Pill(s, i == selected) { onSelect(i) } }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, singleLine: Boolean = true, number: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = C.Text, unfocusedBorderColor = C.Line2,
            focusedLabelColor = C.Text, unfocusedLabelColor = C.Dim, cursorColor = C.Text,
            focusedContainerColor = C.Bg, unfocusedContainerColor = C.Bg,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.Surface,
        contentColor = C.Text,
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(40.dp, 4.dp).clip(CircleShape).background(C.Line2)) },
    ) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 24.dp)) {
            item { Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content) }
        }
    }
}

@Composable
fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
}

/** Bottom of an editor sheet: delete (optional) and save. */
@Composable
fun SheetActions(onSave: () -> Unit, onDelete: (() -> Unit)? = null, saveEnabled: Boolean = true) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onDelete != null) GhostBtn(stringResource(R.string.delete), color = C.Danger, onClick = onDelete)
        Btn(stringResource(R.string.save), Modifier.weight(1f), enabled = saveEnabled, onClick = onSave)
    }
}

@Composable
fun Wheel(count: Int, value: Int, label: (Int) -> String, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val itemH = 46.dp
    val visible = 5
    val loops = 400
    val total = count * loops
    val startIndex = remember { (total / 2) - ((total / 2) % count) + value - visible / 2 }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val fling = rememberSnapFlingBehavior(state)
    val h = rememberHaptic()
    LaunchedEffect(state) {
        snapshotFlow { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > 60) 1 else 0 }
            .distinctUntilChanged()
            .collect { first -> h(Hx.TICK); onChange((first + visible / 2) % count) }
    }
    Box(modifier.height(itemH * visible), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(itemH).clip(RoundedCornerShape(14.dp)).background(C.Surface2))
        LazyColumn(state = state, flingBehavior = fling, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            items(total) { i ->
                val center = state.firstVisibleItemIndex + visible / 2 + if (state.firstVisibleItemScrollOffset > 60) 1 else 0
                val d = kotlin.math.abs(i - center)
                Box(Modifier.height(itemH).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        label(i % count),
                        fontSize = if (d == 0) 30.sp else 24.sp,
                        fontWeight = if (d == 0) FontWeight.Bold else FontWeight.Medium,
                        color = if (d == 0) C.Text else C.Faint,
                        modifier = Modifier.alpha(if (d >= 2) 0.45f else 1f),
                    )
                }
            }
        }
    }
}

/** Hour and minute wheels. Value in minutes of day. */
@Composable
fun TimeWheel(minutes: Int, step: Int = 1, onChange: (Int) -> Unit) {
    var h by remember { mutableStateOf(minutes / 60) }
    var m by remember { mutableStateOf((minutes % 60) / step) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Wheel(24, h, { "%02d".format(it) }, Modifier.weight(1f)) { h = it; onChange(h * 60 + m * step) }
        Text(":", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(horizontal = 6.dp))
        Wheel(60 / step, m, { "%02d".format(it * step) }, Modifier.weight(1f)) { m = it; onChange(h * 60 + m * step) }
    }
}

@Composable
fun DayPicker(mask: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (d in 1..7) {
            val on = Days.has(mask, d)
            val bg by animateColorAsState(if (on) C.Text else C.Bg, label = "day")
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(bg)
                    .border(1.dp, if (on) C.Text else C.Line2, CircleShape)
                    .press(haptic = Hx.TICK) { onChange(Days.toggle(mask, d)) },
                contentAlignment = Alignment.Center,
            ) { Text(dayShort(d).take(2), color = if (on) C.Bg else C.Text, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
fun ColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TagColors.indices.forEach { i ->
            Box(
                Modifier.size(32.dp).clip(CircleShape)
                    .border(2.dp, if (i == selected) C.Text else Color.Transparent, CircleShape)
                    .padding(5.dp).clip(CircleShape).background(tag(i))
                    .press(haptic = Hx.TICK) { onSelect(i) },
            )
        }
    }
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, format: (Int) -> String = { it.toString() }, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        IconBtn(Icons.Rounded.Remove, size = 36.dp) { onChange((value - step).coerceIn(range)) }
        Text(format(value), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(76.dp))
        IconBtn(Icons.Rounded.Add, size = 36.dp) { onChange((value + step).coerceIn(range)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, epochDay: Long?, onChange: (Long?) -> Unit, clearable: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, C.Line2, RoundedCornerShape(16.dp))
            .press { open = true }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = C.Dim)
            Text(epochDay?.let { fmtDate(it.date()) } ?: stringResource(R.string.none), style = MaterialTheme.typography.titleMedium)
        }
        if (clearable && epochDay != null) TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.clear), color = C.Dim) }
    }
    if (open) {
        val st = rememberDatePickerState(initialSelectedDateMillis = (epochDay ?: LocalDate.now().toEpochDay()) * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = { st.selectedDateMillis?.let { onChange(it / 86_400_000L) }; open = false }) { Text(stringResource(R.string.ok), color = C.Text) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel), color = C.Dim) } },
            colors = DatePickerDefaults.colors(containerColor = C.Surface),
        ) {
            DatePicker(
                state = st,
                colors = DatePickerDefaults.colors(
                    containerColor = C.Surface, selectedDayContainerColor = C.Text, selectedDayContentColor = C.Bg,
                    todayDateBorderColor = C.Text, todayContentColor = C.Text,
                ),
            )
        }
    }
}

@Composable
fun TimeField(label: String, minutes: Int?, onChange: (Int?) -> Unit, clearable: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    var tmp by remember { mutableStateOf(minutes ?: (9 * 60)) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, C.Line2, RoundedCornerShape(16.dp))
            .press { tmp = minutes ?: (9 * 60); open = true }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = C.Dim)
            Text(minutes?.let { com.cuda.routine.data.fmtTime(it) } ?: stringResource(R.string.none), style = MaterialTheme.typography.titleMedium)
        }
        if (clearable && minutes != null) TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.clear), color = C.Dim) }
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = C.Surface,
            title = { Text(label) },
            text = { TimeWheel(tmp, 5) { tmp = it } },
            confirmButton = { TextButton(onClick = { onChange(tmp); open = false }) { Text(stringResource(R.string.ok), color = C.Text) } },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel), color = C.Dim) } },
        )
    }
}

@Composable
fun Confirm(title: String, text: String? = null, confirm: String = stringResource(R.string.delete), onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Surface,
        title = { Text(title) },
        text = text?.let { { Text(it, color = C.Dim) } },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = C.Danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = C.Dim) } },
    )
}

@Composable
fun Empty(
    text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, accent: Color = C.Dim,
    action: String? = null, onAction: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) {
            Box(Modifier.size(132.dp), contentAlignment = Alignment.Center) {
                DotField(accent, Modifier.matchParentSize(), round = true)
                Box(Modifier.size(64.dp).clip(CircleShape).background(C.Bg).border(1.dp, accent.wash(0.5f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Text(text, color = C.Dim, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
        if (action != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            GhostBtn(action, icon = Icons.Rounded.Add, color = accent, onClick = onAction)
        }
    }
}

/**
 * A halftone field of dots, the house texture. Dots grow toward one corner (or the middle when
 * [round]) and fade out, so a feature's hue can own a region without becoming a flat fill.
 */
@Composable
fun DotField(color: Color, modifier: Modifier = Modifier, step: Dp = 11.dp, round: Boolean = false, strength: Float = 1f) {
    androidx.compose.foundation.Canvas(modifier) {
        val st = step.toPx()
        val cols = (size.width / st).toInt() + 1
        val rows = (size.height / st).toInt() + 1
        val maxR = st * 0.36f
        val cx = if (round) size.width / 2 else size.width
        val cy = if (round) size.height / 2 else 0f
        val reach = if (round) minOf(size.width, size.height) / 2 else kotlin.math.hypot(size.width, size.height) * 0.62f
        for (r in 0 until rows) for (c in 0 until cols) {
            val x = c * st + st / 2; val y = r * st + st / 2
            val d = kotlin.math.hypot(x - cx, y - cy) / reach
            if (d >= 1f) continue
            val k = (1f - d)
            drawCircle(color.copy(alpha = (0.12f + 0.55f * k) * strength), radius = maxR * (0.25f + 0.75f * k), center = androidx.compose.ui.geometry.Offset(x, y))
        }
    }
}

/** A live feature tile: hue, icon, a dot-matrix value and a caption. */
@Composable
fun Tile(
    label: String, value: String, modifier: Modifier = Modifier, hue: Color = C.Text, icon: ImageVector? = null,
    caption: String? = null, progress: Float? = null, overIsBad: Boolean = false, onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(C.Surface).background(hue.wash(0.08f)).border(1.dp, hue.wash(0.22f), shape)
            .then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = hue, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
            Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = hue, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(14.dp))
        DotText(value, dot = 3.4.dp, color = C.Text, faint = false)
        if (caption != null) {
            Spacer(Modifier.height(8.dp))
            Text(caption, style = MaterialTheme.typography.bodyMedium, color = C.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (progress != null) {
            Spacer(Modifier.height(12.dp))
            SegBar(progress.coerceAtMost(if (overIsBad) Float.MAX_VALUE else 1f), segments = 14, color = hue, over = overIsBad && progress > 1f)
        }
    }
}

/**
 * Standard page: big title, optional back and action icons, scrolling list content and an
 * optional floating add button.
 */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    sub: String? = null,
    accent: Color? = null,
    actions: @Composable RowScope.() -> Unit = {},
    onAdd: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        if (accent != null) DotField(accent, Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).height(240.dp), step = 12.dp, strength = 0.55f)
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onClick = onBack)
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
                }
                Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.Bottom) {
                    Text(title, style = MaterialTheme.typography.displayMedium, modifier = Modifier.weight(1f, fill = false))
                    Box(Modifier.padding(start = 6.dp, bottom = 12.dp).size(8.dp).clip(CircleShape).background(C.Red))
                }
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodyLarge, color = accent ?: C.Dim, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(24.dp))
            }
            content()
        }
        if (onAdd != null) {
            IconBtn(
                Icons.Rounded.Add, stringResource(R.string.add), filled = true, size = 60.dp,
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 24.dp + LocalBarInset.current),
                onClick = onAdd,
            )
        }
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, hue: Color? = null) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineLarge, color = hue ?: C.Text)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = C.Dim)
    }
}

@Composable
fun Check(checked: Boolean, onChange: (Boolean) -> Unit) {
    val bg by animateColorAsState(if (checked) C.Text else C.Bg, label = "check")
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(bg).border(1.5.dp, if (checked) C.Text else C.Line2, CircleShape)
            .press(haptic = Hx.CONFIRM) { onChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, null, tint = C.Bg, modifier = Modifier.size(16.dp))
    }
}

val BorderLine = BorderStroke(1.dp, C.Line)

/** Fades and lifts content in once, the first time it shows. Stagger with [index]. */
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((index.coerceAtMost(8) * 35).toLong())
        a.animateTo(1f, androidx.compose.animation.core.tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    return this.then(Modifier.graphicsLayerAlpha(a.value))
}

private fun Modifier.graphicsLayerAlpha(v: Float) = this.then(
    Modifier.graphicsLayer { alpha = v; translationY = (1f - v) * 24f }
)

/** Segmented bar, Nothing style: [segments] blocks, filled up to [progress]. */
@Composable
fun SegBar(progress: Float, modifier: Modifier = Modifier, segments: Int = 20, color: Color = C.Text, over: Boolean = false) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), androidx.compose.animation.core.tween(600), label = "seg")
    Row(modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until segments) {
            val on = i < (p * segments).toInt().coerceAtLeast(if (p > 0f) 1 else 0)
            Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(2.dp)).background(if (on) (if (over) C.Red else color) else C.Line))
        }
    }
}
