package com.cuda.routine.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Icons you can put on blocks, events, habits and to-dos. Stored by name. */
object AppIcons {
    val all: List<Pair<String, ImageVector>> = listOf(
        "gym" to Icons.Outlined.FitnessCenter, "run" to Icons.Outlined.DirectionsRun, "bike" to Icons.Outlined.DirectionsBike,
        "swim" to Icons.Outlined.Pool, "ball" to Icons.Outlined.SportsSoccer, "basket" to Icons.Outlined.SportsBasketball,
        "school" to Icons.Outlined.School, "book" to Icons.Outlined.MenuBook, "pen" to Icons.Outlined.Edit,
        "code" to Icons.Outlined.Code, "laptop" to Icons.Outlined.Laptop, "game" to Icons.Outlined.SportsEsports,
        "music" to Icons.Outlined.MusicNote, "guitar" to Icons.Outlined.Piano, "mic" to Icons.Outlined.Mic,
        "camera" to Icons.Outlined.PhotoCamera, "art" to Icons.Outlined.Palette, "movie" to Icons.Outlined.Movie,
        "food" to Icons.Outlined.Restaurant, "coffee" to Icons.Outlined.LocalCafe, "cook" to Icons.Outlined.SoupKitchen,
        "water" to Icons.Outlined.WaterDrop, "pill" to Icons.Outlined.Medication, "heart" to Icons.Outlined.FavoriteBorder,
        "sleep" to Icons.Outlined.Bedtime, "sun" to Icons.Outlined.WbSunny, "shower" to Icons.Outlined.Shower,
        "clean" to Icons.Outlined.CleaningServices, "shop" to Icons.Outlined.ShoppingCart, "money" to Icons.Outlined.Payments,
        "work" to Icons.Outlined.Work, "call" to Icons.Outlined.Call, "chat" to Icons.Outlined.ChatBubbleOutline,
        "friends" to Icons.Outlined.Group, "home" to Icons.Outlined.Home, "car" to Icons.Outlined.DirectionsCar,
        "bus" to Icons.Outlined.DirectionsBus, "walk" to Icons.Outlined.DirectionsWalk, "dog" to Icons.Outlined.Pets,
        "plant" to Icons.Outlined.LocalFlorist, "spa" to Icons.Outlined.SelfImprovement, "brain" to Icons.Outlined.Psychology,
        "star" to Icons.Outlined.StarOutline, "flag" to Icons.Outlined.Flag, "bolt" to Icons.Outlined.Bolt,
        "place" to Icons.Outlined.Place, "event" to Icons.Outlined.Event, "alarm" to Icons.Outlined.Alarm,
    )
    private val map = all.toMap()
    fun get(name: String?): ImageVector? = name?.takeIf { it.isNotBlank() }?.let { map[it] }
}

/** Small square with the icon, or nothing when there is none. */
@Composable
fun IconChip(name: String, color: Color = C.Text, size: Dp = 32.dp) {
    val v = AppIcons.get(name) ?: return
    Box(
        Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(C.Surface2),
        contentAlignment = Alignment.Center,
    ) { Icon(v, null, tint = color, modifier = Modifier.size(size * 0.56f)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconPicker(selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                .border(1.dp, if (selected.isBlank()) C.Text else C.Line2, RoundedCornerShape(12.dp))
                .press(haptic = Hx.TICK) { onSelect("") },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Block, null, tint = C.Faint, modifier = Modifier.size(20.dp)) }
        AppIcons.all.forEach { (name, v) ->
            val on = name == selected
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) C.Text else C.Surface2)
                    .press(haptic = Hx.TICK) { onSelect(name) },
                contentAlignment = Alignment.Center,
            ) { Icon(v, name, tint = if (on) C.Bg else C.Text, modifier = Modifier.size(22.dp)) }
        }
    }
}
