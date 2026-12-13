package com.cuda.routine.track

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.BlockDone
import com.cuda.routine.data.Place
import com.cuda.routine.data.RoutineBlock
import com.cuda.routine.data.nowMin
import com.cuda.routine.data.today
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Routine blocks tied to a place, like the gym. When you get there during the block it gets
 * ticked off on its own, marked as "been there". Uses Android's geofences, which cost almost no
 * battery because the system does the watching.
 */
object Places {
    data class Hit(val name: String, val address: String, val lat: Double, val lon: Double)

    fun fine(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    fun background(ctx: Context) = android.os.Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Address search on OpenStreetMap (Nominatim). Only the typed text is sent. */
    suspend fun search(q: String): List<Hit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://nominatim.openstreetmap.org/search?format=json&limit=8&q=" + URLEncoder.encode(q, "UTF-8"))
            val c = url.openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "Takt-Android/2.0")
            c.connectTimeout = 8000; c.readTimeout = 8000
            val body = c.inputStream.use { it.readBytes().decodeToString() }
            Json.parseToJsonElement(body).jsonArray.map {
                val o = it.jsonObject
                val full = o["display_name"]!!.jsonPrimitive.content
                Hit(full.substringBefore(","), full.substringAfter(", ", ""), o["lat"]!!.jsonPrimitive.content.toDouble(), o["lon"]!!.jsonPrimitive.content.toDouble())
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    suspend fun here(ctx: Context): Location? {
        if (!fine(ctx)) return null
        val c = LocationServices.getFusedLocationProviderClient(ctx)
        return runCatching { c.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null).await() ?: c.lastLocation.await() }.getOrNull()
    }

    fun distance(a: Location, p: Place): Float {
        val r = FloatArray(1); Location.distanceBetween(a.latitude, a.longitude, p.lat, p.lon, r); return r[0]
    }

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 4_000_000, Intent(ctx, GeofenceReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    /** Re-registers a geofence for every place that a routine block uses. */
    @SuppressLint("MissingPermission")
    suspend fun sync(ctx: Context) {
        val db = AppDb.get(ctx)
        val used = db.routine().all().mapNotNull { it.placeId }.toSet()
        val places = db.track().allPlaces().filter { it.id in used }
        val client = LocationServices.getGeofencingClient(ctx)
        runCatching { client.removeGeofences(pi(ctx)).await() }
        if (places.isEmpty() || !fine(ctx) || !background(ctx)) return
        val fences = places.map {
            Geofence.Builder().setRequestId(it.id.toString())
                .setCircularRegion(it.lat, it.lon, it.radius.toFloat().coerceAtLeast(100f))
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_DWELL)
                .setLoiteringDelay(60_000)
                .build()
        }
        val req = GeofencingRequest.Builder().setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER).addGeofences(fences).build()
        runCatching { client.addGeofences(req, pi(ctx)).await() }
    }

    /** Blocks of today that want this place and are running now (or have no set time). */
    fun activeFor(blocks: List<RoutineBlock>, placeId: Long, now: Int = nowMin()): List<RoutineBlock> {
        val d = today().dayOfWeek.value
        return blocks.filter { it.day == d && it.placeId == placeId && (it.untimed || now in (it.start - 15)..it.end) }
    }

    /** You are at [placeId] now: tick off what is running there. Returns the blocks ticked. */
    suspend fun arrived(ctx: Context, placeId: Long): List<RoutineBlock> {
        val db = AppDb.get(ctx)
        val day = today().toEpochDay()
        val hits = activeFor(db.routine().all(), placeId).filter { db.track().done(it.id, day)?.verified != true }
        hits.forEach { db.track().markDone(BlockDone(it.id, day, verified = true)) }
        return hits
    }

    /** Checks your current position against every running place block (used when the app opens). */
    suspend fun checkNow(ctx: Context) {
        val loc = here(ctx) ?: return
        AppDb.get(ctx).track().allPlaces().filter { distance(loc, it) <= it.radius.coerceAtLeast(100) }.forEach { arrived(ctx, it.id) }
    }
}

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val ev = GeofencingEvent.fromIntent(intent) ?: return
        if (ev.hasError()) return
        val ids = ev.triggeringGeofences.orEmpty().mapNotNull { it.requestId.toLongOrNull() }
        val pending = goAsync()
        App.io.launch {
            try {
                ids.forEach { id ->
                    val place = AppDb.get(ctx).track().place(id) ?: return@forEach
                    val hits = Places.arrived(ctx, id)
                    if (hits.isNotEmpty() && NotificationManagerCompat.from(ctx).areNotificationsEnabled()) {
                        val n = NotificationCompat.Builder(ctx, App.CH_REMIND)
                            .setSmallIcon(R.drawable.ic_stat)
                            .setContentTitle(ctx.getString(R.string.checked_in, place.name))
                            .setContentText(hits.joinToString(", ") { it.title })
                            .setAutoCancel(true).build()
                        @SuppressLint("MissingPermission")
                        fun post() = NotificationManagerCompat.from(ctx).notify(("geo$id").hashCode(), n)
                        post()
                    }
                }
            } finally { pending.finish() }
        }
    }
}
