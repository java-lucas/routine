package com.cuda.routine.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.cuda.routine.reminder.Sync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives the AlarmManager broadcast and hands off to the foreground ringing service. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val svc = Intent(ctx, AlarmService::class.java)
        when (intent.action) {
            AlarmScheduler.ACTION_FIRE -> svc.setAction(AlarmService.ACTION_RING)
                .putExtra(AlarmScheduler.EXTRA_ALARM, intent.getLongExtra(AlarmScheduler.EXTRA_ALARM, -1))
                .putExtra(AlarmScheduler.EXTRA_SNOOZE, intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE, 0))
            AlarmScheduler.ACTION_TIMER -> svc.setAction(AlarmService.ACTION_RING_TIMER)
                .putExtra(AlarmScheduler.EXTRA_TIMER, intent.getLongExtra(AlarmScheduler.EXTRA_TIMER, -1))
            else -> return
        }
        ContextCompat.startForegroundService(ctx, svc)
    }
}

/** Re-arms everything after reboot, app update, clock or timezone changes. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        com.cuda.routine.block.BlockerService.resume(ctx)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { Sync.all(ctx.applicationContext) } finally { pending.finish() }
        }
    }
}
