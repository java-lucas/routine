package com.cuda.routine.track

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.DayLog
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.today
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Steps from the phone's own step counter sensor. It counts since boot, so we keep the value
 * at the start of each day and store the difference in the day log.
 */
object Steps {
    fun available(ctx: Context) = ctx.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    fun permitted(ctx: Context) = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** Reads the sensor once (it answers right away when registered) and updates today's count. */
    suspend fun sample(ctx: Context): Int? {
        if (!available(ctx) || !permitted(ctx)) return null
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        val total = withTimeoutOrNull(4000) {
            suspendCancellableCoroutine<Long> { cont ->
                val l = object : SensorEventListener {
                    override fun onSensorChanged(e: SensorEvent) {
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(e.values[0].toLong())
                    }
                    override fun onAccuracyChanged(s: Sensor?, a: Int) {}
                }
                sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                cont.invokeOnCancellation { sm.unregisterListener(l) }
            }
        } ?: return null
        return record(ctx, total)
    }

    /** Pure bookkeeping, also used by the live listener on the steps screen. */
    suspend fun record(ctx: Context, total: Long): Int {
        val day = today().toEpochDay()
        val dao = AppDb.get(ctx).track()
        // A reboot resets the sensor: carry on from zero without losing what we had.
        if (Prefs.stepLast >= 0 && total < Prefs.stepLast) {
            val had = dao.day(day)?.steps ?: 0
            Prefs.stepBase = total - had
        }
        if (Prefs.stepDay != day) {
            // New day: steps between the last sample and now partly belong to yesterday; we give
            // them to today, which is what the user sees anyway.
            Prefs.stepDay = day
            Prefs.stepBase = if (Prefs.stepLast in 0..total) Prefs.stepLast else total
        }
        Prefs.stepLast = total
        val steps = (total - Prefs.stepBase).coerceAtLeast(0).toInt()
        val cur = dao.day(day) ?: DayLog(day)
        if (cur.steps != steps) dao.upsertDay(cur.copy(steps = steps))
        return steps
    }

    /** km and kcal, rough numbers from an average stride. */
    fun km(steps: Int) = steps * 0.00072
    fun kcal(steps: Int) = (steps * 0.04).toInt()
}
