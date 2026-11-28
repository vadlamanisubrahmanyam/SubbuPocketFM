package com.subbu.pocketwave.record

import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.subbu.pocketwave.R
import com.subbu.pocketwave.app
import com.subbu.pocketwave.data.RecordingEntity
import com.subbu.pocketwave.playback.Notifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Saves a station's raw stream (MP3/AAC/OGG as broadcast) to Music/SubbuPocketWave.
 * Runs as a foreground job so it continues with the screen off or the app closed.
 */
class RecordWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(inputData.getString(KEY_NAME) ?: "station")

    private fun foregroundInfo(name: String): ForegroundInfo {
        val n = NotificationCompat.Builder(applicationContext, Notifications.CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_stat_wave)
            .setContentTitle("Recording $name")
            .setContentText("Open SubbuPocketWave → More → Recordings to stop")
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(Notifications.ID_RECORDING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(Notifications.ID_RECORDING, n)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext.app
        val url = inputData.getString(KEY_URL) ?: return@withContext Result.failure()
        val name = inputData.getString(KEY_NAME) ?: "Station"
        val codec = inputData.getString(KEY_CODEC).orEmpty()
        val minutes = inputData.getInt(KEY_MINUTES, 180).coerceIn(1, 360)
        val scheduleId = inputData.getLong(KEY_SCHEDULE_ID, 0L)

        runCatching { setForeground(foregroundInfo(name)) }

        val (ext, mime) = when {
            codec.contains("AAC", true) -> "aac" to "audio/aac"
            codec.contains("OGG", true) || codec.contains("OPUS", true) -> "ogg" to "audio/ogg"
            else -> "mp3" to "audio/mpeg"
        }
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        val fileName = "${name.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifBlank { "Station" }}_$stamp.$ext"
        val target = createTarget(fileName, mime) ?: return@withContext Result.failure()

        val started = System.currentTimeMillis()
        val end = started + minutes * 60_000L
        var bytes = 0L
        val client = app.http.newBuilder().readTimeout(30, TimeUnit.SECONDS).build()
        try {
            client.newCall(Request.Builder().url(url).header("Icy-MetaData", "0").build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext Result.failure()
                val input = r.body?.byteStream() ?: return@withContext Result.failure()
                target.stream.use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (isActive && !isStopped && System.currentTimeMillis() < end) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        bytes += n
                    }
                }
            }
        } catch (e: Exception) {
            // Network drop or the user pressed stop; keep what was recorded.
        } finally {
            withContext(NonCancellable) {
                target.finish()
                if (bytes > 0) {
                    app.db.recordings().insert(
                        RecordingEntity(
                            stationName = name, uri = target.uri.toString(), mime = mime, startedAt = started,
                            durationSec = (System.currentTimeMillis() - started) / 1000, sizeBytes = bytes,
                        )
                    )
                } else {
                    target.discard()
                }
                if (scheduleId > 0) app.db.recordings().deleteSchedule(scheduleId)
            }
        }
        Result.success()
    }

    private class Target(val uri: Uri, val stream: OutputStream, val finish: () -> Unit, val discard: () -> Unit)

    private fun createTarget(fileName: String, mime: String): Target? {
        val resolver = applicationContext.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/SubbuPocketWave")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return null
            val out = resolver.openOutputStream(uri) ?: return null
            Target(
                uri, out,
                finish = {
                    runCatching {
                        resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
                    }
                },
                discard = { runCatching { resolver.delete(uri, null, null) } },
            )
        } else {
            val dir = File(applicationContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "").apply { mkdirs() }
            val file = File(dir, fileName)
            val uri = FileProvider.getUriForFile(applicationContext, applicationContext.packageName + ".files", file)
            Target(uri, file.outputStream(), finish = {}, discard = { file.delete() })
        }
    }

    companion object {
        const val KEY_URL = "url"
        const val KEY_NAME = "name"
        const val KEY_CODEC = "codec"
        const val KEY_MINUTES = "minutes"
        const val KEY_SCHEDULE_ID = "scheduleId"
    }
}
