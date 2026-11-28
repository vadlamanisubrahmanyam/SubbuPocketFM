package com.subbu.pocketwave.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import androidx.room.TypeConverter

@Entity(tableName = "stations", indices = [Index("band", "onDial"), Index("name")])
data class StationEntity(
    @PrimaryKey val uuid: String,
    val name: String,
    val url: String,
    val homepage: String = "",
    val favicon: String = "",
    val tags: String = "",
    val country: String = "",
    val countryCode: String = "",
    val state: String = "",
    val language: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val hls: Boolean = false,
    val lat: Double? = null,
    val lon: Double? = null,
    val votes: Int = 0,
    val clicks: Int = 0,
    val band: Band = Band.WEB,
    val khz: Int = 0,
    /** name, known, user or none */
    val khzSource: String = "none",
    val distanceKm: Double? = null,
    /** True when the station sits on the dial of its band (found by a scan or placed by the user). */
    val onDial: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val freqLabel: String get() = FreqFormat.short(band, khz)
    val place: String get() = listOf(state, country).filter { it.isNotBlank() }.joinToString(", ")
}

@Entity(tableName = "presets", indices = [Index("folder")])
data class PresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stationUuid: String,
    val folder: String,
    val position: Int,
    val customName: String? = null,
)

data class PresetWithStation(
    @Embedded val preset: PresetEntity,
    @Relation(parentColumn = "stationUuid", entityColumn = "uuid")
    val station: StationEntity?,
) {
    val title: String get() = preset.customName?.takeIf { it.isNotBlank() } ?: station?.name ?: "Missing station"
}

@Entity(tableName = "recents")
data class RecentEntity(@PrimaryKey val stationUuid: String, val playedAt: Long)

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stationName: String,
    val uri: String,
    val mime: String,
    val startedAt: Long,
    val durationSec: Long,
    val sizeBytes: Long,
)

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stationUuid: String,
    val stationName: String,
    val startAt: Long,
    val durationMin: Int,
    val workId: String = "",
)

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val stationName: String,
    val playedAt: Long,
)

class Converters {
    @TypeConverter fun bandToString(b: Band): String = b.name
    @TypeConverter fun stringToBand(s: String): Band = runCatching { Band.valueOf(s) }.getOrDefault(Band.WEB)
}
