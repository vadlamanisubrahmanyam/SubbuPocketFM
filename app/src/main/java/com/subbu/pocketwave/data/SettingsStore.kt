package com.subbu.pocketwave.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class TuningControl { TAPE, KNOB }
enum class LocationMode { GPS, COUNTRY }
enum class RegionChoice { AUTO, ITU_1_3, AMERICAS }
enum class ThemeChoice { DARK, AMOLED, DYNAMIC }
enum class Appearance { LIGHT, DARK, SYSTEM }
enum class PresetMode { REPLACE, APPEND, REVIEW }

data class AlarmSettings(
    val enabled: Boolean = false,
    val hour: Int = 6,
    val minute: Int = 30,
    /** Bit 0 = Monday ... bit 6 = Sunday. 0 means "once". */
    val days: Int = 0b0011111,
    val stationUuid: String = "",
    val stationName: String = "",
    val fadeSec: Int = 60,
    val snoozeMin: Int = 10,
)

data class EqSettings(
    val enabled: Boolean = false,
    /** Index of a built-in preset, or -1 for custom levels. */
    val preset: Int = -1,
    /** Custom band levels in millibels. */
    val levels: List<Int> = emptyList(),
    /** 0..1000 */
    val bass: Int = 0,
)

data class Settings(
    val tuningControl: TuningControl = TuningControl.TAPE,
    val haptics: Boolean = true,
    val staticNoise: Boolean = false,
    val locationMode: LocationMode = LocationMode.GPS,
    val countryCode: String = "",
    val region: RegionChoice = RegionChoice.AUTO,
    val dataSaver: Boolean = false,
    val theme: ThemeChoice = ThemeChoice.DARK,
    val appearance: Appearance = Appearance.DARK,
    /** Dark-mode background as ARGB; panels, lines and text colours are derived from it. */
    val bgColor: Int = DEFAULT_BG,
    /** Light-mode background as ARGB. */
    val lightBgColor: Int = DEFAULT_LIGHT_BG,
    /** Index into the text-colour list used on light backgrounds. */
    val lightText: Int = 0,
    /** Index into the accent (needle and buttons) list. */
    val accent: Int = 0,
    /** How many quick preset slots each band shows under the dial. */
    val slotCounts: Map<Band, Int> = Band.entries.associateWith { DEFAULT_SLOTS },
    val firstRunDone: Boolean = false,
    val lastBand: Band = Band.FM,
    val lastKhz: Map<Band, Int> = Band.entries.associateWith { BandPlans.defaultKhz(it) },
    val lastStationUuid: String = "",
    val activeFolder: String = DEFAULT_FOLDER,
    val folders: List<String> = listOf(DEFAULT_FOLDER, "Home", "Car"),
    val recentSearches: List<String> = emptyList(),
    val presetMode: PresetMode = PresetMode.REPLACE,
    val alarm: AlarmSettings = AlarmSettings(),
    val eq: EqSettings = EqSettings(),
) {
    companion object {
        const val DEFAULT_FOLDER = "Presets"
        val DEFAULT_BG: Int = 0xFF0E1317.toInt()
        val DEFAULT_LIGHT_BG: Int = 0xFFF3F5F7.toInt()
        const val DEFAULT_SLOTS = 10
        const val MIN_SLOTS = 3
        const val MAX_SLOTS = 20
    }

    fun slotsFor(band: Band): Int = (slotCounts[band] ?: DEFAULT_SLOTS).coerceIn(MIN_SLOTS, MAX_SLOTS)
}

