package com.subbu.pocketwave.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.subbu.pocketwave.data.StationEntity

fun StationEntity.mimeType(): String = when {
    hls -> MimeTypes.APPLICATION_M3U8
    codec.contains("AAC", ignoreCase = true) -> MimeTypes.AUDIO_AAC
    codec.contains("OGG", ignoreCase = true) || codec.contains("OPUS", ignoreCase = true) -> MimeTypes.AUDIO_OGG
    codec.contains("FLAC", ignoreCase = true) -> MimeTypes.AUDIO_FLAC
    else -> MimeTypes.AUDIO_MPEG
}

fun StationEntity.toMediaItem(): MediaItem {
    val art = favicon.takeIf { it.startsWith("http") }?.let { Uri.parse(it) }
    val subtitle = if (khzSource == "none" && khz == 0) "Web radio" else freqLabel
    return MediaItem.Builder()
        .setMediaId(uuid)
        .setUri(url)
        .setMimeType(mimeType())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(name)
                .setArtist("$subtitle · $name")
                .setStation(name)
                .setArtworkUri(art)
                .setIsPlayable(true)
                .setIsBrowsable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .build()
        )
        .build()
}

fun folderItem(id: String, title: String): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
            .build()
    )
    .build()
