package com.subbu.pocketwave.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import com.subbu.pocketwave.data.Appearance
import com.subbu.pocketwave.ui.theme.AccentPalette
import com.subbu.pocketwave.ui.theme.DarkPalette
import com.subbu.pocketwave.ui.theme.LightPalette
import com.subbu.pocketwave.ui.theme.LightTextPalette
import com.subbu.pocketwave.ui.theme.Swatch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.BuildConfig
import com.subbu.pocketwave.data.LocationMode
import com.subbu.pocketwave.data.RegionChoice
import com.subbu.pocketwave.data.ThemeChoice
import com.subbu.pocketwave.data.TuningControl
import com.subbu.pocketwave.ui.theme.LocalRadio
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MoreScreen(vm: MainViewModel, onAlarm: () -> Unit, onEq: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRadio.current
    val context = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val recordings by vm.recordings.collectAsStateWithLifecycle()
    val schedules by vm.schedules.collectAsStateWithLifecycle()
    val songs by vm.songs.collectAsStateWithLifecycle()
    val recording by vm.recording.collectAsStateWithLifecycle()
    var schedule by remember { mutableStateOf(false) }
    var showSongs by remember { mutableStateOf(false) }
    var editBand by remember { mutableStateOf<com.subbu.pocketwave.data.Band?>(null) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(vm::exportTo)
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importFrom)
    }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item { SectionLabel("Tuning") }
        item {
            Choice("Tuning control", listOf("Tape dial", "Knob"), if (s.tuningControl == TuningControl.TAPE) 0 else 1) {
                vm.updateSettings { st -> st.copy(tuningControl = if (it == 0) TuningControl.TAPE else TuningControl.KNOB) }
            }
        }
        item { Toggle("Haptics on the dial", "A tick per step and a firmer click on a station", s.haptics) { v -> vm.updateSettings { it.copy(haptics = v) } } }
        item { Toggle("Static between stations", "Soft noise while tuning, like a real radio", s.staticNoise) { v -> vm.updateSettings { it.copy(staticNoise = v) } } }
        item {
            Choice("Channel steps", listOf("Auto", "Europe/Asia", "Americas"), s.region.ordinal) { i ->
                vm.updateSettings { it.copy(region = RegionChoice.entries[i]) }
            }
        }

        item { SectionLabel("Presets per band") }
        item {
            Text(
                "Each band has its own quick presets under the dial. Choose how many slots each band shows, and edit them.",
                fontSize = 12.sp, color = colors.muted,
            )
        }
        items(com.subbu.pocketwave.data.Band.entries.toList(), key = { "band" + it.name }) { b ->
            BandPresetRow(vm, b, s.slotsFor(b), onEdit = { editBand = b })
        }

        item { SectionLabel("Scanning") }
        item {
            Choice("Location for scan", listOf("Use GPS", "Country only"), if (s.locationMode == LocationMode.GPS) 0 else 1) { i ->
                vm.updateSettings { it.copy(locationMode = if (i == 0) LocationMode.GPS else LocationMode.COUNTRY) }
            }
        }
        item {
            var code by remember(s.countryCode) { mutableStateOf(s.countryCode) }
            OutlinedTextField(
                value = code,
                onValueChange = { v ->
                    code = v.take(2).uppercase(Locale.US)
                    if (code.length == 2 || code.isEmpty()) vm.updateSettings { it.copy(countryCode = code) }
                },
                label = { Text("Country code (blank = this phone's country)") },
                placeholder = { Text("IN, US, GB…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
        }
        item { Toggle("Data saver", "Prefer streams at 64 kbps or less when a station has several", s.dataSaver) { v -> vm.updateSettings { it.copy(dataSaver = v) } } }

        item { SectionLabel("Look") }
        item {
            Choice("Appearance", listOf("Light", "Dark", "Follow phone"), s.appearance.ordinal) { i ->
                vm.updateSettings { it.copy(appearance = Appearance.entries[i]) }
            }
        }
        if (s.appearance != Appearance.DARK) {
            item {
                SwatchPicker(
                    title = "Light background",
                    swatches = LightPalette,
                    selected = s.lightBgColor,
                    allowCustom = true,
                ) { argb -> vm.updateSettings { it.copy(lightBgColor = argb) } }
            }
            item {
                SwatchPicker(
                    title = "Text colour on light backgrounds",
                    swatches = LightTextPalette,
                    selected = LightTextPalette.getOrElse(s.lightText) { LightTextPalette[0] }.argb,
                ) { argb ->
                    val i = LightTextPalette.indexOfFirst { it.argb == argb }.coerceAtLeast(0)
                    vm.updateSettings { it.copy(lightText = i) }
                }
            }
        }
        if (s.appearance != Appearance.LIGHT) {
            item {
                SwatchPicker(
                    title = "Dark background",
                    swatches = DarkPalette,
                    selected = if (s.theme == ThemeChoice.AMOLED) 0xFF000000.toInt() else s.bgColor,
                    allowCustom = true,
                ) { argb ->
                    vm.updateSettings { it.copy(bgColor = argb, theme = if (it.theme == ThemeChoice.AMOLED) ThemeChoice.DARK else it.theme) }
                }
            }
        }
        item {
            val accents = AccentPalette.map { Swatch(it.name, if (colors.isLight) it.onLight else it.onDark) }
            SwatchPicker(
                title = "Accent (needle and buttons)",
                swatches = accents,
                selected = accents.getOrElse(s.accent) { accents[0] }.argb,
            ) { argb ->
                val i = accents.indexOfFirst { it.argb == argb }.coerceAtLeast(0)
                vm.updateSettings { it.copy(accent = i) }
            }
        }
        item { LookPreview() }
        item {
            Toggle(
                "Material You accents", "Tint buttons with your wallpaper colours (Android 12+). The dial keeps its amber needle.",
                s.theme == ThemeChoice.DYNAMIC,
            ) { on -> vm.updateSettings { it.copy(theme = if (on) ThemeChoice.DYNAMIC else ThemeChoice.DARK) } }
        }

        item { SectionLabel("Alarm and sound") }
        item { Row2("Radio alarm", s.alarm.describe() + if (s.alarm.enabled && s.alarm.stationName.isNotBlank()) " · ${s.alarm.stationName}" else "", onAlarm) }
        item { Row2("Equalizer", s.eq.describe(), onEq) }

        item { SectionLabel("Recordings") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (recording) "Recording now…" else "Saved to Music/SubbuPocketWave",
                    color = if (recording) colors.danger else colors.muted, fontSize = 13.sp, modifier = Modifier.weight(1f),
                )
                if (recording) TextButton(onClick = vm::toggleRecord) { Text("Stop") }
                TextButton(onClick = { schedule = true }) { Text("Schedule") }
            }
        }
        items(schedules, key = { "s" + it.id }) { sc ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(sc.stationName, fontWeight = FontWeight.SemiBold)
                    Text("${fmt.format(Date(sc.startAt))} · ${sc.durationMin} min", fontSize = 12.sp, color = colors.muted)
                }
                TextButton(onClick = { vm.cancelSchedule(sc) }) { Text("Cancel") }
            }
        }
        if (recordings.isEmpty()) item { Text("No recordings yet. Use Record on the now-playing screen.", fontSize = 13.sp, color = colors.muted) }
        items(recordings, key = { "r" + it.id }) { r ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(r.stationName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${fmt.format(Date(r.startedAt))} · ${r.durationSec / 60} min · ${r.sizeBytes / (1024 * 1024)} MB",
                        fontSize = 12.sp, color = colors.muted,
                    )
                }
                IconButton(onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(r.uri), r.mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }.onFailure { vm.say("No app found to play this recording") }
                }) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play recording") }
                IconButton(onClick = { vm.deleteRecording(r) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete recording") }
            }
        }

        item { SectionLabel("Song history") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${songs.size} songs heard", color = colors.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { showSongs = !showSongs }) { Text(if (showSongs) "Hide" else "Show") }
                if (songs.isNotEmpty()) TextButton(onClick = vm::clearSongs) { Text("Clear") }
            }
        }
        if (showSongs) {
            items(songs.take(150), key = { "g" + it.id }) { song ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${song.stationName} · ${fmt.format(Date(song.playedAt))}", fontSize = 11.sp, color = colors.muted)
                    }
                    TextButton(onClick = { open(context, "https://www.youtube.com/results?search_query=" + Uri.encode(song.title)) }) { Text("YouTube") }
                    TextButton(onClick = { open(context, "https://open.spotify.com/search/" + Uri.encode(song.title)) }) { Text("Spotify") }
                }
            }
        }

        item { SectionLabel("Backup") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { exporter.launch("SubbuPocketWave-presets.json") }) { Text("Export presets") }
                TextButton(onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Import presets") }
            }
        }

        item { SectionLabel("About") }
        item {
            Column(Modifier.padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("SubbuPocketWave ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.SemiBold)
                Text(
                    "Plays the internet streams of FM, AM and shortwave stations and places them on a real dial. " +
                        "Phones like the Galaxy S24 Ultra have no radio receiver, so nothing here is received over the air. " +
                        "Station directory: radio-browser.info (community-run, free).",
                    fontSize = 13.sp, color = colors.muted,
                )
                TextButton(onClick = { open(context, "https://www.radio-browser.info") }) { Text("Visit radio-browser.info") }
            }
        }
    }

    if (schedule) ScheduleDialog(vm, null, onDismiss = { schedule = false })
    editBand?.let { b -> SlotEditorDialog(vm, b, onDismiss = { editBand = null }) }
}

