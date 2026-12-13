package com.cuda.routine.extra

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.cuda.routine.App
import com.cuda.routine.R
import com.cuda.routine.data.Alarm
import com.cuda.routine.data.Prefs
import java.time.ZonedDateTime

/** Quick settings tile: start or end sleep from the pulled-down shade, even on the lock screen. */
class SleepTile : TileService() {
    override fun onStartListening() { update() }
    override fun onClick() {
        Prefs.init(this)
        Sleep.toggle(this)
        update()
    }
    private fun update() {
        Prefs.init(this)
        val t = qsTile ?: return
        val on = Prefs.sleepStart > 0
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(if (on) R.string.tile_sleeping else R.string.tile_sleep)
        t.updateTile()
    }
    companion object {
        fun ask(ctx: Context) = runCatching { TileService.requestListeningState(ctx, ComponentName(ctx, SleepTile::class.java)) }
    }
}

/** Quick settings tile: a 20 minute nap alarm in one tap. */
class NapTile : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; label = getString(R.string.tile_nap); updateTile() }
    }
    override fun onClick() {
        val t = ZonedDateTime.now().plusMinutes(20)
        App.save(this) {
            alarms().upsert(Alarm(hour = t.hour, minute = t.minute, date = t.toLocalDate().toEpochDay(), label = getString(R.string.nap), rampSec = 10))
        }
        qsTile?.apply { state = Tile.STATE_ACTIVE; label = getString(R.string.tile_nap_set, "%02d:%02d".format(t.hour, t.minute)); updateTile() }
    }
}
