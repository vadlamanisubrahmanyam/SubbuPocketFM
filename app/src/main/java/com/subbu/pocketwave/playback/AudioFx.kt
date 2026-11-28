package com.subbu.pocketwave.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import com.subbu.pocketwave.data.EqSettings
import com.subbu.pocketwave.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class EqInfo(
    val bands: Int,
    val minLevel: Int,
    val maxLevel: Int,
    /** Centre frequency of each band in Hz. */
    val centersHz: List<Int>,
    val presets: List<String>,
    val levels: List<Int>,
    val bassSupported: Boolean,
)

/** Equalizer and bass boost on the player's audio session, driven by saved settings. */
class AudioFx(private val settings: SettingsStore, private val scope: CoroutineScope) {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var watch: Job? = null
    private val _info = MutableStateFlow<EqInfo?>(null)
    val info: StateFlow<EqInfo?> = _info

    @Synchronized
    fun attach(sessionId: Int) {
        releaseEffects()
        if (sessionId <= 0) return
        eq = runCatching { Equalizer(0, sessionId) }.getOrNull()
        bass = runCatching { BassBoost(0, sessionId) }.getOrNull()
        if (watch == null) {
            watch = scope.launch(Dispatchers.Main) {
                settings.flow.map { it.eq }.distinctUntilChanged().collect { apply(it) }
            }
        } else {
            scope.launch(Dispatchers.Main) { apply(settings.current().eq) }
        }
    }

    @Synchronized
    fun apply(s: EqSettings) {
        eq?.let { e ->
            runCatching {
                e.setEnabled(s.enabled)
                val n = e.numberOfBands.toInt()
                if (s.preset in 0 until e.numberOfPresets.toInt()) {
                    e.usePreset(s.preset.toShort())
                } else {
                    s.levels.take(n).forEachIndexed { i, l -> e.setBandLevel(i.toShort(), l.toShort()) }
                }
            }
        }
        bass?.let { b ->
            runCatching {
                b.setEnabled(s.enabled && s.bass > 0)
                if (b.strengthSupported) b.setStrength(s.bass.coerceIn(0, 1000).toShort())
            }
        }
        publish()
    }

    private fun publish() {
        val e = eq ?: run { _info.value = null; return }
        _info.value = runCatching {
            val n = e.numberOfBands.toInt()
            val range = e.bandLevelRange
            EqInfo(
                bands = n,
                minLevel = range[0].toInt(),
                maxLevel = range[1].toInt(),
                centersHz = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 },
                presets = (0 until e.numberOfPresets.toInt()).map { e.getPresetName(it.toShort()) },
                levels = (0 until n).map { e.getBandLevel(it.toShort()).toInt() },
                bassSupported = bass?.strengthSupported == true,
            )
        }.getOrNull()
    }

    @Synchronized
    private fun releaseEffects() {
        runCatching { eq?.release() }
        runCatching { bass?.release() }
        eq = null
        bass = null
        _info.value = null
    }

    fun release() {
        releaseEffects()
        watch?.cancel()
        watch = null
    }
}
