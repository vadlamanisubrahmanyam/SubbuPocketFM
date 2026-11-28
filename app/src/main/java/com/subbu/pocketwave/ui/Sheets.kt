package com.subbu.pocketwave.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.BandPlans
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.data.PresetMode
import com.subbu.pocketwave.data.RegionPlan
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.ui.theme.LocalRadio
import com.subbu.pocketwave.ui.theme.MonoFamily

@Composable
fun ScanSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val colors = LocalRadio.current
    val scan by vm.scan.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val chosen = remember { mutableStateListOf<String>() }
    LaunchedEffect(scan.done) { if (scan.done) { chosen.clear(); chosen.addAll(scan.found.map { it.uuid }) } }

    ModalBottomSheet(onDismissRequest = { if (!scan.running) onDismiss() }, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (scan.running) "Scanning ${scan.band.chipLabel}${if (scan.usedLocation) " near you" else " in your country"}"
                else "Scan finished",
                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
            )
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(140.dp)) {
                CircularProgressIndicator(
                    progress = { if (scan.total == 0 && scan.running) 0f else scan.progress },
                    modifier = Modifier.size(140.dp), strokeWidth = 8.dp, color = colors.amber, trackColor = colors.line,
                )
                if (scan.total == 0 && scan.running) CircularProgressIndicator(Modifier.size(140.dp), strokeWidth = 8.dp, color = colors.amber.copy(alpha = 0.4f))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (scan.currentKhz > 0 || scan.band == Band.WEB) FreqFormat.number(scan.band, scan.currentKhz) else "…",
                        fontFamily = MonoFamily, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text("${(scan.progress * 100).toInt()}%", fontFamily = MonoFamily, fontSize = 11.sp, color = colors.muted)
                }
            }
            Text(
                when {
                    scan.total == 0 && scan.running -> "Looking up stations…"
                    else -> "Found ${scan.found.size} · checked ${scan.checked} of ${scan.total}" + if (scan.skipped > 0) " · ${scan.skipped} offline" else ""
                },
                color = colors.muted, fontSize = 13.sp,
            )
            scan.error?.let { Text(it, color = colors.danger, fontSize = 13.sp, textAlign = TextAlign.Center) }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(PresetMode.REPLACE to "Replace P1–P10", PresetMode.APPEND to "Fill empty", PresetMode.REVIEW to "Review first").forEach { (m, label) ->
                    FilterChip(
                        selected = settings.presetMode == m,
                        enabled = scan.running,
                        onClick = { vm.updateSettings { it.copy(presetMode = m) } },
                        label = { Text(label, fontSize = 12.sp) },
                    )
                }
            }

            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                items(scan.found, key = { it.uuid }) { st ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (scan.done && settings.presetMode == PresetMode.REVIEW) {
                            Checkbox(checked = st.uuid in chosen, onCheckedChange = { on -> if (on) chosen.add(st.uuid) else chosen.remove(st.uuid) })
                        }
                        StationRow(st, onClick = { vm.playStation(st) }, modifier = Modifier.weight(1f))
                    }
                }
            }

            when {
                scan.running -> Button(onClick = vm::stopScan, modifier = Modifier.fillMaxWidth()) {
                    Text(if (scan.found.isEmpty()) "Stop" else "Stop and store ${scan.found.size}")
                }
                settings.presetMode == PresetMode.REVIEW && scan.found.isNotEmpty() -> Button(
                    onClick = { vm.storeReviewed(chosen.toList()); onDismiss() }, modifier = Modifier.fillMaxWidth(),
                ) { Text("Store ${chosen.size} in ${scan.band.label} slots") }
                else -> Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Done") }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun BandSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val colors = LocalRadio.current
    val band by vm.band.collectAsStateWithLifecycle()
    val region by vm.region.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Band", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
            Band.entries.forEach { b ->
                val p = BandPlans.plan(b, region)
                val range = when (b) {
                    Band.WEB -> "internet only"
                    Band.FM, Band.SW -> "${FreqFormat.number(b, p.minKhz)}–${FreqFormat.number(b, p.maxKhz)} ${b.unit}"
                    else -> "${p.minKhz}–${p.maxKhz} kHz"
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, if (b == band) colors.amber else colors.line, RoundedCornerShape(12.dp))
                        .clickable(role = Role.RadioButton) { vm.selectBand(b); onDismiss() }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(b.chipLabel, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(range, fontFamily = MonoFamily, fontSize = 12.sp, color = colors.muted)
                }
                if (b == Band.SW) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BandPlans.swMeterBands.forEach { m ->
                            FilterChip(selected = false, onClick = { vm.jumpToMeterBand(m.fromKhz, m.toKhz); onDismiss() }, label = { Text(m.label) })
                        }
                    }
                }
            }
            Text(
                "Channel steps: " +
                    (if (region == RegionPlan.AMERICAS) "Americas (10 kHz MW, 0.2 MHz FM)" else "Europe, Africa, Asia (9 kHz MW, 0.1 MHz FM)") +
                    ". Change in More → Settings.",
                fontSize = 12.sp, color = colors.muted,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun NowPlayingSheet(
    vm: MainViewModel,
    onDismiss: () -> Unit,
    onAlarm: (StationEntity?) -> Unit,
    onEq: () -> Unit,
    onExit: () -> Unit,
) {
    val colors = LocalRadio.current
    val context = LocalContext.current
    val np by vm.nowPlaying.collectAsStateWithLifecycle()
    val tuned by vm.tuned.collectAsStateWithLifecycle()
    val recording by vm.recording.collectAsStateWithLifecycle()
    val sleepMs by vm.sleepRemainingMs.collectAsStateWithLifecycle()
    var station by remember { mutableStateOf<StationEntity?>(null) }
    var sleep by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var freq by remember { mutableStateOf(false) }
    LaunchedEffect(np.stationUuid, tuned) {
        station = (if (np.stationUuid.isNotBlank()) vm.stationFor(np.stationUuid) else null) ?: tuned
    }
    val st = station
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(18.dp)).background(colors.panel),
                contentAlignment = Alignment.Center,
            ) { StationLogo(st, size = 120) }
            Column {
                Text(st?.name ?: "Nothing playing", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(st?.let { if (it.band == Band.WEB) "Web radio" else it.freqLabel }, st?.place?.ifBlank { null }).joinToString(" · "),
                    fontFamily = MonoFamily, color = colors.amber, fontSize = 13.sp,
                )
                Text(
                    np.error ?: np.song.ifBlank { if (np.buffering) "Connecting…" else "" },
                    color = colors.muted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Filled.SkipPrevious, "Previous station", { vm.skip(-1) })
                RoundButton(if (np.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (np.isPlaying) "Pause" else "Play", vm::togglePlay, big = true)
                RoundButton(Icons.Filled.SkipNext, "Next station", { vm.skip(1) })
                RoundButton(Icons.Filled.Stop, "Stop radio", { vm.stop() })
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Action(Icons.Filled.Bedtime, if (sleepMs > 0) "${(sleepMs / 60000) + 1} min" else "Sleep", sleepMs > 0) { sleep = true }
                Action(Icons.Filled.FiberManualRecord, if (recording) "Stop rec" else "Record", recording, danger = true) { vm.toggleRecord() }
                Action(Icons.Filled.Alarm, "Alarm") { onAlarm(st) }
                Action(Icons.Filled.Equalizer, "EQ", onClick = onEq)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
                    CastButton()
                    Text("Cast", fontSize = 11.sp, color = colors.muted)
                }
                Action(Icons.Filled.Share, "Share") {
                    st?.let { s ->
                        val text = buildString {
                            append("Listening to ${s.name}")
                            if (s.band != Band.WEB) append(" on ${s.freqLabel}")
                            if (s.homepage.isNotBlank()) append(" — ${s.homepage}")
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share station"))
                        }
                    }
                }
                Action(Icons.Filled.Star, "Save") { vm.addToPresets(st) }
                Action(Icons.Filled.Info, "Info") { if (st != null) info = true }
            }
            androidx.compose.material3.TextButton(
                onClick = onExit,
                modifier = Modifier.align(Alignment.CenterHorizontally),
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = colors.danger),
            ) {
                Icon(Icons.Filled.PowerSettingsNew, contentDescription = null)
                Text("  Stop and exit app")
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (sleep) SleepDialog(sleepMs, onDismiss = { sleep = false }, onStart = vm::startSleep, onCancel = vm::cancelSleep)
    if (info && st != null) StationInfoDialog(st, onDismiss = { info = false }, onEditFrequency = { info = false; freq = true }, onRemoveFromDial = { vm.removeFromDial(st.uuid) })
    if (freq && st != null) FrequencyDialog(st, onDismiss = { freq = false }) { b, k -> vm.setStationFrequency(st.uuid, b, k); freq = false }
}

@Composable
private fun Action(icon: ImageVector, label: String, active: Boolean = false, danger: Boolean = false, onClick: () -> Unit) {
    val colors = LocalRadio.current
    val tint = when {
        active && danger -> colors.danger
        active -> colors.amber
        else -> colors.fg
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(colors.panel),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = tint) }
        Text(label, fontSize = 11.sp, color = colors.muted)
    }
}

@Suppress("unused")
@Composable
private fun OutlinedAction(text: String, onClick: () -> Unit) = OutlinedButton(onClick = onClick) { Text(text) }
