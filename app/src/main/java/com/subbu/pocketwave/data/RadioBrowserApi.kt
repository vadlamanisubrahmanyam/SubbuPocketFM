package com.subbu.pocketwave.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

@Serializable
data class StationDto(
    @SerialName("stationuuid") val uuid: String = "",
    val name: String = "",
    @SerialName("url_resolved") val urlResolved: String = "",
    val url: String = "",
    val homepage: String = "",
    val favicon: String = "",
    val tags: String = "",
    val country: String = "",
    @SerialName("countrycode") val countryCode: String = "",
    val state: String = "",
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val hls: Int = 0,
    @SerialName("lastcheckok") val lastCheckOk: Int = 1,
    val votes: Int = 0,
    @SerialName("clickcount") val clickCount: Int = 0,
    @SerialName("geo_lat") val geoLat: Double? = null,
    @SerialName("geo_long") val geoLong: Double? = null,
)

@Serializable
private data class ServerDto(val name: String = "")

/**
 * Client for the free, community-run Radio Browser directory (https://www.radio-browser.info).
 * No API key. Mirrors are picked from the official server list, with fallbacks.
 */
class RadioBrowserApi(private val http: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }
    @Volatile private var hosts: List<String>? = null
    private val fallbackHosts = listOf(
        "all.api.radio-browser.info", "de1.api.radio-browser.info",
        "nl1.api.radio-browser.info", "at1.api.radio-browser.info", "fi1.api.radio-browser.info",
    )

    private suspend fun hostList(): List<String> {
        hosts?.let { return it }
        val found = runCatching {
            val req = Request.Builder().url("https://all.api.radio-browser.info/json/servers").build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) emptyList()
                else json.decodeFromString<List<ServerDto>>(r.body?.string().orEmpty()).map { it.name }.filter { it.isNotBlank() }.distinct()
            }
        }.getOrDefault(emptyList())
        val list = (found.shuffled() + fallbackHosts).distinct()
        hosts = list
        return list
    }

    private suspend fun getStations(path: String, params: Map<String, String>): List<StationDto> = withContext(Dispatchers.IO) {
        var last: Exception? = null
        for (host in hostList().take(4)) {
            try {
                val url: HttpUrl = "https://$host$path".toHttpUrl().newBuilder().apply {
                    params.forEach { (k, v) -> addQueryParameter(k, v) }
                }.build()
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code} from $host")
                    val body = r.body?.string().orEmpty()
                    return@withContext json.decodeFromString<List<StationDto>>(body).filter { it.uuid.isNotBlank() }
                }
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("No Radio Browser server answered")
    }

    private fun base(limit: Int) = mutableMapOf(
        "hidebroken" to "true", "order" to "clickcount", "reverse" to "true", "limit" to limit.toString(),
    )

    suspend fun byName(name: String, countryCode: String? = null, limit: Int = 60): List<StationDto> =
        getStations("/json/stations/search", base(limit).apply {
            put("name", name)
            if (!countryCode.isNullOrBlank()) put("countrycode", countryCode)
        })

    suspend fun byCountry(countryCode: String, limit: Int = 800): List<StationDto> =
        getStations("/json/stations/search", base(limit).apply { put("countrycode", countryCode) })

    suspend fun nearby(lat: Double, lon: Double, radiusKm: Int, limit: Int = 400): List<StationDto> =
        getStations("/json/stations/search", base(limit).apply {
            put("geo_lat", lat.toString())
            put("geo_long", lon.toString())
            put("geo_distance", (radiusKm * 1000).toString())
            put("has_geo_info", "true")
        })

    suspend fun byTag(tag: String, limit: Int = 300): List<StationDto> =
        getStations("/json/stations/search", base(limit).apply { put("tag", tag) })

    suspend fun top(countryCode: String?, limit: Int = 100): List<StationDto> =
        getStations("/json/stations/search", base(limit).apply {
            if (!countryCode.isNullOrBlank()) put("countrycode", countryCode)
        })

    /** Tells Radio Browser a station was played; this keeps its popularity ranking useful. */
    suspend fun countClick(uuid: String) = withContext(Dispatchers.IO) {
        runCatching {
            val host = hostList().first()
            http.newCall(Request.Builder().url("https://$host/json/url/$uuid").build()).execute().close()
        }
    }
}
