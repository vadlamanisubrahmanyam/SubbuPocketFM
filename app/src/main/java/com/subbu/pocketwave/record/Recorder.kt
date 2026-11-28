package com.subbu.pocketwave.record

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.subbu.pocketwave.alarm.AlarmScheduler
import com.subbu.pocketwave.app
import com.subbu.pocketwave.data.ScheduleEntity
import com.subbu.pocketwave.data.StationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

object Recorder {
    private const val NOW = "record-now"
    const val EXTRA_SCHEDULE_ID = "scheduleId"

    /** Null when recording can start, otherwise the reason it cannot. */
    fun cannotRecord(s: StationEntity): String? =
        if (s.hls) "This station streams in HLS segments, which cannot be recorded." else null

    fun isRecording(context: Context): Flow<Boolean> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(NOW).map { list ->
            list.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
        }

    fun startNow(context: Context, s: StationEntity, maxMinutes: Int = 180) {
        enqueue(context, NOW, s.url, s.name, s.codec, maxMinutes, 0)
    }

    fun stopNow(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(NOW)
    }

    private fun enqueue(context: Context, unique: String, url: String, name: String, codec: String, minutes: Int, scheduleId: Long) {
        val req = OneTimeWorkRequestBuilder<RecordWorker>()
            .setInputData(
                workDataOf(
                    RecordWorker.KEY_URL to url,
                    RecordWorker.KEY_NAME to name,
                    RecordWorker.KEY_CODEC to codec,
                    RecordWorker.KEY_MINUTES to minutes,
                    RecordWorker.KEY_SCHEDULE_ID to scheduleId,
                )
            )
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag("record")
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(unique, ExistingWorkPolicy.REPLACE, req)
    }

    /**
     * Scheduled recordings start from an exact alarm: Android lets an app start foreground
     * work when its exact alarm fires, which plain delayed background work is not allowed to do.
     */
    suspend fun schedule(context: Context, s: StationEntity, startAt: Long, minutes: Int): Boolean {
        val id = context.app.db.recordings().insertSchedule(
            ScheduleEntity(stationUuid = s.uuid, stationName = s.name, startAt = startAt, durationMin = minutes)
        )
        return setAlarm(context, id, startAt)
    }

    fun setAlarm(context: Context, id: Long, startAt: Long): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        if (!AlarmScheduler.canScheduleExact(context)) return false
        return runCatching {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, startAt, pending(context, id))
        }.isSuccess
    }

    suspend fun cancelSchedule(context: Context, item: ScheduleEntity) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, item.id))
        WorkManager.getInstance(context).cancelUniqueWork("schedule-${item.id}")
        context.app.db.recordings().deleteSchedule(item.id)
    }

    /** Called after a reboot, when the system has forgotten all alarms. */
    suspend fun restoreSchedules(context: Context) {
        context.app.db.recordings().upcomingNow(System.currentTimeMillis()).forEach { setAlarm(context, it.id, it.startAt) }
    }

    private fun pending(context: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context, (10_000 + id).toInt(),
        Intent(context, RecordAlarmReceiver::class.java).putExtra(EXTRA_SCHEDULE_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal suspend fun startScheduled(context: Context, id: Long) {
        val dao = context.app.db.recordings()
        val item = dao.getSchedule(id) ?: return
        val station = context.app.repo.station(item.stationUuid) ?: run { dao.deleteSchedule(id); return }
        val left = ((item.startAt + item.durationMin * 60_000L - System.currentTimeMillis()) / 60_000L).toInt()
        if (left <= 0) { dao.deleteSchedule(id); return }
        enqueue(context, "schedule-$id", station.url, station.name, station.codec, left, id)
    }
}

class RecordAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(Recorder.EXTRA_SCHEDULE_ID, 0L)
        if (id <= 0) return
        val pending = goAsync()
        context.app.scope.launch {
            try { Recorder.startScheduled(context, id) } finally { pending.finish() }
        }
    }
}
