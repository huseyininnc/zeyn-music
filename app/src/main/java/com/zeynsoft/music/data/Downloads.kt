package com.zeynsoft.music.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.zeynsoft.music.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Offline downloads: the audio stream is saved to the app's own folder (music/<id>.m4a); the player checks there first. */
object Downloads {
    fun dir(c: Context) = File(c.filesDir, "music").apply { mkdirs() }
    fun file(c: Context, id: String) = File(dir(c), "$id.m4a")

    fun enqueue(c: Context, song: Song) {
        val req = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("id" to song.id, "title" to song.title, "artist" to song.artist,
                "dur" to song.durationSec, "thumb" to song.thumbnail))
            .build()
        WorkManager.getInstance(c).enqueueUniqueWork("dl-${song.id}", ExistingWorkPolicy.KEEP, req)
    }

    suspend fun remove(c: Context, id: String) = withContext(Dispatchers.IO) {
        file(c, id).delete()
        Library.daoRef.removeDownload(id)
    }
}

class DownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    private val http = OkHttpClient.Builder().readTimeout(60, TimeUnit.SECONDS).build()

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(
            NotificationChannel("downloads", applicationContext.getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW))
        val n = NotificationCompat.Builder(applicationContext, "downloads")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(applicationContext.getString(R.string.downloading, inputData.getString("title").orEmpty()))
            .setOngoing(true).setProgress(0, 0, true).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(id.hashCode(), n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(id.hashCode(), n)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val songId = inputData.getString("id") ?: return@withContext Result.failure()
        val song = Song(songId, inputData.getString("title").orEmpty(), inputData.getString("artist").orEmpty(),
            inputData.getLong("dur", 0), inputData.getString("thumb"))
        runCatching { setForeground(getForegroundInfo()) }
        val dao = Library.daoRef
        dao.upsert(song.toEntity())
        val target = Downloads.file(applicationContext, songId)
        dao.putDownload(DownloadEntity(songId, target.path, System.currentTimeMillis(), false))
        val tmp = File(target.path + ".part")
        try {
            val url = YouTubeSource.resolve(songId).url
            // In 4 MB chunks (googlevideo may throttle single-request downloads).
            val chunk = 4L * 1024 * 1024
            var pos = 0L
            tmp.outputStream().use { out ->
                while (true) {
                    val req = Request.Builder().url(url).header("Range", "bytes=$pos-${pos + chunk - 1}").build()
                    val read = http.newCall(req).execute().use { r ->
                        if (r.code !in listOf(200, 206)) error("HTTP ${r.code}")
                        val bytes = r.body!!.bytes(); out.write(bytes); bytes.size
                    }
                    pos += read
                    if (read < chunk) break
                }
            }
            if (pos < 64 * 1024) error("file too small")
            tmp.renameTo(target)
            dao.putDownload(DownloadEntity(songId, target.path, System.currentTimeMillis(), true))
            Result.success()
        } catch (e: Exception) {
            tmp.delete(); dao.removeDownload(songId)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
