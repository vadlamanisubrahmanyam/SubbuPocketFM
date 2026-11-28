package com.subbu.pocketwave.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ScanState(
    val running: Boolean = false,
    val band: Band = Band.FM,
    val progress: Float = 0f,
    val currentKhz: Int = 0,
    val checked: Int = 0,
    val total: Int = 0,
    val found: List<StationEntity> = emptyList(),
    val skipped: Int = 0,
    val done: Boolean = false,
    val error: String? = null,
    val usedLocation: Boolean = false,
)

/**
 * "Scanning" a band: gathers stations broadcasting near you on that band, picks the best stream
 * per frequency, and checks that each stream really plays before it goes on the dial.
 */
class BandScanner(
    private val api: RadioBrowserApi,
    private val repo: RadioRepository,
    http: OkHttpClient,
) {
    private val probeClient = http.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(ScanState())
    val state: StateFlow<ScanState> = _state

    fun reset() { _state.value = ScanState() }

    suspend fun scan(band: Band, place: Place, dataSaver: Boolean) {
        _state.value = ScanState(running = true, band = band, usedLocation = place.lat != null)
        try {
            val candidates = gather(band, place)
            val picked = pickPerFrequency(band, candidates, dataSaver)
            _state.update { it.copy(total = picked.size) }
            if (picked.isEmpty()) {
                _state.update { it.copy(running = false, done = true, error = noneMessage(band)) }
                return
            }
            val sem = Semaphore(6)
            val ok = coroutineScope {
                picked.map { s ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            val good = probe(s)
                            _state.update { st ->
                                val found = if (good) (st.found + s).sortedBy { it.khz } else st.found
                                val checked = st.checked + 1
                                st.copy(
                                    checked = checked,
                                    progress = checked.toFloat() / picked.size,
                                    currentKhz = s.khz,
                                    found = found,
                                    skipped = st.skipped + if (good) 0 else 1,
                                )
                            }
                            if (good) s else null
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            commit(band, ok)
            _state.update { it.copy(running = false, done = true, progress = 1f) }
        } catch (e: CancellationException) {
            // "Stop and store": keep what was found so far.
            val partial = _state.value.found
            withContext(kotlinx.coroutines.NonCancellable) { if (partial.isNotEmpty()) commit(band, partial) }
            _state.update { it.copy(running = false, done = true) }
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(running = false, done = true, error = "Could not reach the station directory. Check your internet connection and try again.") }
        }
    }

    private suspend fun commit(band: Band, ok: List<StationEntity>) {
        repo.clearDial(band)
        repo.save(ok, putOnDial = true)
    }

    private fun noneMessage(band: Band) = when (band) {
        Band.FM, Band.MW, Band.LW -> "No ${band.chipLabel} stations with a known frequency were found near you. Try Settings → Location, or the Web band."
        Band.SW -> "No shortwave streams answered. Try again later."
        Band.WEB -> "No stations found for your country."
    }

    private suspend fun gather(band: Band, place: Place): List<StationEntity> {
        val dtos = mutableListOf<StationDto>()
        suspend fun add(block: suspend () -> List<StationDto>) { runCatching { block() }.onSuccess { dtos += it } }
        when (band) {
            Band.FM, Band.MW, Band.LW -> {
                if (place.lat != null && place.lon != null) add { api.nearby(place.lat, place.lon, 250, 500) }
                if (place.countryCode.isNotBlank()) add { api.byCountry(place.countryCode, 1200) }
            }
            Band.SW -> {
                add { api.byTag("shortwave", 300) }
                add { api.byTag("short wave", 200) }
                add { api.byName("khz", null, 200) }
            }
            Band.WEB -> add { api.top(place.countryCode.ifBlank { null }, 200) }
        }
        if (dtos.isEmpty()) throw java.io.IOException("directory unreachable")
        return dtos.distinctBy { it.uuid }.map { repo.toEntity(it, place) }
            .filter { it.url.startsWith("http") }
            .filter { if (band == Band.WEB) it.band == Band.WEB else it.band == band }
            .filter { s ->
                // Local bands: keep stations near you, or in your country when location is unknown.
                when (band) {
                    Band.FM, Band.MW, Band.LW -> s.distanceKm?.let { it <= 250 } ?: s.countryCode.equals(place.countryCode, true)
                    else -> true
                }
            }
    }

    private fun pickPerFrequency(band: Band, list: List<StationEntity>, dataSaver: Boolean): List<StationEntity> {
        if (band == Band.WEB) {
            return list.sortedByDescending { it.clicks }.take(40).sortedBy { it.name.lowercase() }
                .mapIndexed { i, s -> s.copy(khz = i) }
        }
        val rank = compareBy<StationEntity>({ it.distanceKm ?: 9999.0 }, { -it.clicks })
        val best = list.groupBy { it.khz }.values.map { group ->
            val sorted = group.sortedWith(rank)
            if (dataSaver) sorted.firstOrNull { it.bitrate in 1..64 } ?: sorted.first() else sorted.first()
        }
        val cap = if (band == Band.SW) 40 else 60
        return best.sortedWith(rank).take(cap).sortedBy { it.khz }
    }

    /** True when the stream answers with audio within a few seconds. */
    private suspend fun probe(s: StationEntity): Boolean = withTimeoutOrNull(6000) {
        runCatching {
            probeClient.newCall(Request.Builder().url(s.url).header("Icy-MetaData", "0").build()).execute().use { r ->
                if (!r.isSuccessful) return@use false
                val type = r.header("Content-Type").orEmpty().lowercase()
                val looksAudio = type.startsWith("audio") || type.contains("ogg") || type.contains("mpegurl") ||
                    type.contains("octet-stream") || type.contains("aac") || type.isBlank()
                if (!looksAudio) return@use false
                val buf = ByteArray(2048)
                val n = r.body?.byteStream()?.read(buf) ?: -1
                n > 0
            }
        }.getOrDefault(false)
    } ?: false
}
