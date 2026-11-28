package com.subbu.pocketwave.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NowPlaying(
    val stationUuid: String = "",
    val stationName: String = "",
    val song: String = "",
    val artworkUri: String = "",
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val error: String? = null,
    val casting: Boolean = false,
)

/** What the player is doing right now, shared in-process with the UI and the widget. */
class NowPlayingStore {
    private val _state = MutableStateFlow(NowPlaying())
    val state: StateFlow<NowPlaying> = _state
    fun set(value: NowPlaying) { _state.value = value }
}
