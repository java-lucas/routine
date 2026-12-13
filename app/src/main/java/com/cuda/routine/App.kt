package com.cuda.routine

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Prefs
import com.cuda.routine.reminder.Sync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    companion object {
        const val CH_ALARM = "alarm_ring"
        const val CH_REMIND = "reminders"
        const val CH_TIMER = "timers"
        val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Run a database write, then re-sync alarms, reminders and widgets. */
        fun save(ctx: Context, block: suspend AppDb.() -> Unit) {
            val app = ctx.applicationContext
            io.launch { AppDb.get(app).block(); Sync.all(app) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        channels()
        Sync.schedulePeriodic(this)
        com.cuda.routine.block.BlockerService.resume(this)
        io.launch {
            seed()
            Sync.all(this@App)
        }
    }

    private fun channels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ALARM, getString(R.string.ch_alarms), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(NotificationChannel(CH_REMIND, getString(R.string.ch_reminders), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_TIMER, getString(R.string.ch_timers), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(
            NotificationChannel(com.cuda.routine.extra.NowCard.CH, getString(R.string.now_card), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
    }

    /** First start: his class 10 timetable, once. */
    private suspend fun seed() {
        if (!Prefs.timetableSeeded) {
            com.cuda.routine.data.Timetable.seed(AppDb.get(this))
            Prefs.timetableSeeded = true
        }
        if (Prefs.abRef == 0L) Prefs.abRef = com.cuda.routine.data.mondayOf(java.time.LocalDate.now()).toEpochDay()
    }
}
