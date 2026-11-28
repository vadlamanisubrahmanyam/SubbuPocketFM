package com.subbu.pocketwave.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.data.AlarmSettings
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.EqSettings
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.data.FrequencyParser
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.ui.theme.LocalRadio
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
fun TextInputDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ChoiceDialog(title: String, options: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (options.isEmpty()) Text("There are no other folders. Create one on the Stations tab.")
                options.forEach { o ->
                    Text(o, modifier = Modifier.fillMaxWidth().clickable { onPick(o) }.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Lets the user say where a station is on the dial, e.g. after finding it by name. */
@Composable
fun FrequencyDialog(st: StationEntity, onDismiss: () -> Unit, onSave: (Band, Int) -> Unit) {
    var text by remember { mutableStateOf(if (st.band == Band.WEB) "" else FreqFormat.number(st.band, st.khz)) }
    var web by remember { mutableStateOf(st.band == Band.WEB) }
    val parsed = FrequencyParser.fromQuery(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Band and frequency") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(st.name, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = web, onCheckedChange = { web = it })
                    Text("  Internet only (Web band)")
                }
                if (!web) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it }, singleLine = true,
                        label = { Text("e.g. 90.4, 1017, 9.41") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Text(
                        parsed?.let { "→ ${it.band.chipLabel} ${FreqFormat.full(it.band, it.khz)}" } ?: "Not a broadcast frequency yet",
                        color = LocalRadio.current.muted, fontSize = 13.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = web || parsed != null,
                onClick = { if (web) onSave(Band.WEB, 0) else parsed?.let { onSave(it.band, it.khz) } },
            ) { Text("Place on dial") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SleepDialog(remainingMs: Long, onDismiss: () -> Unit, onStart: (Int) -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sleep timer") },
        text = {
            Column {
                if (remainingMs > 0) Text("Fading out in ${(remainingMs / 60000) + 1} min", color = LocalRadio.current.amber)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60, 90, 120).forEach { m ->
                        FilterChip(selected = false, onClick = { onStart(m); onDismiss() }, label = { Text("$m min") })
                    }
                }
            }
        },
        confirmButton = { if (remainingMs > 0) TextButton(onClick = { onCancel(); onDismiss() }) { Text("Turn off") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

private val dayNames = listOf("M", "T", "W", "T", "F", "S", "S")

@Composable
fun AlarmDialog(vm: MainViewModel, suggested: StationEntity?, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val presets by vm.presets.collectAsStateWithLifecycle()
    val slots by vm.slots.collectAsStateWithLifecycle()
    val a = settings.alarm
    val time = rememberTimePickerState(a.hour, a.minute, is24Hour = false)
    var days by remember { mutableIntStateOf(a.days) }
    var fade by remember { mutableFloatStateOf(a.fadeSec.toFloat()) }
    var stationUuid by remember { mutableStateOf(suggested?.uuid ?: a.stationUuid) }
    var stationName by remember { mutableStateOf(suggested?.name ?: a.stationName) }
    var pick by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Radio alarm") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TimePicker(state = time)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    dayNames.forEachIndexed { i, d ->
                        FilterChip(
                            selected = (days shr i) and 1 == 1,
                            onClick = { days = days xor (1 shl i) },
                            label = { Text(d) },
                        )
                    }
                }
                Text(if (days == 0) "Rings once" else "Repeats on the selected days", fontSize = 12.sp, color = LocalRadio.current.muted)
                Text("Station: ${stationName.ifBlank { "last station played" }}", fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { pick = !pick }) { Text(if (pick) "Hide presets" else "Choose from presets") }
                if (pick) {
                    (slots + presets).mapNotNull { it.station }.distinctBy { it.uuid }.forEach { st ->
                        Text(
                            "${st.freqLabel}  ${st.name}",
                            modifier = Modifier.fillMaxWidth().clickable { stationUuid = st.uuid; stationName = st.name; pick = false }.padding(vertical = 8.dp),
                        )
                    }
                }
                Text("Fade in over ${fade.roundToInt()} s")
                Slider(value = fade, onValueChange = { fade = it }, valueRange = 0f..180f, steps = 11)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.saveAlarm(a.copy(enabled = true, hour = time.hour, minute = time.minute, days = days,
                    stationUuid = stationUuid, stationName = stationName, fadeSec = fade.roundToInt()))
                onDismiss()
            }) { Text("Set alarm") }
        },
        dismissButton = {
            Row {
                if (a.enabled) TextButton(onClick = { vm.saveAlarm(a.copy(enabled = false)); onDismiss() }) { Text("Turn off") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun EqDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val info by vm.eqInfo.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val eq = settings.eq
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Equalizer") },
        text = {
            val i = info
            if (i == null) {
                Text("Start playing a station to use the equalizer. It is not available while casting.")
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = eq.enabled, onCheckedChange = { vm.setEq(eq.copy(enabled = it)) })
                        Text("  On")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        i.presets.forEachIndexed { idx, name ->
                            FilterChip(
                                selected = eq.preset == idx,
                                onClick = { vm.setEq(eq.copy(enabled = true, preset = idx)) },
                                label = { Text(name) },
                            )
                        }
                        FilterChip(selected = eq.preset < 0, onClick = { vm.setEq(eq.copy(enabled = true, preset = -1, levels = i.levels)) }, label = { Text("Custom") })
                    }
                    i.centersHz.forEachIndexed { b, hz ->
                        val level = (if (eq.preset < 0) eq.levels.getOrNull(b) else null) ?: i.levels.getOrNull(b) ?: 0
                        Text(if (hz >= 1000) "${hz / 1000} kHz" else "$hz Hz", fontSize = 12.sp)
                        Slider(
                            value = level.toFloat(),
                            onValueChange = { v ->
                                val base = if (eq.levels.size == i.bands) eq.levels else i.levels
                                val next = base.toMutableList().also { it[b] = v.roundToInt() }
                                vm.setEq(eq.copy(enabled = true, preset = -1, levels = next))
                            },
                            valueRange = i.minLevel.toFloat()..i.maxLevel.toFloat(),
                        )
                    }
                    if (i.bassSupported) {
                        Text("Bass boost", fontSize = 12.sp)
                        Slider(value = eq.bass.toFloat(), onValueChange = { vm.setEq(eq.copy(enabled = true, bass = it.roundToInt())) }, valueRange = 0f..1000f)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
fun StationInfoDialog(st: StationEntity, onDismiss: () -> Unit, onEditFrequency: () -> Unit, onRemoveFromDial: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(st.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val rows = listOf(
                    "Dial" to if (st.band == Band.WEB) "Web" else "${st.band.chipLabel} ${FreqFormat.full(st.band, st.khz)}",
                    "Where" to st.place,
                    "Language" to st.language,
                    "Stream" to listOf(st.codec, if (st.bitrate > 0) "${st.bitrate} kbps" else "", if (st.hls) "HLS" else "").filter { it.isNotBlank() }.joinToString(" · "),
                    "Website" to st.homepage,
                    "Tags" to st.tags,
                ).filter { it.second.isNotBlank() }
                rows.forEach { (k, v) ->
                    Row {
                        Text(k, color = LocalRadio.current.muted, modifier = Modifier.width(80.dp), fontSize = 13.sp)
                        Text(v, fontSize = 13.sp)
                    }
                }
                Text("Station data from radio-browser.info", color = LocalRadio.current.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = onEditFrequency) { Text("Set frequency") } },
        dismissButton = {
            Row {
                if (st.onDial) TextButton(onClick = { onRemoveFromDial(); onDismiss() }) { Text("Remove from dial") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

@Composable
fun ScheduleDialog(vm: MainViewModel, initial: StationEntity?, onDismiss: () -> Unit) {
    val presets by vm.presets.collectAsStateWithLifecycle()
    val slots by vm.slots.collectAsStateWithLifecycle()
    val now = remember { Calendar.getInstance() }
    val time = rememberTimePickerState(now.get(Calendar.HOUR_OF_DAY), (now.get(Calendar.MINUTE) / 5 * 5 + 5) % 60, is24Hour = false)
    var minutes by remember { mutableFloatStateOf(60f) }
    var station by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule a recording") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).heightIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TimePicker(state = time)
                Text("Length: ${minutes.roundToInt()} min")
                Slider(value = minutes, onValueChange = { minutes = it }, valueRange = 5f..240f, steps = 46)
                Text("Station: ${station?.name ?: "choose one"}", fontWeight = FontWeight.SemiBold)
                (slots + presets).mapNotNull { it.station }.distinctBy { it.uuid }.forEach { st ->
                    Text(
                        "${st.freqLabel}  ${st.name}",
                        color = if (st.uuid == station?.uuid) LocalRadio.current.amber else LocalRadio.current.fg,
                        modifier = Modifier.fillMaxWidth().clickable { station = st }.padding(vertical = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = station != null, onClick = {
                val st = station ?: return@TextButton
                val c = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, time.hour); set(Calendar.MINUTE, time.minute)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    if (timeInMillis < System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                }
                vm.scheduleRecording(st, c.timeInMillis, minutes.roundToInt())
                onDismiss()
            }) { Text("Schedule") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Settings → Presets per band → Edit: choose, reorder, rename and clear a band's slots. */
@Composable
fun SlotEditorDialog(vm: MainViewModel, band: Band, onDismiss: () -> Unit) {
    val colors = LocalRadio.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val slots by vm.slotsOf(band).collectAsStateWithLifecycle(emptyList())
    val count = settings.slotsFor(band)
    val byPos = slots.associateBy { it.preset.position }
    val hidden = slots.count { it.preset.position >= count }
    var pickFor by remember { mutableStateOf<Int?>(null) }
    var rename by remember { mutableStateOf<com.subbu.pocketwave.data.PresetWithStation?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${band.chipLabel} presets") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                for (i in 0 until count) {
                    val p = byPos[i]
                    val st = p?.station
                    Row(
                        Modifier.fillMaxWidth().clickable { pickFor = i }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("P${i + 1}", fontFamily = com.subbu.pocketwave.ui.theme.MonoFamily, color = colors.muted, modifier = Modifier.width(36.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p?.title ?: "Empty", fontWeight = if (st != null) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (st != null) colors.fg else colors.muted, maxLines = 1)
                            Text(
                                if (st == null) "Tap to choose a station" else if (st.band == Band.WEB) "Web" else st.freqLabel,
                                fontSize = 12.sp, color = colors.muted,
                            )
                        }
                        if (st != null) {
                            IconButton(onClick = { vm.moveSlot(band, i, i - 1) }, enabled = i > 0) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up")
                            }
                            IconButton(onClick = { vm.moveSlot(band, i, i + 1) }, enabled = i < count - 1) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down")
                            }
                            IconButton(onClick = { rename = p }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Rename")
                            }
                            IconButton(onClick = { vm.clearSlotAt(band, i) }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear slot")
                            }
                        }
                    }
                }
                if (hidden > 0) {
                    Text(
                        "$hidden more stored beyond P$count. Add slots in Settings to show them.",
                        fontSize = 12.sp, color = colors.muted, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )

    pickFor?.let { index ->
        StationPickerDialog(vm, band, title = "${band.label} P${index + 1}", onDismiss = { pickFor = null }) { st ->
            vm.setSlotStation(band, index, st)
            pickFor = null
        }
    }
    rename?.let { p ->
        TextInputDialog("Preset name", p.title, "Save", onDismiss = { rename = null }) { vm.renamePreset(p.preset, it); rename = null }
    }
}

@Composable
private fun StationPickerDialog(vm: MainViewModel, band: Band, title: String, onDismiss: () -> Unit, onPick: (StationEntity) -> Unit) {
    val colors = LocalRadio.current
    var all by remember { mutableStateOf<List<StationEntity>?>(null) }
    var filter by remember { mutableStateOf("") }
    androidx.compose.runtime.LaunchedEffect(band) { all = vm.candidatesFor(band) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 520.dp)) {
                OutlinedTextField(value = filter, onValueChange = { filter = it }, singleLine = true, label = { Text("Filter by name or frequency") })
                val list = all
                when {
                    list == null -> Text("Loading…", color = colors.muted, modifier = Modifier.padding(top = 8.dp))
                    list.isEmpty() -> Text(
                        "No ${band.chipLabel} stations yet. Scan the band on the tuner, or find one with Search and use Set band and frequency.",
                        color = colors.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                    else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                        list.filter { filter.isBlank() || it.name.contains(filter, true) || it.freqLabel.contains(filter, true) }.forEach { st ->
                            StationRow(st, onClick = { onPick(st) })
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Applies [EqSettings] defaults so unused imports stay meaningful for previews. */
internal fun EqSettings.describe(): String = if (!enabled) "Off" else if (preset >= 0) "Preset" else "Custom"

internal fun AlarmSettings.describe(): String {
    if (!enabled) return "Off"
    val h = if (hour % 12 == 0) 12 else hour % 12
    val ampm = if (hour < 12) "AM" else "PM"
    val d = if (days == 0) "once" else if (days == 0b1111111) "every day" else if (days == 0b0011111) "weekdays"
    else dayNames.filterIndexed { i, _ -> (days shr i) and 1 == 1 }.joinToString(" ")
    return String.format(java.util.Locale.US, "%d:%02d %s, %s", h, minute, ampm, d)
}
