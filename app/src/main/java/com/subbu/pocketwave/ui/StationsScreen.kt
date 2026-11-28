package com.subbu.pocketwave.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.data.PresetWithStation
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.ui.theme.LocalRadio
import com.subbu.pocketwave.ui.theme.MonoFamily

private const val RECENT = "\u0000recent"

@Composable
fun StationsScreen(vm: MainViewModel, onAdd: () -> Unit, onPlayed: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRadio.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val presets by vm.presets.collectAsStateWithLifecycle()
    val recents by vm.recents.collectAsStateWithLifecycle()
    val np by vm.nowPlaying.collectAsStateWithLifecycle()
    var showRecent by remember { mutableStateOf(false) }
    var newFolder by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    var renameFolder by remember { mutableStateOf<String?>(null) }
    var presetMenu by remember { mutableStateOf<PresetWithStation?>(null) }
    var renamePreset by remember { mutableStateOf<PresetWithStation?>(null) }
    var moveFolder by remember { mutableStateOf<PresetWithStation?>(null) }
    var editFreq by remember { mutableStateOf<StationEntity?>(null) }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            items(settings.folders) { f ->
                Box {
                    FilterChip(
                        selected = !showRecent && f == settings.activeFolder,
                        onClick = { showRecent = false; vm.setActiveFolder(f) },
                        label = {
                            Text(
                                f,
                                modifier = Modifier.combinedClickable(
                                    onClick = { showRecent = false; vm.setActiveFolder(f) },
                                    onLongClick = { folderMenu = f },
                                    onLongClickLabel = "Folder options",
                                ),
                            )
                        },
                    )
                    DropdownMenu(expanded = folderMenu == f, onDismissRequest = { folderMenu = null }) {
                        DropdownMenuItem(text = { Text("Rename folder") }, onClick = { renameFolder = f; folderMenu = null })
                        if (settings.folders.size > 1) {
                            DropdownMenuItem(text = { Text("Delete folder and its presets") }, onClick = { vm.deleteFolder(f); folderMenu = null })
                        }
                    }
                }
            }
            item { FilterChip(selected = showRecent, onClick = { showRecent = true }, label = { Text("Recent") }) }
            item {
                FilterChip(
                    selected = false, onClick = { newFolder = true },
                    label = { Text("Folder") },
                    leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                )
            }
        }

        if (showRecent) {
            if (recents.isEmpty()) {
                EmptyNote("Nothing played yet", "Stations you listen to show up here.")
            }
            LazyColumn(Modifier.weight(1f)) {
                items(recents, key = { it.uuid }) { st ->
                    StationRow(st, onClick = { vm.playStation(st); onPlayed() }, playing = st.uuid == np.stationUuid, onAdd = { vm.addToPresets(st) })
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(104.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(presets, key = { it.preset.id }) { p ->
                    Box {
                        PresetTile(
                            p = p,
                            playing = p.station?.uuid == np.stationUuid,
                            onClick = { vm.playPreset(p); onPlayed() },
                            onLongClick = { presetMenu = p },
                        )
                        DropdownMenu(expanded = presetMenu?.preset?.id == p.preset.id, onDismissRequest = { presetMenu = null }) {
                            DropdownMenuItem(text = { Text("Rename") }, onClick = { renamePreset = p; presetMenu = null })
                            DropdownMenuItem(text = { Text("Move earlier") }, onClick = { vm.shiftPreset(p.preset, -1); presetMenu = null })
                            DropdownMenuItem(text = { Text("Move later") }, onClick = { vm.shiftPreset(p.preset, 1); presetMenu = null })
                            DropdownMenuItem(text = { Text("Move to folder…") }, onClick = { moveFolder = p; presetMenu = null })
                            p.station?.let { st ->
                                DropdownMenuItem(text = { Text("Set band and frequency…") }, onClick = { editFreq = st; presetMenu = null })
                            }
                            DropdownMenuItem(text = { Text("Remove from presets") }, onClick = { vm.deletePreset(p.preset); presetMenu = null })
                        }
                    }
                }
                item {
                    Box(
                        Modifier
                            .heightIn(min = 84.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
                            .combinedClickable(onClick = onAdd, onClickLabel = "Find a station to add"),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Add, contentDescription = "Add station", tint = colors.muted) }
                }
            }
            Text(
                "Hold a tile to rename, reorder, move or remove it.",
                fontSize = 11.sp, color = colors.muted, modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }

    if (newFolder) {
        TextInputDialog("New folder", "", "Create", onDismiss = { newFolder = false }) { vm.addFolder(it); newFolder = false }
    }
    renameFolder?.let { f ->
        TextInputDialog("Rename folder", f, "Rename", onDismiss = { renameFolder = null }) { vm.renameFolder(f, it); renameFolder = null }
    }
    renamePreset?.let { p ->
        TextInputDialog("Preset name", p.title, "Save", onDismiss = { renamePreset = null }) { vm.renamePreset(p.preset, it); renamePreset = null }
    }
    moveFolder?.let { p ->
        ChoiceDialog(
            title = "Move to folder",
            options = settings.folders.filter { it != p.preset.folder },
            onDismiss = { moveFolder = null },
        ) { f -> vm.movePreset(p.preset, f); moveFolder = null }
    }
    editFreq?.let { st ->
        FrequencyDialog(st, onDismiss = { editFreq = null }) { b, k -> vm.setStationFrequency(st.uuid, b, k); editFreq = null }
    }
}

@Composable
private fun PresetTile(p: PresetWithStation, playing: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = LocalRadio.current
    val st = p.station
    Column(
        Modifier
            .heightIn(min = 84.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.panel)
            .border(1.dp, if (playing) colors.amber else colors.line, RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Preset options")
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            when {
                st == null -> "—"
                st.band == Band.WEB -> "WEB"
                else -> FreqFormat.number(st.band, st.khz)
            },
            fontFamily = MonoFamily, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = colors.fg,
        )
        Text(
            if (st == null || st.band == Band.WEB) "" else st.band.chipLabel,
            fontFamily = MonoFamily, fontSize = 10.sp, color = colors.muted,
        )
        Text(p.title, fontSize = 12.sp, color = colors.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