@Composable
private fun BandPresetRow(vm: MainViewModel, band: com.subbu.pocketwave.data.Band, count: Int, onEdit: () -> Unit) {
    val colors = LocalRadio.current
    val slots by vm.slotsOf(band).collectAsStateWithLifecycle(emptyList())
    val used = slots.count { it.preset.position < count }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(band.chipLabel, fontWeight = FontWeight.SemiBold)
            Text("$used of $count slots used", fontSize = 12.sp, color = colors.muted)
        }
        IconButton(
            onClick = { vm.setSlotCount(band, count - 1) },
            enabled = count > com.subbu.pocketwave.data.Settings.MIN_SLOTS,
        ) { Icon(Icons.Filled.Remove, contentDescription = "Fewer ${band.label} slots") }
        Text("$count", fontFamily = com.subbu.pocketwave.ui.theme.MonoFamily, fontSize = 16.sp, modifier = Modifier.width(28.dp))
        IconButton(
            onClick = { vm.setSlotCount(band, count + 1) },
            enabled = count < com.subbu.pocketwave.data.Settings.MAX_SLOTS,
        ) { Icon(Icons.Filled.Add, contentDescription = "More ${band.label} slots") }
        TextButton(onClick = onEdit) { Text("Edit") }
    }
    HorizontalDivider(color = colors.line)
}

