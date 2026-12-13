package com.transcode.app.engine

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Builds and runs the yt-dlp command for a single download, then hands the finished
 * file to [MediaSaver]. Work happens in a scratch directory per download so we can
 * reliably find the output file afterwards.
 */
object Downloader {

    private const val TAG = "Downloader"

    class DownloadFailed(message: String, cause: Throwable? = null) : Exception(message, cause)

    data class Progress(val percent: Float, val etaSeconds: Long, val line: String)

    data class Result(val savedUri: String, val displayName: String)

    data class Info(val title: String?, val uploader: String?, val thumbnail: String?, val source: String?)

    /** Metadata probe, used to show a title/thumbnail before the download starts. */
    suspend fun probe(context: Context, url: String): Info {
        Engine.ensureReady(context)
        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-warnings")
        }
        val info = runInterruptible(Dispatchers.IO) { YoutubeDL.getInfo(request) }
        return Info(
            title = info.title ?: info.fulltitle,
            uploader = info.uploader,
            thumbnail = info.thumbnail,
            source = info.extractorKey ?: info.extractor,
        )
    }

    suspend fun download(
        context: Context,
        item: DownloadItem,
        onProgress: (Progress) -> Unit,
    ): Result {
        Engine.ensureReady(context)

        val workDir = File(context.cacheDir, "work/${item.id}").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            val request = buildRequest(item, workDir)
            // runInterruptible: cancelling the coroutine interrupts the thread, and the library
            // responds to the interrupt by killing the yt-dlp process.
            val response = runInterruptible(Dispatchers.IO) {
                YoutubeDL.execute(
                    request = request,
                    processId = item.id,
                    redirectErrorStream = false,
                    callback = { percent, eta, line -> onProgress(Progress(percent, eta, line)) },
                )
            }
            Log.d(TAG, "yt-dlp exited ${response.exitCode}")

            val produced = pickOutputFile(workDir)
                ?: throw DownloadFailed("The download finished but no media file was produced.")

            val saved = withContext(Dispatchers.IO) { MediaSaver.save(context, produced, item.mode) }
            return Result(saved.uri.toString(), saved.displayName)
        } finally {
            workDir.deleteRecursively()
        }
    }

    fun cancel(id: String): Boolean = runCatching { YoutubeDL.destroyProcessById(id) }.getOrDefault(false)

    private fun buildRequest(item: DownloadItem, workDir: File): YoutubeDLRequest =
        YoutubeDLRequest(item.url).apply {
            addOption("-o", "${workDir.absolutePath}/%(title).180B.%(ext)s")
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--no-mtime")
            // Progress lines are what the UI parses, so keep them coming.
            addOption("--newline")
            addOption("--retries", 5)
            addOption("--no-part")

            when (item.mode) {
                Mode.AUDIO -> {
                    addOption("-f", "bestaudio/best")
                    addOption("--extract-audio")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "0")
                    addOption("--embed-thumbnail")
                    addOption("--add-metadata")
                }

                Mode.VIDEO -> {
                    val height = item.quality.maxHeight
                    addOption("-f", "bv*+ba/b")
                    // Prefer the highest resolution under the cap, then MP4/M4A streams so the
                    // result plays everywhere without re-encoding.
                    addOption("-S", if (height == null) "res,ext:mp4:m4a" else "res:$height,ext:mp4:m4a")
                    addOption("--merge-output-format", "mp4")
                    addOption("--remux-video", "mp4")
                    addOption("--add-metadata")
                }
            }
        }

    /** The largest media file in the work dir is the finished download. */
    private fun pickOutputFile(workDir: File): File? =
        workDir.walkTopDown()
            .filter { it.isFile && it.length() > 0 }
            .filterNot { it.name.endsWith(".part") || it.name.endsWith(".ytdl") }
            .maxByOrNull { it.length() }
}
