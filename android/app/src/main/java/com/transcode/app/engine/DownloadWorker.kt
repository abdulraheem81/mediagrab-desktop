package com.transcode.app.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.transcode.app.MainActivity
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import java.util.UUID

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val itemId: String = inputData.getString(KEY_ID).orEmpty()
    private val notificationId = itemId.hashCode()
    private var lastUiUpdate = 0L

    override suspend fun doWork(): Result {
        DownloadStore.init(applicationContext)
        val item = DownloadStore.get(itemId) ?: return Result.failure()
        val label = item.title ?: item.url

        DownloadStore.update(itemId) {
            it.copy(status = Status.PREPARING, progress = 0f, error = null, detail = "Starting…")
        }
        runCatching { setForeground(foregroundInfo(label, -1f)) }

        return try {
            val result = Downloader.download(applicationContext, item) { p -> onProgress(label, p) }
            DownloadStore.update(itemId) {
                it.copy(
                    status = Status.DONE,
                    progress = 1f,
                    detail = null,
                    savedUri = result.savedUri,
                    savedName = result.displayName,
                    title = it.title ?: result.displayName.substringBeforeLast('.'),
                )
            }
            notifyFinished(label, ok = true, message = result.displayName)
            Result.success()
        } catch (e: CancellationException) {
            markCanceled()
            throw e
        } catch (e: YoutubeDL.CanceledException) {
            markCanceled()
            Result.failure()
        } catch (t: Throwable) {
            val message = friendlyError(t)
            DownloadStore.update(itemId) { it.copy(status = Status.FAILED, detail = null, error = message) }
            notifyFinished(label, ok = false, message = message)
            Result.failure()
        }
    }

    private fun markCanceled() {
        DownloadStore.update(itemId) { it.copy(status = Status.CANCELED, detail = null) }
        NotificationManagerCompat.from(applicationContext).cancel(notificationId)
    }

    private fun onProgress(label: String, p: Downloader.Progress) {
        val line = p.line.trim()
        val status = when {
            line.startsWith("[ExtractAudio]") || line.startsWith("[Merger]") ||
                line.startsWith("[VideoRemuxer]") || line.startsWith("[VideoConvertor]") ||
                line.startsWith("[EmbedThumbnail]") || line.startsWith("[Metadata]") -> Status.CONVERTING
            p.percent >= 0f -> Status.DOWNLOADING
            else -> Status.PREPARING
        }

        // The callback fires per output line; throttle UI/notification work.
        val now = System.currentTimeMillis()
        if (now - lastUiUpdate < 400 && status == Status.DOWNLOADING) return
        lastUiUpdate = now

        val fraction = if (p.percent >= 0f) p.percent / 100f else -1f
        DownloadStore.update(itemId, persist = false) {
            it.copy(
                status = status,
                progress = if (fraction >= 0f) fraction else it.progress,
                etaSeconds = p.etaSeconds,
                detail = when (status) {
                    Status.CONVERTING -> if (it.mode == Mode.AUDIO) "Converting to MP3…" else "Finishing MP4…"
                    Status.PREPARING -> "Fetching media info…"
                    else -> null
                },
            )
        }
        val shown = if (status == Status.DOWNLOADING) fraction else -1f
        // Re-posting under the foreground notification's id updates it in place.
        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(notificationId, buildProgressNotification(label, shown))
        } catch (_: SecurityException) {
            // Notification permission denied; progress still shows in the app.
        }
    }

    private fun foregroundInfo(label: String, fraction: Float): ForegroundInfo {
        val notification = buildProgressNotification(label, fraction)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun buildProgressNotification(label: String, fraction: Float): Notification =
        NotificationCompat.Builder(applicationContext, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(label)
            .setContentText(if (fraction >= 0f) "${(fraction * 100).toInt()}%" else "Working…")
            .setProgress(100, (fraction.coerceAtLeast(0f) * 100).toInt(), fraction < 0f)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                WorkManager.getInstance(applicationContext).createCancelPendingIntent(id),
            )
            .build()

    private fun notifyFinished(label: String, ok: Boolean, message: String) {
        val manager = NotificationManagerCompat.from(applicationContext)
        manager.cancel(notificationId)
        if (!manager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_DONE)
            .setSmallIcon(if (ok) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(if (ok) "Saved" else "Download failed")
            .setContentText(if (ok) message else "$label: $message")
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (ok) message else "$label\n$message"))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        try {
            manager.notify(notificationId + 1, notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked; the in-app list still shows the result.
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        applicationContext,
        0,
        Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val KEY_ID = "id"
        const val CHANNEL_PROGRESS = "downloads"
        const val CHANNEL_DONE = "finished"

        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "Active downloads", NotificationManager.IMPORTANCE_LOW)
            )
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        /** Adds a new download and starts it. Returns the new item's id. */
        fun enqueue(
            context: Context,
            url: String,
            mode: Mode,
            quality: Quality,
            preview: Downloader.Info?,
        ): String {
            DownloadStore.init(context)
            val item = DownloadItem(
                id = UUID.randomUUID().toString(),
                url = url,
                mode = mode,
                quality = quality,
                title = preview?.title,
                uploader = preview?.uploader,
                thumbnail = preview?.thumbnail,
                source = preview?.source,
            )
            DownloadStore.add(item)
            schedule(context, item.id)
            return item.id
        }

        fun retry(context: Context, id: String) {
            DownloadStore.update(id) { it.copy(status = Status.QUEUED, progress = 0f, error = null, detail = null) }
            schedule(context, id)
        }

        fun cancel(context: Context, id: String) {
            Downloader.cancel(id)
            WorkManager.getInstance(context).cancelUniqueWork(id)
            DownloadStore.update(id) {
                if (it.status.isTerminal) it else it.copy(status = Status.CANCELED, detail = null)
            }
        }

        private fun schedule(context: Context, id: String) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf(KEY_ID to id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .addTag("download")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(id, ExistingWorkPolicy.REPLACE, request)
        }

        fun friendlyError(t: Throwable): String {
            val raw = (t.message ?: t.javaClass.simpleName).trim()
            val lastError = raw.lines().lastOrNull { it.contains("ERROR", ignoreCase = true) } ?: raw.lines().last()
            val text = lastError.removePrefix("ERROR:").trim()
            return when {
                text.contains("Unsupported URL", true) -> "This link isn't supported."
                text.contains("Private video", true) || text.contains("login", true) ||
                    text.contains("cookies", true) -> "This video needs a login (private or restricted)."
                text.contains("Sign in to confirm", true) -> "YouTube asked to confirm you're not a bot. Try again later or update the engine."
                text.contains("Unable to resolve host", true) || text.contains("Network is unreachable", true) ||
                    text.contains("timed out", true) -> "Network problem. Check your connection."
                text.contains("No space left", true) -> "Not enough storage space."
                text.contains("Requested format is not available", true) -> "That quality isn't available. Try \"Best\"."
                else -> text.take(300)
            }
        }
    }
}
