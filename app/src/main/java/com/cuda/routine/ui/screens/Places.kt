package com.cuda.routine.ui.screens

import androidx.compose.material.icons.rounded.Place
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.Place
import com.cuda.routine.track.Places
import com.cuda.routine.ui.Btn
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.Empty
import com.cuda.routine.ui.Field
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.ListRow
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.Sheet
import com.cuda.routine.ui.SheetActions
import com.cuda.routine.ui.SheetTitle
import com.cuda.routine.ui.Stepper
import com.cuda.routine.ui.appear
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

@Composable
fun PlacesScreen(back: () -> Unit) {
    val places by db().track().places().collectAsState(emptyList())
    var editing by remember { mutableStateOf<Place?>(null) }
    Page(accent = Hue.Place, title = stringResource(R.string.places), onBack = back, sub = stringResource(R.string.places_sub), onAdd = { editing = Place() }) {
        item { LocationPermsCard() }
        if (places.isEmpty()) item { Empty(stringResource(R.string.no_places), icon = Icons.Rounded.Place, accent = com.cuda.routine.ui.Hue.Place) }
        itemsIndexed(places, key = { _, p -> p.id }) { i, p ->
            ListRow(p.name, p.address.ifBlank { null }, Modifier.appear(i), lead = { Icon(Icons.Outlined.Place, null, tint = C.Text) }, onClick = { editing = p })
        }
    }
    editing?.let { PlaceEditor(it) { editing = null } }
}

/** Fine + background location, asked one after the other like Android wants. */
@Composable
fun LocationPermsCard() {
    val ctx = LocalContext.current
    var fine by remember { mutableStateOf(Places.fine(ctx)) }
    var bg by remember { mutableStateOf(Places.background(ctx)) }
    val askBg = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { bg = it; App.io.launch { Places.sync(ctx) } }
    val askFine = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { fine = Places.fine(ctx) }
    if (fine && bg) return
    Card(Modifier.padding(bottom = 16.dp)) {
        Text(stringResource(if (!fine) R.string.loc_perm else R.string.loc_bg_perm), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.loc_perm_text), color = C.Dim, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(12.dp))
        Btn(stringResource(R.string.allow)) {
            if (!fine) askFine.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            else if (Build.VERSION.SDK_INT >= 29) askBg.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }
}

@Composable
fun PlaceEditor(initial: Place, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<Places.Hit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        if (query.length < 3) { hits = emptyList(); return@LaunchedEffect }
        delay(500); searching = true; hits = Places.search(query); searching = false
    }
    Sheet(onDismiss) {
        SheetTitle(stringResource(if (initial.id == 0L) R.string.new_place else R.string.edit_place))
        Field(query, { query = it }, stringResource(R.string.search_address))
        if (searching) Label("[SEARCHING]")
        hits.forEach { h ->
            ListRow(h.name, h.address, onClick = {
                p = p.copy(name = p.name.ifBlank { h.name }, address = h.address, lat = h.lat, lon = h.lon); query = ""; hits = emptyList()
            })
        }
        GhostBtn(stringResource(R.string.use_my_location), Modifier.fillMaxWidth(), icon = Icons.Outlined.MyLocation) {
            scope.launch { Places.here(ctx)?.let { p = p.copy(lat = it.latitude, lon = it.longitude) } }
        }
        Box(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(16.dp))) {
            PlaceMap(p) { lat, lon -> p = p.copy(lat = lat, lon = lon) }
        }
        Label(stringResource(R.string.tap_map))
        Field(p.name, { p = p.copy(name = it) }, stringResource(R.string.name))
        Stepper(stringResource(R.string.radius), p.radius, 50..1000, 50, { "$it m" }) { p = p.copy(radius = it) }
        SheetActions(
            saveEnabled = p.name.isNotBlank() && (p.lat != 0.0 || p.lon != 0.0),
            onSave = { val v = p; App.save(ctx) { track().upsertPlace(v) }; onDismiss() },
            onDelete = if (initial.id == 0L) null else ({ App.save(ctx) { track().unlinkPlace(initial.id); track().deletePlace(initial) }; onDismiss() }),
        )
    }
}

/** OpenStreetMap, colours inverted so it sits on the black UI. Tap to move the pin. */
@Composable
fun PlaceMap(p: Place, onPick: (Double, Double) -> Unit) {
    val ctx = LocalContext.current
    AndroidView(
        factory = {
            Configuration.getInstance().userAgentValue = ctx.packageName
            Configuration.getInstance().osmdroidBasePath = ctx.cacheDir.resolve("osm")
            Configuration.getInstance().osmdroidTileCache = ctx.cacheDir.resolve("osm/tiles")
            MapView(it).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                // Grey, then inverted: a dark map that matches the app.
                val grey = android.graphics.ColorMatrix().apply { setSaturation(0f) }
                val invert = android.graphics.ColorMatrix(floatArrayOf(
                    -0.85f, 0f, 0f, 0f, 235f, 0f, -0.85f, 0f, 0f, 235f, 0f, 0f, -0.85f, 0f, 235f, 0f, 0f, 0f, 1f, 0f,
                ))
                invert.preConcat(grey)
                overlayManager.tilesOverlay.setColorFilter(android.graphics.ColorMatrixColorFilter(invert))
                controller.setZoom(if (p.lat == 0.0) 5.0 else 16.0)
                controller.setCenter(if (p.lat == 0.0) GeoPoint(51.1, 10.4) else GeoPoint(p.lat, p.lon))
                overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(g: GeoPoint): Boolean { onPick(g.latitude, g.longitude); return true }
                    override fun longPressHelper(g: GeoPoint) = false
                }))
            }
        },
        update = { map ->
            map.overlays.removeAll { it is Marker || it is Polygon }
            if (p.lat != 0.0 || p.lon != 0.0) {
                val gp = GeoPoint(p.lat, p.lon)
                map.overlays.add(Polygon(map).apply {
                    points = Polygon.pointsAsCircle(gp, p.radius.toDouble())
                    fillPaint.color = 0x33D71921; outlinePaint.color = 0xFFD71921.toInt(); outlinePaint.strokeWidth = 3f
                })
                map.overlays.add(Marker(map).apply {
                    position = gp; setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = androidx.core.content.ContextCompat.getDrawable(map.context, com.cuda.routine.R.drawable.map_pin)
                    setInfoWindow(null)
                })
                if (map.zoomLevelDouble < 12) map.controller.setZoom(16.0)
                map.controller.animateTo(gp)
            }
            map.invalidate()
        },
        modifier = Modifier.fillMaxWidth().height(280.dp),
        onRelease = { it.onDetach() },
    )
}
