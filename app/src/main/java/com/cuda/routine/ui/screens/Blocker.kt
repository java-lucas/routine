package com.cuda.routine.ui.screens

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cuda.routine.R
import com.cuda.routine.block.BlockerService
import com.cuda.routine.data.Prefs
import com.cuda.routine.ui.Btn
import com.cuda.routine.ui.C
import com.cuda.routine.ui.Card
import com.cuda.routine.ui.DotText
import com.cuda.routine.ui.GhostBtn
import com.cuda.routine.ui.Label
import com.cuda.routine.ui.Page
import com.cuda.routine.ui.Hue
import com.cuda.routine.ui.Stepper
import com.cuda.routine.ui.appear
import kotlinx.coroutines.delay

@Composable
fun BlockerScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.blocker && BlockerService.running) }
    var countdown by remember { mutableIntStateOf(-1) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) { Prefs.blocker = true; BlockerService.start(ctx); on = true }
    }
    LaunchedEffect(countdown) {
        if (countdown > 0) { delay(1000); countdown-- }
        else if (countdown == 0) { Prefs.blocker = false; BlockerService.stop(ctx); on = false; countdown = -1 }
    }
    Page(accent = Hue.Blocker, title = stringResource(R.string.blocker_title), onBack = back, sub = stringResource(R.string.blocker_sub)) {
        item {
            Card(Modifier.appear()) {
                Label(stringResource(R.string.status))
                Spacer(Modifier.height(10.dp))
                DotText(if (on) "ON" else "OFF", dot = 7.dp, color = if (on) C.Text else C.Faint)
                Spacer(Modifier.height(16.dp))
                when {
                    countdown > 0 -> {
                        Text(stringResource(R.string.blocker_wait, countdown), color = C.Dim)
                        Spacer(Modifier.height(10.dp))
                        Btn(stringResource(R.string.keep_on), Modifier.fillMaxWidth()) { countdown = -1 }
                    }
                    on -> GhostBtn(stringResource(R.string.turn_off), Modifier.fillMaxWidth()) { countdown = Prefs.blockerDelaySec }
                    else -> Btn(stringResource(R.string.turn_on), Modifier.fillMaxWidth()) {
                        val i = BlockerService.prepare(ctx)
                        if (i == null) { Prefs.blocker = true; BlockerService.start(ctx); on = true } else ask.launch(i)
                    }
                }
            }
        }
        item { Text(stringResource(R.string.blocker_how), color = C.Dim, modifier = Modifier.padding(top = 18.dp)) }
        item { Stepper(stringResource(R.string.off_delay), Prefs.blockerDelaySec, 0..600, 30, { "${it}s" }) { Prefs.blockerDelaySec = it } }
        item {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.blocker_always_on), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.blocker_always_on_text), color = C.Dim, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            GhostBtn(stringResource(R.string.open_vpn_settings), Modifier.fillMaxWidth()) {
                ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.blocker_dns_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.blocker_dns_text), color = C.Dim, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
