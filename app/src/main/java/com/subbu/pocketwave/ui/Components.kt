package com.subbu.pocketwave.ui

import android.view.ContextThemeWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import coil.compose.AsyncImage
import com.google.android.gms.cast.framework.CastButtonFactory
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.PresetWithStation
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.ui.theme.LocalRadio
import com.subbu.pocketwave.ui.theme.MonoFamily
import java.util.Locale

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall,
        color = LocalRadio.current.muted,
        modifier = modifier.padding(top = 12.dp, bottom = 6.dp),
    )
}

@Composable
fun BandSelector(selected: Band, bands: List<Band>, onSelect: (Band) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalRadio.current
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(colors.panel)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        bands.forEach { b ->
            val on = b == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) colors.amber else colors.panel)
                    .clickable(role = Role.Tab) { onSelect(b) }
                    .padding(vertical = 9.dp)
                    .semantics { contentDescription = "${b.chipLabel} band" + if (on) ", selected" else "" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    b.label,
                    color = if (on) colors.onAmber else colors.muted,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
            }
        }
    }
}

@Composable
fun SignalBars(level: Int, modifier: Modifier = Modifier) {
    val colors = LocalRadio.current
    Row(modifier.height(14.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        listOf(5, 8, 11, 14).forEachIndexed { i, h ->
            Box(
                Modifier
                    .width(3.dp)
                    .height(h.dp)
                    .background(if (i < level) colors.teal else colors.line)
            )
        }
    }
}

fun signalLevel(st: StationEntity?, playing: Boolean): Int = when {
    st == null -> 0
    !playing -> 1
    st.bitrate >= 128 -> 4
    st.bitrate >= 64 -> 3
    else -> 2
}

@Composable
fun StationLogo(st: StationEntity?, size: Int = 40) {
    val colors = LocalRadio.current
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.panel),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            initials(st?.name.orEmpty()),
            color = colors.muted, fontWeight = FontWeight.Bold, fontSize = (size / 3.2).sp,
        )
        if (st != null && st.favicon.startsWith("http")) {
            AsyncImage(model = st.favicon, contentDescription = null, modifier = Modifier.size(size.dp))
        }
    }
}

fun initials(name: String): String =
    name.split(' ', '-', '.').filter { it.isNotBlank() && it.first().isLetterOrDigit() }.take(2)
        .joinToString("") { it.first().uppercase() }.ifBlank { "FM" }

@Composable
fun StationRow(
    st: StationEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    onAdd: (() -> Unit)? = null,
) {
    val colors = LocalRadio.current
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StationLogo(st)
        Column(Modifier.weight(1f)) {
            Text(st.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                color = if (playing) colors.amber else colors.fg)
            val bits = listOfNotNull(
                st.place.ifBlank { null },
                st.distanceKm?.let { "${it.toInt()} km" },
                if (st.bitrate > 0) "${st.bitrate} kbps" else null,
                st.codec.ifBlank { null },
            ).joinToString(" · ")
            Text(bits, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.muted, fontSize = 12.sp)
        }
        FreqBadge(st)
        if (onAdd != null) {
            IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add ${st.name} to presets", tint = colors.muted) }
        }
    }
}

@Composable
fun FreqBadge(st: StationEntity) {
    val colors = LocalRadio.current
    val label = if (st.band == Band.WEB) "WEB" else st.freqLabel
    Text(
        label,
        fontFamily = MonoFamily, fontSize = 12.sp, color = colors.amber,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.panel)
            .padding(horizontal = 7.dp, vertical = 4.dp),
    )
}

/** The six quick preset buttons under the dial. Tap to play, hold to store the current station. */
@Composable
fun PresetStrip(
    presets: List<PresetWithStation>,
    playingUuid: String,
    onTap: (PresetWithStation) -> Unit,
    onHold: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRadio.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0 until 6) {
            val p = presets.getOrNull(i)
            val on = p != null && p.station?.uuid == playingUuid
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.panel)
                    .border(1.dp, if (on) colors.amber else colors.line, RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClick = { if (p != null) onTap(p) else onHold(i) },
                        onLongClick = { onHold(i) },
                        onClickLabel = if (p != null) "Play" else "Save current station",
                        onLongClickLabel = "Save current station here",
                    )
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val st = p?.station
                Text(
                    when {
                        st == null -> "+"
                        st.band == Band.WEB -> "W"
                        st.band == Band.SW -> String.format(Locale.US, "%.2f", st.khz / 1000.0)
                        else -> com.subbu.pocketwave.data.FreqFormat.number(st.band, st.khz)
                    },
                    fontFamily = MonoFamily, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = colors.fg, maxLines = 1,
                )
                Text("P${i + 1}", fontFamily = MonoFamily, fontSize = 10.sp, color = colors.muted)
            }
        }
    }
}

@Composable
fun RoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    big: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalRadio.current
    val s = if (big) 68.dp else 48.dp
    Box(
        modifier
            .size(s)
            .clip(CircleShape)
            .background(if (big) colors.amber else colors.panel)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (big) colors.onAmber else colors.fg, modifier = Modifier.size(if (big) 34.dp else 24.dp))
    }
}

/** Google Cast button; opens the device chooser. Hidden gracefully if Play services are missing. */
@Composable
fun CastButton(modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            val themed = ContextThemeWrapper(context, androidx.mediarouter.R.style.Theme_MediaRouter)
            MediaRouteButton(themed).apply {
                runCatching { CastButtonFactory.setUpMediaRouteButton(context.applicationContext, this) }
            }
        },
        modifier = modifier.size(48.dp),
    )
}

@Composable
fun EmptyNote(title: String, body: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    val colors = LocalRadio.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.panel)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, color = colors.fg, textAlign = TextAlign.Center)
        Text(body, color = colors.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(4.dp)); action() }
    }
}
