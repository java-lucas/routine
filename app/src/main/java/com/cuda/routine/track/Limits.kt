package com.cuda.routine.track

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.today

/** Tells you once a day when you went past your own limit for an app. It never blocks the app. */
object Limits {
    @SuppressLint("MissingPermission")
    suspend fun check(ctx: Context) {
        if (!ScreenTime.permitted(ctx)) return
        val limits = AppDb.get(ctx).track().allLimits()
        val d = today()
        val day = ScreenTime.day(ctx, d)
        val stamp = d.toEpochDay().toString()
        val warned = Prefs.limitsWarned.split(',').filter { it.startsWith("$stamp:") }.toMutableSet()
        val nm = NotificationManagerCompat.from(ctx)
        val check = limits.map { it.pkg to it.minutes } + listOf("_total" to Prefs.screenGoalMin)
        for ((pkg, min) in check) {
            val used = if (pkg == "_total") day.totalMs else day.apps.firstOrNull { it.pkg == pkg }?.ms ?: 0
            val key = "$stamp:$pkg"
            if (used >= min * 60_000L && key !in warned) {
                warned += key
                val name = if (pkg == "_total") ctx.getString(R.string.screen_time) else ScreenTime.label(ctx, pkg)
                if (nm.areNotificationsEnabled()) nm.notify(key.hashCode(), NotificationCompat.Builder(ctx, App.CH_REMIND)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle(ctx.getString(R.string.limit_hit, name))
                    .setContentText(ctx.getString(R.string.limit_hit_text, ScreenTime.fmt(used)))
                    .setAutoCancel(true).build())
            }
        }
        Prefs.limitsWarned = warned.joinToString(",")
    }
}
