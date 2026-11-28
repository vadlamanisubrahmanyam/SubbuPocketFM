package com.subbu.pocketwave.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.subbu.pocketwave.MainActivity
import com.subbu.pocketwave.app
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.playback.PlayerCommands

private val uuidKey = ActionParameters.Key<String>("uuid")

private data class Slot(val uuid: String, val label: String, val name: String)

/** Home-screen widget: what is playing, play/pause, and the first four presets. */
class PocketWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.app
        val np = app.nowPlaying.state.value
        val settings = app.settings.current()
        // P1..P4 of the band last shown on the tuner.
        val presets = app.repo.slotsNow(settings.lastBand).mapNotNull { p ->
            p.station?.let { s ->
                Slot(s.uuid, if (s.band == Band.WEB) "WEB" else FreqFormat.number(s.band, s.khz), p.title)
            }
        }.take(4)
        val lastName = if (np.stationName.isBlank() && settings.lastStationUuid.isNotBlank())
            app.repo.station(settings.lastStationUuid)?.name.orEmpty() else np.stationName

        provideContent {
            val bg = Color(0xFF0E1317)
            val panel = Color(0xFF182027)
            val fg = ColorProvider(Color(0xFFE9EEF2))
            val muted = ColorProvider(Color(0xFF8696A3))
            val amber = Color(0xFFFFB04A)
            Column(
                GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(12.dp),
            ) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>())) {
                        Text(
                            lastName.ifBlank { "SubbuPocketWave" },
                            style = TextStyle(color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                        )
                        Text(
                            when {
                                np.song.isNotBlank() -> np.song
                                np.isPlaying -> "Playing"
                                else -> "Tap ▶ to listen"
                            },
                            style = TextStyle(color = muted, fontSize = 12.sp),
                            maxLines = 1,
                        )
                    }
                    Box(
                        GlanceModifier.size(48.dp).background(amber).cornerRadius(24.dp)
                            .clickable(actionRunCallback<TogglePlayAction>()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (np.isPlaying) "❚❚" else "▶",
                            style = TextStyle(color = ColorProvider(Color(0xFF1A1206)), fontSize = 18.sp, fontWeight = FontWeight.Bold),
                        )
                    }
                }
                Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    for (i in 0 until 4) {
                        val slot = presets.getOrNull(i)
                        val on = slot != null && slot.uuid == np.stationUuid
                        val base = GlanceModifier.defaultWeight().height(52.dp).background(if (on) Color(0xFF3A2A14) else panel).cornerRadius(12.dp)
                        Box(
                            if (slot != null) base.clickable(actionRunCallback<PlayPresetAction>(actionParametersOf(uuidKey to slot.uuid)))
                            else base.clickable(actionStartActivity<MainActivity>()),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    slot?.label ?: "+",
                                    style = TextStyle(color = if (on) ColorProvider(amber) else fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace),
                                    maxLines = 1,
                                )
                                Text(slot?.name ?: "P${i + 1}", style = TextStyle(color = muted, fontSize = 10.sp), maxLines = 1)
                            }
                        }
                        if (i < 3) Spacer(GlanceModifier.width(6.dp))
                    }
                }
            }
        }
    }
}

class PocketWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PocketWidget()
}

class TogglePlayAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        PlayerCommands.togglePlay(context)
    }
}

class PlayPresetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val uuid = parameters[uuidKey] ?: return
        PlayerCommands.playStation(context, uuid)
    }
}
