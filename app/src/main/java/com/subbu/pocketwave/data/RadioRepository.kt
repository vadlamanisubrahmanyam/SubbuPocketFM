package com.subbu.pocketwave.data

import kotlinx.coroutines.flow.Flow

const val SLOT_COUNT = 10

/** Slots live in the presets table under a hidden folder name per band. */
fun slotFolder(band: Band) = "\u0001slots:${band.name}"

class RadioRepository(
    private val api: RadioBrowserApi,
    val db: AppDatabase,
    private val known: KnownFrequencies,
) {
    private val stations get() = db.stations()
    private val presets get() = db.presets()

    fun dial(band: Band): Flow<List<StationEntity>> = stations.dial(band)
    suspend fun dialNow(band: Band) = stations.dialNow(band)
    suspend fun station(uuid: String) = stations.get(uuid)
    fun recent() = db.history().recent()
    fun songs() = db.history().songs()
    fun presetsIn(folder: String) = presets.inFolder(folder)

    /** Turns a directory record into our station, working out its band and frequency. */
    fun toEntity(dto: StationDto, origin: Place?): StationEntity {
        val tuned = FrequencyParser.fromStation(dto.name, dto.tags)
        val knownTuned = if (tuned == null) known.lookup(dto.name, dto.countryCode) else null
        val t = tuned ?: knownTuned
        val distance = if (origin?.lat != null && origin.lon != null && dto.geoLat != null && dto.geoLong != null)
            Locator.distanceKm(origin.lat, origin.lon, dto.geoLat, dto.geoLong) else null
        return StationEntity(
            uuid = dto.uuid,
            name = dto.name.trim().ifBlank { "Unnamed station" },
            url = dto.urlResolved.ifBlank { dto.url },
            homepage = dto.homepage,
            favicon = dto.favicon,
            tags = dto.tags,
            country = dto.country,
            countryCode = dto.countryCode,
            state = dto.state,
            language = dto.language,
            codec = dto.codec,
            bitrate = dto.bitrate,
            hls = dto.hls == 1 || dto.urlResolved.contains(".m3u8", ignoreCase = true),
            lat = dto.geoLat,
            lon = dto.geoLong,
            votes = dto.votes,
            clicks = dto.clickCount,
            band = t?.band ?: Band.WEB,
            khz = t?.khz ?: 0,
            khzSource = when {
                tuned != null -> "name"
                knownTuned != null -> "known"
                else -> "none"
            },
            distanceKm = distance,
        )
    }

    /**
     * Saves stations without losing what is already known about them: the user's own frequency,
     * and whether they are on the dial.
     */
    suspend fun save(list: List<StationEntity>, putOnDial: Boolean? = null) {
        if (list.isEmpty()) return
        val existing = stations.getAll(list.map { it.uuid }).associateBy { it.uuid }
        val merged = list.map { s ->
            val old = existing[s.uuid]
            var out = s
            if (old != null && old.khzSource == "user") out = out.copy(band = old.band, khz = old.khz, khzSource = "user")
            val dial = putOnDial ?: (old?.onDial ?: false)
            out = out.copy(onDial = dial || (old?.khzSource == "user" && old.onDial), distanceKm = s.distanceKm ?: old?.distanceKm)
            out
        }
        stations.upsertAll(merged)
    }

    suspend fun save(s: StationEntity) = save(listOf(s))

    suspend fun clearDial(band: Band) = stations.clearDial(band)

    suspend fun setUserFrequency(uuid: String, band: Band, khz: Int) {
        val s = stations.get(uuid) ?: return
        stations.upsert(s.copy(band = band, khz = if (band == Band.WEB) 0 else khz, khzSource = "user", onDial = true))
    }

    suspend fun removeFromDial(uuid: String) {
        val s = stations.get(uuid) ?: return
        stations.upsert(s.copy(onDial = false, khzSource = if (s.khzSource == "user") "none" else s.khzSource))
    }

    suspend fun localByName(q: String) = stations.searchByName(q)

    suspend fun localNearFrequency(band: Band, khz: Int, spanKhz: Int) =
        stations.nearFrequency(band, khz - spanKhz, khz + spanKhz, khz)

    suspend fun remoteByName(q: String, countryCode: String?, origin: Place?): List<StationEntity> =
        api.byName(q, countryCode).map { toEntity(it, origin) }

    suspend fun countClick(uuid: String) = api.countClick(uuid)

    // ---- band slots: the 10 quick presets under the dial, kept separately for each band ----

    fun slots(band: Band) = presets.inFolder(slotFolder(band))
    suspend fun slotsNow(band: Band) = presets.inFolderNow(slotFolder(band))

    /** Puts a station in slot [index] (0..9) of a band. A station sits in one slot per band only. */
    suspend fun setSlot(band: Band, index: Int, uuid: String) {
        val f = slotFolder(band)
        presets.removeFrom(f, uuid)
        presets.clearSlot(f, index)
        presets.insert(PresetEntity(stationUuid = uuid, folder = f, position = index))
    }

    suspend fun clearSlot(band: Band, index: Int) = presets.clearSlot(slotFolder(band), index)

    /** Scan "Replace": the band's slots become these stations, in order. */
    suspend fun replaceSlots(band: Band, uuids: List<String>, count: Int = SLOT_COUNT) {
        val f = slotFolder(band)
        presets.clearFolder(f)
        presets.insertAll(uuids.distinct().take(count).mapIndexed { i, id -> PresetEntity(stationUuid = id, folder = f, position = i) })
    }

    /** Swaps slot [from] with slot [to] (either may be empty). */
    suspend fun moveSlot(band: Band, from: Int, to: Int) {
        val list = presets.inFolderNow(slotFolder(band)).map { it.preset }
        val a = list.firstOrNull { it.position == from } ?: return
        val b = list.firstOrNull { it.position == to }
        presets.update(a.copy(position = to))
        if (b != null) presets.update(b.copy(position = from))
    }

    /** Scan "Append" and "Review": fills empty slots only. Returns how many were stored. */
    suspend fun fillEmptySlots(band: Band, uuids: List<String>, count: Int = SLOT_COUNT): Int {
        val f = slotFolder(band)
        val current = presets.inFolderNow(f)
        val used = current.map { it.preset.position }.toMutableSet()
        val have = current.map { it.preset.stationUuid }.toSet()
        var stored = 0
        for (id in uuids.distinct().filter { it !in have }) {
            val free = (0 until count).firstOrNull { it !in used } ?: break
            presets.insert(PresetEntity(stationUuid = id, folder = f, position = free))
            used += free
            stored++
        }
        return stored
    }

    // ---- presets ----

    suspend fun addPreset(folder: String, uuid: String): Boolean {
        if (presets.countIn(folder, uuid) > 0) return false
        presets.insert(PresetEntity(stationUuid = uuid, folder = folder, position = presets.maxPosition(folder) + 1))
        return true
    }

    /** Puts a station into slot [index] of a folder, replacing what was there. */
    suspend fun setPresetSlot(folder: String, index: Int, uuid: String) {
        val list = presets.inFolderNow(folder).map { it.preset }
        if (index < list.size) {
            presets.update(list[index].copy(stationUuid = uuid, customName = null))
        } else {
            presets.insert(PresetEntity(stationUuid = uuid, folder = folder, position = presets.maxPosition(folder) + 1))
        }
    }

    suspend fun replaceFolder(folder: String, uuids: List<String>) {
        presets.clearFolder(folder)
        presets.insertAll(uuids.distinct().mapIndexed { i, id -> PresetEntity(stationUuid = id, folder = folder, position = i) })
    }

    suspend fun appendToFolder(folder: String, uuids: List<String>) {
        uuids.forEach { addPreset(folder, it) }
    }

    suspend fun renamePreset(p: PresetEntity, name: String) = presets.update(p.copy(customName = name.ifBlank { null }))
    suspend fun deletePreset(p: PresetEntity) = presets.delete(p)

    suspend fun movePreset(p: PresetEntity, toFolder: String) {
        presets.update(p.copy(folder = toFolder, position = presets.maxPosition(toFolder) + 1))
    }

    /** Moves a preset one place earlier (-1) or later (+1) and renumbers the folder. */
    suspend fun shiftPreset(p: PresetEntity, delta: Int) {
        val list = presets.inFolderNow(p.folder).map { it.preset }.toMutableList()
        val i = list.indexOfFirst { it.id == p.id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        val item = list.removeAt(i)
        list.add(j, item)
        presets.updateAll(list.mapIndexed { idx, e -> e.copy(position = idx) })
    }

    suspend fun renameFolder(from: String, to: String) = presets.renameFolder(from, to)
    suspend fun deleteFolder(folder: String) = presets.clearFolder(folder)

    // ---- history ----

    suspend fun touchRecent(uuid: String) = db.history().touch(RecentEntity(uuid, System.currentTimeMillis()))

    suspend fun addSong(title: String, station: String) {
        val last = db.history().lastSong()
        if (last != null && last.title == title && last.stationName == station) return
        db.history().addSong(SongEntity(title = title, stationName = station, playedAt = System.currentTimeMillis()))
    }

    suspend fun clearSongs() = db.history().clearSongs()
}
