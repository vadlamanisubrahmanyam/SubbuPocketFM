package com.subbu.pocketwave.playback

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.random.Random

/** Soft band-limited noise played while the dial is between stations, like a real receiver. */
class StaticNoise {
    @Volatile private var running = false
    private var thread: Thread? = null

    fun start() {
        if (running) return
        running = true
        thread = Thread {
            val rate = 22050
            val minBuf = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: run { running = false; return@Thread }
            val buf = ShortArray(1024)
            var low = 0.0
            runCatching {
                track.play()
                while (running) {
                    for (i in buf.indices) {
                        // One-pole low-pass on white noise: a gentle hiss, not a harsh crackle.
                        low += 0.35 * ((Random.nextDouble() * 2 - 1) - low)
                        buf[i] = (low * 2600).toInt().toShort()
                    }
                    track.write(buf, 0, buf.size)
                }
            }
            runCatching { track.stop() }
            track.release()
        }.apply { isDaemon = true; start() }
    }

    fun stop() {
        running = false
        thread = null
    }
}
