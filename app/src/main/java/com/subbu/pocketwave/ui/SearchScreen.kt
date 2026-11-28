package com.subbu.pocketwave.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.FreqFormat
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.ui.theme.LocalRadio
import com.subbu.pocketwave.ui.theme.MonoFamily

@Composable
fun SearchScreen(vm: MainViewModel, onTuned: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRadio.current
    val q by vm.query.collectAsStateWithLifecycle()
    val ui by vm.search.collectAsStateWithLifecycle()
    val bandFilter by vm.searchBand.collectAsStateWithLifecycle()
    val mine by vm.searchMyCountry.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val np by vm.nowPlaying.collectAsStateWithLifecycle()
    var keypad by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { vm.query.value = it }
        }
    }

    fun pick(st: StationEntity) {
        vm.rememberSearch(q)
        vm.playStation(st)
        if (st.onDial) onTuned()
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = q,
            onValueChange = { vm.query.value = it },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            singleLine = true,
            readOnly = keypad,
            placeholder = { Text("90.4, 1017 kHz, 9.41 or a station name") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                Row {
                    if (q.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") }
                    IconButton(onClick = {
                        runCatching {
                            voice.launch(
                                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a station name or frequency")
                            )
                        }.onFailure { vm.say("Voice search is not available on this device") }
                    }) { Icon(Icons.Filled.Mic, contentDescription = "Voice search") }
                    IconButton(onClick = { keypad = !keypad; if (keypad) keyboard?.hide() }) {
                        Icon(if (keypad) Icons.Filled.Keyboard else Icons.Filled.Dialpad, contentDescription = if (keypad) "Use keyboard" else "Use frequency keypad")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.rememberSearch(q); keyboard?.hide() }),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = colors.amber, unfocusedBorderColor = colors.line),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            item { FilterChip(selected = bandFilter == null, onClick = { vm.searchBand.value = null }, label = { Text("All bands") }) }
            items(Band.entries) { b ->
                FilterChip(selected = bandFilter == b, onClick = { vm.searchBand.value = if (bandFilter == b) null else b }, label = { Text(b.chipLabel) })
            }
            item { FilterChip(selected = mine, onClick = { vm.searchMyCountry.value = !mine }, label = { Text("My country") }) }
        }

        if (ui.loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.teal)

        LazyColumn(Modifier.weight(1f)) {
            if (q.isBlank()) {
                if (settings.recentSearches.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionLabel("Recent searches", Modifier.weight(1f))
                            TextButton(onClick = { vm.clearSearches() }) { Text("Clear") }
                        }
                    }
                    items(settings.recentSearches) { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.query.value = s }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.History, contentDescription = null, tint = colors.muted)
                            Text("  $s", color = colors.fg)
                        }
                    }
                } else {
                    item {
                        EmptyNote(
                            "Search by frequency or name",
                            "Type 90.4 to jump to that FM frequency, 1017 for medium wave, 9.41 for shortwave, or part of a station name.",
                            Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
            ui.error?.let { e -> item { Text(e, color = colors.danger, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)) } }

            ui.parsed?.let { t ->
                item {
                    Button(
                        onClick = { vm.rememberSearch(q); vm.jumpTo(t.band, t.khz); onTuned() },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    ) { Text("Tune to ${FreqFormat.full(t.band, t.khz)}", fontFamily = MonoFamily) }
                }
                item { SectionLabel("Exact frequency") }
                if (ui.exact.isEmpty() && !ui.loading) {
                    item { Text("Nothing stored on ${FreqFormat.full(t.band, t.khz)} yet. Scan the band or search by name.", color = colors.muted, fontSize = 13.sp) }
                }
                items(ui.exact, key = { "e" + it.uuid }) { st ->
                    StationRow(st, onClick = { pick(st) }, playing = st.uuid == np.stationUuid, onAdd = { vm.addToPresets(st) })
                }
                if (ui.nearby.isNotEmpty()) {
                    item { SectionLabel("Nearby on the dial") }
                    items(ui.nearby, key = { "n" + it.uuid }) { st ->
                        StationRow(st, onClick = { pick(st) }, playing = st.uuid == np.stationUuid, onAdd = { vm.addToPresets(st) })
                    }
                }
            }
            if (ui.byName.isNotEmpty()) {
                item { SectionLabel(if (ui.parsed != null) "Names containing \"$q\"" else "Stations") }
                items(ui.byName, key = { "b" + it.uuid }) { st ->
                    StationRow(st, onClick = { pick(st) }, playing = st.uuid == np.stationUuid, onAdd = { vm.addToPresets(st) })
                }
            } else if (q.isNotBlank() && ui.parsed == null && !ui.loading) {
                item { Text("No stations match \"$q\".", color = colors.muted, modifier = Modifier.padding(vertical = 12.dp)) }
            }
        }

        if (keypad) {
            Keypad(
                onKey = { k -> vm.query.value = q + k },
                onBackspace = { vm.query.value = q.dropLast(1) },
                onTune = {
                    ui.parsed?.let { t -> vm.rememberSearch(q); vm.jumpTo(t.band, t.khz); onTuned() }
                        ?: vm.say("Type a frequency like 90.4 or 1017")
                },
            )
        }
    }
}

@Composable
private fun Keypad(onKey: (String) -> Unit, onBackspace: () -> Unit, onTune: () -> Unit) {
    val colors = LocalRadio.current
    val rows = listOf(
        listOf("7", "8", "9", "⌫"),
        listOf("4", "5", "6", "."),
        listOf("1", "2", "3", "0"),
    )
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.panel)
                            .clickable(onClickLabel = if (k == "⌫") "Delete" else k) { if (k == "⌫") onBackspace() else onKey(k) }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (k == "⌫") Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = "Delete", tint = colors.fg)
                        else Text(k, fontFamily = MonoFamily, fontSize = 20.sp, color = colors.fg)
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.amber)
                .clickable(onClickLabel = "Tune", onClick = onTune)
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text("Tune", color = colors.onAmber, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
    }
}
