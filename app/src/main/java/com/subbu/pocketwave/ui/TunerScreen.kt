package com.subbu.pocketwave.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.data.TuningControl
import com.subbu.pocketwave.ui.theme.LocalRadio
import com.subbu.pocketwave.ui.theme.MonoFamily

@Composable
fun TunerScreen(
    vm: MainViewModel,
    onOpenNowPlaying: () -> Unit,
    onOpenBands: () -> Unit,
    onScan: (Band) -> Unit,
    onFirstRun: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    compactHeight: Boolean = false,
) {
    val colors = LocalRadio.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val band by vm.band.collectAsStateWithLifecycle()
    val plan by vm.plan.collectAsStateWithLifecycle()
    val khz by vm.khz.collectAsStateWithLifecycle()
    val dial by vm.dial.collectAsStateWithLifecycle()
    val tuned by vm.tuned.collectAsStateWithLifecycle()
    val np by vm.nowPlaying.collectAsStateWithLifecycle()
    val slots by vm.slots.collectAsStateWithLifecycle()
    val sleepMs by vm.sleepRemainingMs.collectAsStateWithLifecycle()
    val recording by vm.recording.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()

    val playingThis = tuned != null && np.stationUuid == tuned?.uuid
    val stationKhz = dial.map { it.khz }
    val stationLabel = tuned?.name ?: "No station"

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (compactHeight) 10.dp else 14.dp),
    ) {
        // Header: app name, Stop and Exit.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SubbuPocketWave", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.muted,
                modifier = Modifier.weight(1f),
            )
            val active = np.stationUuid.isNotBlank() && (np.isPlaying || np.buffering)
            IconButton(onClick = vm::stop, enabled = active) {
                Icon(Icons.Filled.Stop, contentDescription = "Stop radio", tint = if (active) colors.fg else colors.line)
            }
            IconButton(onClick = onExit) {
                Icon(Icons.Filled.PowerSettingsNew, contentDescription = "Exit app", tint = colors.danger)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BandSelector(
                selected = band,
                bands = listOf(Band.FM, Band.MW, Band.SW, Band.WEB),
                onSelect = vm::selectBand,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenBands) { Icon(Icons.Filled.Tune, contentDescription = "All bands and shortwave meter bands", tint = colors.muted) }
        }

        // Frequency readout. Tap opens the now-playing sheet.
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = "Open now playing", onClick = onOpenNowPlaying)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (band == Band.WEB) FreqFormat.number(band, khz) else FreqFormat.number(band, khz),
                    fontFamily = MonoFamily, fontWeight = FontWeight.SemiBold,
                    fontSize = if (compactHeight) 52.sp else 64.sp, color = colors.fg,
                )
                Text(
                    if (band == Band.WEB) " web" else " ${band.unit}",
                    fontFamily = MonoFamily, fontSize = 16.sp, color = colors.muted,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            Text(
                tuned?.name ?: if (dial.isEmpty()) "No stations stored" else "— no station —",
                fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = if (tuned != null) colors.fg else colors.muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val line = when {
                playingThis && np.error != null -> np.error!!
                playingThis && np.buffering -> "Connecting…"
                playingThis && np.song.isNotBlank() -> np.song
                tuned != null && !playingThis -> listOf(tuned?.place.orEmpty(), "tap ▶ to listen").filter { it.isNotBlank() }.joinToString(" · ")
                tuned != null -> tuned?.place.orEmpty()
                else -> "Keep tuning, or press ⏭ to seek"
            }
            Text(line, color = colors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SignalBars(signalLevel(tuned, playingThis && np.isPlaying))
            Spacer(Modifier.width(8.dp))
            val info = tuned?.let { t ->
                listOfNotNull(if (t.bitrate > 0) "${t.bitrate} kbps" else null, t.codec.ifBlank { null }).joinToString(" · ")
            }.orEmpty()
            Text(info.ifBlank { "no signal" }, fontFamily = MonoFamily, fontSize = 11.sp, color = colors.muted)
            if (np.buffering && playingThis) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = colors.teal)
            }
            if (np.casting) {
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.Cast, contentDescription = "Casting", tint = colors.teal, modifier = Modifier.size(14.dp))
            }
            if (sleepMs > 0) {
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.Bedtime, contentDescription = null, tint = colors.muted, modifier = Modifier.size(14.dp))
                Text(" ${(sleepMs / 60000) + 1}m", fontFamily = MonoFamily, fontSize = 11.sp, color = colors.muted)
            }
            if (recording) {
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Filled.FiberManualRecord, contentDescription = "Recording", tint = colors.danger, modifier = Modifier.size(12.dp))
                Text(" REC", fontFamily = MonoFamily, fontSize = 11.sp, color = colors.danger)
            }
        }

        if (!settings.firstRunDone && ready) {
            EmptyNote(
                title = "Find the stations around you",
                body = "SubbuPocketWave scans the FM band near your location, checks each stream plays, and stores the best ones as presets.",
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onFirstRun) { Text("Scan FM near me") }
                        TextButton(onClick = vm::skipFirstRun) { Text("Skip") }
                    }
                },
            )
        } else if (dial.isEmpty() && ready) {
            EmptyNote(
                title = "No ${band.chipLabel} stations on the dial yet",
                body = when (band) {
                    Band.SW -> "Scan finds international shortwave broadcasters that also stream online."
                    Band.WEB -> "Scan loads popular internet-only stations for your country."
                    else -> "Scan finds stations broadcasting near you on ${band.chipLabel}."
                },
                action = {
                    Button(onClick = { onScan(band) }) {
                        Icon(Icons.Filled.WifiTethering, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan ${band.chipLabel}")
                    }
                },
            )
        }

        if (settings.tuningControl == TuningControl.KNOB) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                RotaryKnob(
                    plan = plan, khz = khz, stationKhz = stationKhz, stationLabel = stationLabel,
                    haptics = settings.haptics, onMove = vm::onDialMove, onSettle = vm::onDialSettle,
                    diameter = if (compactHeight) 160.dp else 200.dp,
                )
            }
        } else {
            TapeDial(
                plan = plan, khz = khz, stationKhz = stationKhz, stationLabel = stationLabel,
                haptics = settings.haptics, onMove = vm::onDialMove, onSettle = vm::onDialSettle,
                height = if (compactHeight) 84.dp else 100.dp,
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Filled.SkipPrevious, "Seek to previous station", { vm.seek(-1) })
            RoundButton(Icons.Filled.Remove, "Tune down one step", { vm.step(-1) })
            RoundButton(
                if (np.isPlaying || (np.buffering && playingThis)) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (np.isPlaying) "Pause" else "Play",
                vm::togglePlay, big = true,
            )
            RoundButton(Icons.Filled.Add, "Tune up one step", { vm.step(1) })
            RoundButton(Icons.Filled.SkipNext, "Seek to next station", { vm.seek(1) })
        }

        val slotCount = settings.slotsFor(band)
        val used = slots.count { it.preset.position < slotCount }
        PresetStrip(
            slots = slots,
            band = band,
            count = slotCount,
            playingUuid = np.stationUuid,
            onTap = vm::playSlot,
            onSave = vm::saveToSlot,
            onClear = { vm.clearSlot(it) },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${band.label} presets $used/$slotCount · swipe for more, hold to save", fontSize = 11.sp, color = colors.muted)
            TextButton(onClick = { onScan(band) }, colors = ButtonDefaults.textButtonColors(contentColor = colors.teal)) {
                Icon(Icons.Filled.WifiTethering, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Scan ${band.label}")
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
