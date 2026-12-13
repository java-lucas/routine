package com.cuda.routine.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.AppDb
import com.cuda.routine.data.Prefs
import com.cuda.routine.data.SleepLog
import com.cuda.routine.data.fmtTime
import com.cuda.routine.reminder.Sync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RingState(
    val isTimer: Boolean,
    val id: Long,
    val label: String,
    val time: String,
    val challenge: Int,
    val difficulty: Int,
    val canSnooze: Boolean,
    val snoozeMin: Int,
    val startedAt: Long = System.currentTimeMillis(),
)

/**
 * Foreground service that plays the alarm on the alarm audio stream (USAGE_ALARM),
 * vibrates, and shows a full-screen notification over the lock screen.
 */
class AlarmService : Service() {
    companion object {
        const val ACTION_RING = "ring"
        const val ACTION_RING_TIMER = "ring_timer"
        const val ACTION_DISMISS = "dismiss"
        const val ACTION_SNOOZE = "snooze"
        const val NOTIF_ID = 4242

        private val _ringing = MutableStateFlow<RingState?>(null)
        val ringing: StateFlow<RingState?> = _ringing

        fun dismiss(ctx: Context) = ctx.startService(Intent(ctx, AlarmService::class.java).setAction(ACTION_DISMISS))
        fun snooze(ctx: Context) = ctx.startService(Intent(ctx, AlarmService::class.java).setAction(ACTION_SNOOZE))
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var rampJob: Job? = null
    private var timeoutJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var snoozeCount = 0
    private var restoreVolume: Int? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING, ACTION_RING_TIMER -> {
                // Must call startForeground right away.
                goForeground(placeholder())
                val isTimer = intent.action == ACTION_RING_TIMER
                val id = intent.getLongExtra(if (isTimer) AlarmScheduler.EXTRA_TIMER else AlarmScheduler.EXTRA_ALARM, -1)
                val snooze = intent.getIntExtra(AlarmScheduler.EXTRA_SNOOZE, 0)
                scope.launch { start(isTimer, id, snooze) }
            }
            ACTION_DISMISS -> scope.launch { finish(snoozed = false) }
            ACTION_SNOOZE -> scope.launch { finish(snoozed = true) }
            else -> if (_ringing.value == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun goForeground(n: Notification) {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    private fun placeholder(): Notification =
        NotificationCompat.Builder(this, App.CH_ALARM)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.alarm))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(activityPi(), true)
            .build()

    private fun activityPi() = PendingIntent.getActivity(
        this, 1, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun servicePi(action: String, code: Int) = PendingIntent.getService(
        this, code, Intent(this, AlarmService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private suspend fun start(isTimer: Boolean, id: Long, snooze: Int) {
        // A new alarm replaces whatever is ringing now.
        if (_ringing.value != null) stopOutput()
        snoozeCount = snooze
        val db = AppDb.get(this)
        val state: RingState
        var sound: String? = null
        var ramp = 0
        var volume = 100
        var vibrate = true
        if (isTimer) {
            val t = withContext(Dispatchers.IO) { db.misc().timer(id) }
            state = RingState(true, id, t?.label?.ifBlank { null } ?: getString(R.string.timer_done), fmtTime(com.cuda.routine.data.nowMin()), 0, 1, false, 0)
        } else {
            val a = withContext(Dispatchers.IO) { db.alarms().get(id) }
            if (a == null) { stopSelf(); return }
            // Re-arm the next occurrence straight away so repeating alarms never get lost.
            withContext(Dispatchers.IO) {
                if (a.days == 0 && snooze == 0) db.alarms().upsert(a.copy(enabled = false, skipUntil = 0))
                else if (snooze == 0) db.alarms().upsert(a.copy(skipUntil = 0))
                Sync.all(applicationContext)
            }
            sound = a.sound; ramp = a.rampSec; volume = a.volume; vibrate = a.vibrate
            val canSnooze = a.maxSnoozes == 0 || snooze < a.maxSnoozes
            state = RingState(false, id, a.label.ifBlank { getString(R.string.alarm) }, fmtTime(a.hour * 60 + a.minute), a.challenge, a.difficulty, canSnooze, a.snoozeMin)
        }
        _ringing.value = state

        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "routine:alarm").apply { acquire(15 * 60_000L) }

        goForeground(ringNotification(state))
        play(sound, ramp, volume)
        if (vibrate) vibrate()
        try { startActivity(Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}

        timeoutJob = scope.launch {
            delay(Prefs.autoSilenceMin * 60_000L)
            missed(state)
        }
    }

    private fun ringNotification(s: RingState): Notification {
        val b = NotificationCompat.Builder(this, App.CH_ALARM)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(s.label)
            .setContentText(s.time)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(activityPi(), true)
            .setContentIntent(activityPi())
        if (s.challenge == 0) {
            if (s.canSnooze) b.addAction(0, getString(R.string.snooze), servicePi(ACTION_SNOOZE, 11))
            b.addAction(0, getString(if (s.isTimer) R.string.stop else R.string.dismiss), servicePi(ACTION_DISMISS, 12))
        }
        return b.build()
    }

    private fun alarmUri(custom: String?): Uri =
        custom?.let { Uri.parse(it) }
            ?: RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: Settings.System.DEFAULT_ALARM_ALERT_URI
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

    private fun play(custom: String?, rampSec: Int, volumePct: Int) {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        // If the alarm stream is fully muted the alarm would be silent; raise it to half.
        val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
        if (cur == 0) {
            restoreVolume = cur
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM) / 2, 0)
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val candidates = listOfNotNull(alarmUri(custom), Settings.System.DEFAULT_ALARM_ALERT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
        for (uri in candidates) {
            try {
                val mp = MediaPlayer()
                mp.setAudioAttributes(attrs)
                mp.setDataSource(this, uri)
                mp.isLooping = true
                mp.prepare()
                player = mp
                break
            } catch (_: Exception) {}
        }
        val mp = player ?: return
        val target = volumePct.coerceIn(5, 100) / 100f
        if (rampSec <= 0) mp.setVolume(target, target)
        else {
            mp.setVolume(0.02f, 0.02f)
            rampJob = scope.launch {
                val steps = rampSec * 4
                for (i in 1..steps) {
                    delay(250)
                    val v = (target * i / steps).coerceAtLeast(0.02f)
                    runCatching { player?.setVolume(v, v) }
                }
            }
        }
        mp.start()
    }

    private fun vibrate() {
        val v = if (Build.VERSION.SDK_INT >= 31) (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (getSystemService(VIBRATOR_SERVICE) as Vibrator)
        vibrator = v
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 1200), 0)
        if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    private fun stopOutput() {
        rampJob?.cancel(); timeoutJob?.cancel()
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        vibrator?.cancel()
        restoreVolume?.let { v ->
            runCatching { (getSystemService(AUDIO_SERVICE) as AudioManager).setStreamVolume(AudioManager.STREAM_ALARM, v, 0) }
        }
        restoreVolume = null
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private suspend fun finish(snoozed: Boolean) {
        val s = _ringing.value
        stopOutput()
        _ringing.value = null
        if (s != null) withContext(Dispatchers.IO) {
            val db = AppDb.get(this@AlarmService)
            if (s.isTimer) {
                db.misc().timer(s.id)?.let { db.misc().upsertTimer(it.copy(endAt = null, pausedLeft = null)) }
            } else {
                val a = db.alarms().get(s.id)
                if (a != null) {
                    if (snoozed && s.canSnooze) AlarmScheduler.snooze(this@AlarmService, a, snoozeCount + 1)
                    else {
                        AlarmScheduler.clearSnooze(this@AlarmService, a.id)
                        // Count the night as sleep if "going to bed" was pressed (or bedtime started it).
                        if (Prefs.sleepStart > 0) {
                            val start = Prefs.sleepStart
                            val now = System.currentTimeMillis()
                            if (now - start in 60 * 60_000L..16 * 3600_000L) db.misc().upsertSleep(SleepLog(start = start, end = now))
                            Prefs.sleepStart = 0
                        }
                        if (snoozeCount == 50) com.cuda.routine.extra.WakeCheck.answered(this@AlarmService, a.id)
                        else if (a.wakeCheck && snoozeCount >= 0) com.cuda.routine.extra.WakeCheck.arm(this@AlarmService, a)
                    }
                }
            }
            Sync.all(applicationContext)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun missed(s: RingState) {
        finish(snoozed = !s.isTimer && s.canSnooze)
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(
            NOTIF_ID + 1,
            NotificationCompat.Builder(this, App.CH_REMIND)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(getString(R.string.missed_alarm))
                .setContentText("${s.label} - ${s.time}")
                .setAutoCancel(true)
                .build(),
        )
    }

    override fun onDestroy() {
        stopOutput()
        scope.cancel()
        super.onDestroy()
    }
}
