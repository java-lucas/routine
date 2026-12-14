package com.cuda.routine.ui.screens

import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import com.cuda.routine.ui.appear
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.Days
import com.cuda.routine.data.RoutineBlock
import com.cuda.routine.data.dayLong
import com.cuda.routine.data.dayShort
import com.cuda.routine.data.fmtDuration
import com.cuda.routine.data.fmtTime
import com.cuda.routine.data.today
import com.cuda.routine.ui.C
import com.cuda.routine.ui.ColorPicker
import com.cuda.routine.ui.Confirm
import com.cuda.routine.ui.DayPicker
import com.cuda.routine.ui.Empty
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.IconBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.PillRow
import com.cuda.routine.ui.SettingRow
import com.cuda.routine.ui.Sheet
import com.cuda.routine.ui.SheetActions
import com.cuda.routine.ui.SheetTitle
import com.cuda.routine.ui.TimeField
import com.cuda.routine.ui.tag

@Composable
fun WeekScreen() {
    val ctx = LocalContext.current
    val blocks by db().routine().flow().collectAsState(emptyList())
    var day by remember { mutableIntStateOf(today().dayOfWeek.value) }
    var editing by remember { mutableStateOf<RoutineBlock?>(null) }
    var copying by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    val places by db().track().places().collectAsState(emptyList())
    val dayBlocks = blocks.filter { it.day == day }.sortedWith(compareBy({ !it.untimed }, { it.start }))
    val planned = dayBlocks.filter { !it.untimed }.sumOf { (it.end - it.start).coerceAtLeast(0) }

    Page(
        title = stringResource(R.string.week_title), accent = Hue.Week,
        sub = stringResource(R.string.week_sub),
        actions = {
            IconBtn(Icons.Rounded.ContentCopy, stringResource(R.string.copy_day)) { copying = true }
            IconBtn(Icons.Rounded.DeleteSweep, stringResource(R.string.clear_day)) { clearing = true }
        },
        onAdd = { editing = RoutineBlock(day = day, start = dayBlocks.maxOfOrNull { it.end } ?: (8 * 60), end = (dayBlocks.maxOfOrNull { it.end } ?: (8 * 60)) + 60) },
    ) {
        item { WeekOverview(blocks, day) }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (d in 1..7) com.cuda.routine.ui.Pill(dayShort(d).take(2), d == day, Modifier.weight(1f), pad = 0.dp) { day = d }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                Label(dayLong(day), Modifier.weight(1f))
                if (planned > 0) Label(stringResource(R.string.planned, fmtDuration(planned)))
            }
        }
        if (dayBlocks.isEmpty()) item { Empty(stringResource(R.string.no_blocks), icon = Icons.Rounded.ViewWeek, accent = com.cuda.routine.ui.Hue.Week) }
        itemsIndexed(dayBlocks, key = { _, it -> it.id }) { i, b ->
            val place = b.placeId?.let { id -> places.firstOrNull { it.id == id }?.name }
            ListRow(
                b.title,
                listOfNotNull(
                    if (b.untimed) stringResource(R.string.any_time) else "${fmtTime(b.start)} - ${fmtTime(b.end)}",
                    b.note.ifBlank { null }, place?.let { "@ $it" },
                ).joinToString("  /  "),
                modifier = Modifier.animateItem().appear(i),
                color = tag(b.color),
                lead = if (b.icon.isNotBlank()) ({ com.cuda.routine.ui.IconChip(b.icon, tag(b.color), 36.dp) }) else null,
                trail = { if (b.remind) Icon(Icons.Rounded.NotificationsActive, null, tint = C.Dim) },
                onClick = { editing = b },
            )
        }
    }

    editing?.let { b -> BlockEditor(b, onDismiss = { editing = null }) }

    if (copying) {
        var mask by remember { mutableIntStateOf(0) }
        AlertDialog(
            onDismissRequest = { copying = false },
            containerColor = C.Surface,
            title = { Text(stringResource(R.string.copy_day_to, dayLong(day))) },
            text = { DayPicker(mask) { mask = it } },
            confirmButton = {
                TextButton(onClick = {
                    val src = dayBlocks
                    App.save(ctx) {
                        for (d in 1..7) if (d != day && Days.has(mask, d)) {
                            routine().clearDay(d)
                            src.forEach { routine().upsert(it.copy(id = 0, day = d)) }
                        }
                    }
                    copying = false
                }) { Text(stringResource(R.string.copy), color = C.Text) }
            },
            dismissButton = { TextButton(onClick = { copying = false }) { Text(stringResource(R.string.cancel), color = C.Dim) } },
        )
    }
    if (clearing) Confirm(stringResource(R.string.clear_day_q, dayLong(day)), onDismiss = { clearing = false }) {
        App.save(ctx) { routine().clearDay(day) }
    }
}

