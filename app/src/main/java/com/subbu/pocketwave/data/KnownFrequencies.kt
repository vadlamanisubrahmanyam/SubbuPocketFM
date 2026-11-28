package com.subbu.pocketwave.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
private data class KnownEntry(val match: String, val country: String = "", val band: String, val khz: Int)

/**
 * A small bundled list of broadcaster frequencies, used when a station's name does not say
 * where it is on the dial. Edit app/src/main/assets/frequencies.json to add your own.
 */
class KnownFrequencies(context: Context) {
    private val entries: List<KnownEntry> = runCatching {
        val text = context.assets.open("frequencies.json").bufferedReader().use { it.readText() }
        Json { ignoreUnknownKeys = true }.decodeFromString<List<KnownEntry>>(text)
    }.getOrDefault(emptyList())

    fun lookup(name: String, countryCode: String): Tuned? {
        val n = name.lowercase(Locale.ROOT)
        val e = entries.firstOrNull { e ->
            n.contains(e.match) && (e.country.isBlank() || e.country.equals(countryCode, ignoreCase = true))
        } ?: return null
        val band = runCatching { Band.valueOf(e.band) }.getOrNull() ?: return null
        return Tuned(band, e.khz)
    }
}
