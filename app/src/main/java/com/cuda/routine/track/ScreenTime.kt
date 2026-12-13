package com.cuda.routine.track

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.time.LocalDate
import java.time.ZoneId

/**
 * Your own screen time, read from Android's usage stats. Needs "Usage access", which only you can
 * turn on in Settings. Read-only: this never blocks or hides anything.
 */
object ScreenTime {
    data class AppUse(val pkg: String, val label: String, val ms: Long)
    data class Day(val date: LocalDate, val totalMs: Long, val apps: List<AppUse>, val unlocks: Int)

    fun permitted(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun settingsIntent(ctx: Context) = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private val labels = HashMap<String, String>()
    fun label(ctx: Context, pkg: String): String = labels.getOrPut(pkg) {
        runCatching { val pm = ctx.packageManager; pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }
    fun icon(ctx: Context, pkg: String): Drawable? = runCatching { ctx.packageManager.getApplicationIcon(pkg) }.getOrNull()

    private fun isLauncherApp(ctx: Context, pkg: String): Boolean =
        ctx.packageManager.getLaunchIntentForPackage(pkg) != null

    /**
     * Foreground time per app for one day, from the raw resume/pause events (more exact than the
     * daily buckets, which spill over midnight).
     */
    fun day(ctx: Context, date: LocalDate): Day {
        val zone = ZoneId.systemDefault()
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = minOf(date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val ev = usm.queryEvents(from, to)
        val open = HashMap<String, Long>()
        val total = HashMap<String, Long>()
        var unlocks = 0
        val e = UsageEvents.Event()
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> open[e.packageName] = e.timeStamp
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> open.remove(e.packageName)?.let { s ->
                    total[e.packageName] = (total[e.packageName] ?: 0) + (e.timeStamp - s)
                }
                UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    // Screen off ends every open session.
                    open.forEach { (p, s) -> total[p] = (total[p] ?: 0) + (e.timeStamp - s) }
                    open.clear()
                }
            }
        }
        open.forEach { (p, s) -> total[p] = (total[p] ?: 0) + (to - s) }
        val launcher = runCatching {
            ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
        }.getOrNull()
        val apps = total.filter { (p, ms) -> ms > 30_000 && p != launcher && p != "com.android.systemui" && isLauncherApp(ctx, p) }
            .map { (p, ms) -> AppUse(p, label(ctx, p), ms) }
            .sortedByDescending { it.ms }
        return Day(date, apps.sumOf { it.ms }, apps, unlocks)
    }

    fun fmt(ms: Long): String {
        val m = ms / 60_000
        return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
    }

    @Suppress("unused")
    private fun ApplicationInfo.isSystem() = flags and ApplicationInfo.FLAG_SYSTEM != 0
}