private fun open(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** A row of colour swatches; optionally a custom hex colour too. */
@Composable
private fun SwatchPicker(
    title: String,
    swatches: List<Swatch>,
    selected: Int,
    allowCustom: Boolean = false,
    onPick: (Int) -> Unit,
) {
    val colors = LocalRadio.current
    var hex by remember(selected) { mutableStateOf(String.format(Locale.US, "%06X", selected and 0xFFFFFF)) }
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            swatches.forEach { sw ->
                val on = sw.argb == selected
                val c = androidx.compose.ui.graphics.Color(sw.argb)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(64.dp)
                        .clickable(onClickLabel = "Use ${sw.name} background") { onPick(sw.argb) },
                ) {
                    androidx.compose.foundation.layout.Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(c)
                            .border(if (on) 3.dp else 1.dp, if (on) colors.amber else colors.line, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (on) Icon(
                            Icons.Filled.Check, contentDescription = "Selected",
                            tint = if (c.luminance() > 0.45f) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color.White,
                        )
                    }
                    Text(sw.name, fontSize = 11.sp, color = if (on) colors.amber else colors.muted, maxLines = 1)
                }
            }
        }
        if (allowCustom) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = hex,
                onValueChange = { v -> hex = v.removePrefix("#").filter { it.isLetterOrDigit() }.take(6).uppercase(Locale.US) },
                label = { Text("Custom colour (hex)") },
                prefix = { Text("#") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                enabled = hex.length == 6 && hex.toLongOrNull(16) != null,
                onClick = { hex.toLongOrNull(16)?.let { onPick((0xFF000000L or it).toInt()) } },
            ) { Text("Apply") }
        }
    }
    HorizontalDivider(color = colors.line)
}

/** A small sample of the tuner in the chosen colours. */
@Composable
private fun LookPreview() {
    val colors = LocalRadio.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .background(colors.panel)
            .border(1.dp, colors.line, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("PREVIEW", fontSize = 10.sp, color = colors.muted, letterSpacing = 1.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            Text("98.3", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = colors.fg, fontFamily = com.subbu.pocketwave.ui.theme.MonoFamily)
            Text(" MHz", fontSize = 13.sp, color = colors.muted, modifier = Modifier.padding(bottom = 5.dp))
        }
        Text("Sample station · sample song", fontSize = 13.sp, color = colors.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Box(Modifier.width(3.dp).size(3.dp, 26.dp).background(colors.amber))
            Text("Needle and buttons", fontSize = 12.sp, color = colors.amber)
        }
        Text(
            "Panels, lines and text adjust to the background so everything stays readable.",
            fontSize = 11.sp, color = colors.muted,
        )
    }
}

@Composable
private fun Toggle(title: String, body: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val colors = LocalRadio.current
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(body, fontSize = 12.sp, color = colors.muted)
        }
        Switch(checked = value, onCheckedChange = onChange)
    }
    HorizontalDivider(color = colors.line)
}

@Composable
private fun Choice(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, label ->
                SegmentedButton(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    shape = SegmentedButtonDefaults.itemShape(i, options.size),
                ) { Text(label, fontSize = 12.sp, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun Row2(title: String, value: String, onClick: () -> Unit) {
    val colors = LocalRadio.current
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f))
        Text(value, color = colors.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    HorizontalDivider(color = colors.line)
}
