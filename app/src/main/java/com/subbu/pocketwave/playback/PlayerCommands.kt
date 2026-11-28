package com.subbu.pocketwave.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.subbu.pocketwave.app
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One-shot playback commands for places without a long-lived controller (widget, alarm). */
object PlayerCommands {
    suspend fun <T> withController(context: Context, block: suspend (MediaController) -> T): T =
        withContext(Dispatchers.Main) {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val controller = MediaController.Builder(context, token).buildAsync().await()
            try {
                block(controller)
            } finally {
                // Give the service time to move to the foreground before letting go.
                context.app.scope.launch(Dispatchers.Main) {
                    delay(5000)
                    controller.release()
                }
            }
        }

    suspend fun playStation(context: Context, uuid: String) {
        withController(context) { c ->
            c.setMediaItem(MediaItem.Builder().setMediaId(uuid).build())
            c.prepare()
            c.play()
        }
    }

    suspend fun togglePlay(context: Context) {
        val last = context.app.settings.current().lastStationUuid
        withController(context) { c ->
            when {
                c.isPlaying -> c.pause()
                c.mediaItemCount > 0 -> { c.prepare(); c.play() }
                last.isNotBlank() -> {
                    c.setMediaItem(MediaItem.Builder().setMediaId(last).build())
                    c.prepare()
                    c.play()
                }
            }
        }
    }
}
