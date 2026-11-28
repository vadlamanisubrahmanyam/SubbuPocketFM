package com.subbu.pocketwave.alarm

import android.content.ComponentName
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.subbu.pocketwave.app
import com.subbu.pocketwave.data.ThemeChoice
import com.subbu.pocketwave.playback.PlaybackService
import com.subbu.pocketwave.ui.theme.DarkRadio
import com.subbu.pocketwave.ui.theme.MonoFamily
import com.subbu.pocketwave.ui.theme.PocketWaveTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Shown over the lock screen when the radio alarm fires. Fades the station in. */
class AlarmActivity : ComponentActivity() {
    private var controller: MediaController? = null
    private var fallback: Ringtone? = null
    private var stationName by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val app = applicationContext.app
        lifecycleScope.launch {
            val a = app.settings.current().alarm
            // Set up the next ring now, so a repeating alarm never gets lost.
            if (a.days == 0) app.settings.update { it.copy(alarm = it.alarm.copy(enabled = false)) }
            else AlarmScheduler.schedule(this@AlarmActivity, a)

            val uuid = a.stationUuid.ifBlank { app.settings.current().lastStationUuid }
            stationName = a.stationName.ifBlank { app.repo.station(uuid)?.name ?: "Radio" }
            startRadio(uuid, a.fadeSec)
        }

        setContent {
            PocketWaveTheme(ThemeChoice.DARK) {
                Column(
                    Modifier.fillMaxSize().background(DarkRadio.bg).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                ) {
                    Text(
                        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()),
                        fontFamily = MonoFamily, fontSize = 72.sp, fontWeight = FontWeight.SemiBold, color = DarkRadio.fg,
                    )
                    Text("Good morning", fontSize = 20.sp, color = DarkRadio.muted)
                    Text(stationName, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = DarkRadio.amber)
                    Column(Modifier.padding(top = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { finish() },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = DarkRadio.amber, contentColor = DarkRadio.onAmber),
                        ) { Text("Keep listening", fontSize = 16.sp) }
                        OutlinedButton(onClick = { snooze() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Text("Snooze", fontSize = 16.sp)
                        }
                        OutlinedButton(onClick = { stopAll() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                            Text("Stop", fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }

    private suspend fun startRadio(uuid: String, fadeSec: Int) {
        val c = runCatching {
            MediaController.Builder(this, SessionToken(this, ComponentName(this, PlaybackService::class.java))).buildAsync().await()
        }.getOrNull()
        controller = c
        if (c == null || uuid.isBlank()) { ringFallback(); return }
        c.volume = 0f
        c.setMediaItem(MediaItem.Builder().setMediaId(uuid).build())
        c.prepare()
        c.play()
        // Watchdog: if the station has not started after 25 s (no internet?), ring a tone instead.
        lifecycleScope.launch {
            delay(25_000)
            if (controller?.isPlaying != true) ringFallback()
        }
        val steps = 30
        val stepMs = (fadeSec.coerceAtLeast(1) * 1000L) / steps
        for (i in 1..steps) {
            delay(stepMs)
            controller?.volume = i / steps.toFloat()
        }
    }

    private fun ringFallback() {
        if (fallback != null) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        fallback = runCatching { RingtoneManager.getRingtone(this, uri) }.getOrNull()?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            runCatching { play() }
        }
    }

    private fun snooze() {
        val minutes = runCatching { kotlinx.coroutines.runBlocking { applicationContext.app.settings.current().alarm.snoozeMin } }.getOrDefault(10)
        controller?.pause()
        fallback?.stop()
        AlarmScheduler.snooze(this, minutes)
        finish()
    }

    private fun stopAll() {
        controller?.pause()
        fallback?.stop()
        finish()
    }

    override fun onDestroy() {
        controller?.volume = 1f
        controller?.release()
        fallback?.stop()
        super.onDestroy()
    }
}
