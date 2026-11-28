package com.subbu.pocketwave.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.subbu.pocketwave.app
import com.subbu.pocketwave.record.Recorder
import kotlinx.coroutines.launch

/** Alarms do not survive a reboot or a time change, so they are set again here. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                AlarmScheduler.schedule(context, app.settings.current().alarm)
                Recorder.restoreSchedules(context)
            } finally {
                pending.finish()
            }
        }
    }
}