/** Reads "FM=10;MW=6" style maps. */
private fun parseBandInts(text: String?): Map<Band, Int> {
    if (text.isNullOrBlank()) return emptyMap()
    return text.split(';').mapNotNull { part ->
        val kv = part.split('=')
        val b = kv.getOrNull(0)?.let { n -> runCatching { Band.valueOf(n) }.getOrNull() }
        val v = kv.getOrNull(1)?.toIntOrNull()
        if (b != null && v != null) b to v else null
    }.toMap()
}

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private object K {
        val tuning = stringPreferencesKey("tuning")
        val haptics = booleanPreferencesKey("haptics")
        val staticNoise = booleanPreferencesKey("static")
        val locationMode = stringPreferencesKey("locationMode")
        val country = stringPreferencesKey("country")
        val region = stringPreferencesKey("region")
        val dataSaver = booleanPreferencesKey("dataSaver")
        val theme = stringPreferencesKey("theme")
        val bgColor = intPreferencesKey("bgColor")
        val appearance = stringPreferencesKey("appearance")
        val lightBg = intPreferencesKey("lightBgColor")
        val lightText = intPreferencesKey("lightText")
        val accent = intPreferencesKey("accent")
        val slotCounts = stringPreferencesKey("slotCounts")
        val firstRun = booleanPreferencesKey("firstRunDone")
        val lastBand = stringPreferencesKey("lastBand")
        val lastKhz = stringPreferencesKey("lastKhz")
        val lastStation = stringPreferencesKey("lastStation")
        val activeFolder = stringPreferencesKey("activeFolder")
        val folders = stringPreferencesKey("folders")
        val searches = stringPreferencesKey("searches")
        val presetMode = stringPreferencesKey("presetMode")
        val alarmEnabled = booleanPreferencesKey("alarmEnabled")
        val alarmHour = intPreferencesKey("alarmHour")
        val alarmMinute = intPreferencesKey("alarmMinute")
        val alarmDays = intPreferencesKey("alarmDays")
        val alarmStation = stringPreferencesKey("alarmStation")
        val alarmStationName = stringPreferencesKey("alarmStationName")
        val alarmFade = intPreferencesKey("alarmFade")
        val alarmSnooze = intPreferencesKey("alarmSnooze")
        val eqEnabled = booleanPreferencesKey("eqEnabled")
        val eqPreset = intPreferencesKey("eqPreset")
        val eqLevels = stringPreferencesKey("eqLevels")
        val eqBass = intPreferencesKey("eqBass")
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, def: T): T =
        this[key]?.let { v -> runCatching { enumValueOf<T>(v) }.getOrNull() } ?: def

    val flow: Flow<Settings> = context.dataStore.data.map { p -> parse(p) }

    private fun parse(p: Preferences): Settings {
        val d = Settings()
        val khz = d.lastKhz.toMutableMap()
        p[K.lastKhz]?.split(';')?.forEach { part ->
            val kv = part.split('=')
            if (kv.size == 2) {
                val b = runCatching { Band.valueOf(kv[0]) }.getOrNull()
                val v = kv[1].toIntOrNull()
                if (b != null && v != null) khz[b] = v
            }
        }
        return Settings(
            tuningControl = p.enum(K.tuning, d.tuningControl),
            haptics = p[K.haptics] ?: d.haptics,
            staticNoise = p[K.staticNoise] ?: d.staticNoise,
            locationMode = p.enum(K.locationMode, d.locationMode),
            countryCode = p[K.country] ?: d.countryCode,
            region = p.enum(K.region, d.region),
            dataSaver = p[K.dataSaver] ?: d.dataSaver,
            theme = p.enum(K.theme, d.theme),
            bgColor = p[K.bgColor] ?: d.bgColor,
            appearance = p.enum(K.appearance, d.appearance),
            lightBgColor = p[K.lightBg] ?: d.lightBgColor,
            lightText = p[K.lightText] ?: 0,
            accent = p[K.accent] ?: 0,
            slotCounts = d.slotCounts + parseBandInts(p[K.slotCounts]),
            firstRunDone = p[K.firstRun] ?: d.firstRunDone,
            lastBand = p.enum(K.lastBand, d.lastBand),
            lastKhz = khz,
            lastStationUuid = p[K.lastStation] ?: "",
            activeFolder = p[K.activeFolder] ?: d.activeFolder,
            folders = p[K.folders]?.split('\n')?.filter { it.isNotBlank() }?.ifEmpty { null } ?: d.folders,
            recentSearches = p[K.searches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
            presetMode = p.enum(K.presetMode, d.presetMode),
            alarm = AlarmSettings(
                enabled = p[K.alarmEnabled] ?: false,
                hour = p[K.alarmHour] ?: d.alarm.hour,
                minute = p[K.alarmMinute] ?: d.alarm.minute,
                days = p[K.alarmDays] ?: d.alarm.days,
                stationUuid = p[K.alarmStation] ?: "",
                stationName = p[K.alarmStationName] ?: "",
                fadeSec = p[K.alarmFade] ?: d.alarm.fadeSec,
                snoozeMin = p[K.alarmSnooze] ?: d.alarm.snoozeMin,
            ),
            eq = EqSettings(
                enabled = p[K.eqEnabled] ?: false,
                preset = p[K.eqPreset] ?: -1,
                levels = p[K.eqLevels]?.split(',')?.mapNotNull { it.toIntOrNull() } ?: emptyList(),
                bass = p[K.eqBass] ?: 0,
            ),
        )
    }

    suspend fun current(): Settings = flow.first()

    suspend fun update(block: suspend (Settings) -> Settings) {
        context.dataStore.edit { p ->
            // Parse the transaction's own snapshot so concurrent edits are not lost.
            val s = block(parse(p))
            p[K.tuning] = s.tuningControl.name
            p[K.haptics] = s.haptics
            p[K.staticNoise] = s.staticNoise
            p[K.locationMode] = s.locationMode.name
            p[K.country] = s.countryCode
            p[K.region] = s.region.name
            p[K.dataSaver] = s.dataSaver
            p[K.theme] = s.theme.name
            p[K.bgColor] = s.bgColor
            p[K.appearance] = s.appearance.name
            p[K.lightBg] = s.lightBgColor
            p[K.lightText] = s.lightText
            p[K.accent] = s.accent
            p[K.slotCounts] = s.slotCounts.entries.joinToString(";") { "${it.key.name}=${it.value}" }
            p[K.firstRun] = s.firstRunDone
            p[K.lastBand] = s.lastBand.name
            p[K.lastKhz] = s.lastKhz.entries.joinToString(";") { "${it.key.name}=${it.value}" }
            p[K.lastStation] = s.lastStationUuid
            p[K.activeFolder] = s.activeFolder
            p[K.folders] = s.folders.joinToString("\n")
            p[K.searches] = s.recentSearches.joinToString("\n")
            p[K.presetMode] = s.presetMode.name
            p[K.alarmEnabled] = s.alarm.enabled
            p[K.alarmHour] = s.alarm.hour
            p[K.alarmMinute] = s.alarm.minute
            p[K.alarmDays] = s.alarm.days
            p[K.alarmStation] = s.alarm.stationUuid
            p[K.alarmStationName] = s.alarm.stationName
            p[K.alarmFade] = s.alarm.fadeSec
            p[K.alarmSnooze] = s.alarm.snoozeMin
            p[K.eqEnabled] = s.eq.enabled
            p[K.eqPreset] = s.eq.preset
            p[K.eqLevels] = s.eq.levels.joinToString(",")
            p[K.eqBass] = s.eq.bass
        }
    }
}
