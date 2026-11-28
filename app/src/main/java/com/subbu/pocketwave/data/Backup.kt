package com.subbu.pocketwave.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupStation(
    val uuid: String, val name: String, val url: String, val homepage: String = "", val favicon: String = "",
    val country: String = "", val countryCode: String = "", val codec: String = "", val bitrate: Int = 0,
    val hls: Boolean = false, val band: String = "WEB", val khz: Int = 0, val khzSource: String = "none",
)

@Serializable
data class BackupPreset(val folder: String, val position: Int, val customName: String? = null, val station: BackupStation)

@Serializable
data class BackupFile(val app: String = "SubbuPocketWave", val version: Int = 1, val folders: List<String>, val presets: List<BackupPreset>)

/** Exports and imports presets as a small JSON file the user can keep or move to a new phone. */
class Backup(private val repo: RadioRepository, private val settings: SettingsStore) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    suspend fun export(): String {
        val s = settings.current()
        val presets = repo.db.presets().allNow().mapNotNull { p ->
            val st = p.station ?: return@mapNotNull null
            BackupPreset(
                folder = p.preset.folder, position = p.preset.position, customName = p.preset.customName,
                station = BackupStation(
                    st.uuid, st.name, st.url, st.homepage, st.favicon, st.country, st.countryCode, st.codec,
                    st.bitrate, st.hls, st.band.name, st.khz, st.khzSource,
                ),
            )
        }
        return json.encodeToString(BackupFile(folders = s.folders, presets = presets))
    }

    /** Returns the number of presets imported. Existing presets are kept. */
    suspend fun import(text: String): Int {
        val file = json.decodeFromString<BackupFile>(text)
        val stations = file.presets.map { p ->
            val b = p.station
            StationEntity(
                uuid = b.uuid, name = b.name, url = b.url, homepage = b.homepage, favicon = b.favicon,
                country = b.country, countryCode = b.countryCode, codec = b.codec, bitrate = b.bitrate, hls = b.hls,
                band = runCatching { Band.valueOf(b.band) }.getOrDefault(Band.WEB), khz = b.khz, khzSource = b.khzSource,
                onDial = b.khzSource == "user",
            )
        }
        repo.save(stations)
        var count = 0
        file.presets.sortedBy { it.position }.forEach { p ->
            if (repo.addPreset(p.folder, p.station.uuid)) count++
        }
        settings.update { s -> s.copy(folders = (s.folders + file.folders).distinct()) }
        return count
    }
}
