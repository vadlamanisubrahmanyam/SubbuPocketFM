package com.subbu.pocketwave.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifications {
    const val CHANNEL_RECORDING = "recording"
    const val CHANNEL_ALARM = "alarm"
    const val ID_RECORDING = 41

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RECORDING, "Recording", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while a station is being recorded"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, "Radio alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Wake-up alarm"
            }
        )
    }
}