@Composable
private fun WeekOverview(blocks: List<RoutineBlock>, selected: Int) {
    val from = 6 * 60
    val to = 24 * 60
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val colW = size.width / 7f
        val gap = 6.dp.toPx()
        for (d in 1..7) {
            val x = (d - 1) * colW
            drawRoundRect(
                if (d == selected) C.Surface2 else C.Surface,
                topLeft = Offset(x + gap / 2, 0f), size = Size(colW - gap, size.height), cornerRadius = CornerRadius(10.dp.toPx()),
            )
            blocks.filter { it.day == d && !it.untimed }.forEach { b ->
                val s = ((b.start - from).coerceAtLeast(0)).toFloat() / (to - from)
                val e = ((b.end - from).coerceIn(0, to - from)).toFloat() / (to - from)
                if (e > s) drawRoundRect(
                    tag(b.color).copy(alpha = if (d == selected) 1f else 0.55f),
                    topLeft = Offset(x + gap / 2 + 5.dp.toPx(), s * size.height),
                    size = Size(colW - gap - 10.dp.toPx(), ((e - s) * size.height).coerceAtLeast(3f)),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun BlockEditor(initial: RoutineBlock, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var b by remember { mutableStateOf(initial) }
    var mask by remember { mutableIntStateOf(1 shl (initial.day - 1)) }
    val isNew = initial.id == 0L
    Sheet(onDismiss) {
        SheetTitle(stringResource(if (isNew) R.string.new_block else R.string.edit_block))
        Field(b.title, { b = b.copy(title = it) }, stringResource(R.string.title))
        Field(b.note, { b = b.copy(note = it) }, stringResource(R.string.note))
        SettingRow(stringResource(R.string.no_set_time), stringResource(R.string.no_set_time_sub), b.untimed) { b = b.copy(untimed = it) }
        androidx.compose.animation.AnimatedVisibility(!b.untimed) {
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                TimeField(stringResource(R.string.start), b.start, { it?.let { v -> b = b.copy(start = v, end = maxOf(b.end, v + 5)) } })
                TimeField(stringResource(R.string.end), b.end, { it?.let { v -> b = b.copy(end = v) } })
            }
        }
        if (isNew) {
            Label(stringResource(R.string.days))
            DayPicker(mask) { mask = it }
        }
        Label(stringResource(R.string.icon))
        com.cuda.routine.ui.IconPicker(b.icon) { b = b.copy(icon = it) }
        Label(stringResource(R.string.color))
        ColorPicker(b.color) { b = b.copy(color = it) }
        if (!b.untimed) SettingRow(stringResource(R.string.remind_me), null, b.remind) { b = b.copy(remind = it) }
        PlacePick(b.placeId) { b = b.copy(placeId = it) }
        SheetActions(
            saveEnabled = b.title.isNotBlank() && (b.untimed || b.end > b.start) && (!isNew || mask != 0),
            onSave = {
                val v = b
                App.save(ctx) {
                    if (isNew) for (d in 1..7) { if (Days.has(mask, d)) routine().upsert(v.copy(day = d)) }
                    else routine().upsert(v)
                }
                onDismiss()
            },
            onDelete = if (isNew) null else ({ App.save(ctx) { routine().delete(initial) }; onDismiss() }),
        )
    }
}


/** Pick one of your places (or add one on the map) for a block you have to be at. */
@Composable
private fun PlacePick(selected: Long?, onSelect: (Long?) -> Unit) {
    val places by db().track().places().collectAsState(emptyList())
    var adding by remember { mutableStateOf(false) }
    Label(stringResource(R.string.must_be_at))
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        com.cuda.routine.ui.Pill(stringResource(R.string.anywhere), selected == null) { onSelect(null) }
        places.forEach { p -> com.cuda.routine.ui.Pill(p.name, selected == p.id) { onSelect(p.id) } }
        com.cuda.routine.ui.Pill("+ " + stringResource(R.string.new_place), false) { adding = true }
    }
    if (selected != null) LocationPermsCard()
    if (adding) PlaceEditor(com.cuda.routine.data.Place()) { adding = false }
}
