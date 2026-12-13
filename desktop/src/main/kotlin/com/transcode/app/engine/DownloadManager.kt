package com.transcode.app.engine

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Desktop stand-in for the Android WorkManager job: runs downloads as coroutines,
 * a few at a time, and keeps [DownloadStore] up to date.
 */
object DownloadManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val slots = Semaphore(3)

    /** "Saved X" / "Download failed: …" messages for the UI's snackbar. */
    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events

    val hasActive: Boolean get() = DownloadStore.items.value.any { !it.status.isTerminal }

    /** Adds a new download and starts it. Returns the new item's id. */
    fun enqueue(url: String, mode: Mode, quality: Quality, preview: Downloader.Info?): String {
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
        schedule(item.id)
        return item.id
    }

    fun retry(id: String) {
        DownloadStore.update(id) { it.copy(status = Status.QUEUED, progress = 0f, error = null, detail = null) }
        schedule(id)
    }

    fun cancel(id: String) {
        Downloader.cancel(id)
        jobs.remove(id)?.cancel()
        DownloadStore.update(id) {
            if (it.status.isTerminal) it else it.copy(status = Status.CANCELED, detail = null)
        }
    }

    fun cancelAll() {
        DownloadStore.items.value.filterNot { it.status.isTerminal }.forEach { cancel(it.id) }
    }

    private fun schedule(id: String) {
        jobs.remove(id)?.cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                slots.withPermit { run(id) }
            } finally {
                jobs.remove(id, coroutineContext.job)
            }
        }
        jobs[id] = job
        job.start()
    }

    private suspend fun run(id: String) {
        val item = DownloadStore.get(id) ?: return
        val label = item.title ?: item.url
        DownloadStore.update(id) { it.copy(status = Status.PREPARING, progress = 0f, error = null, detail = "Starting…") }

        var lastUiUpdate = 0L
        try {
            val saved = Downloader.download(item) { p ->
                val line = p.line.trim()
                val status = when {
                    line.startsWith("[ExtractAudio]") || line.startsWith("[Merger]") ||
                        line.startsWith("[VideoRemuxer]") || line.startsWith("[VideoConvertor]") ||
                        line.startsWith("[EmbedThumbnail]") || line.startsWith("[Metadata]") -> Status.CONVERTING
                    p.percent >= 0f -> Status.DOWNLOADING
                    else -> null // other chatter: keep the current status
                }
                val now = System.currentTimeMillis()
                if (status == null || (status == Status.DOWNLOADING && now - lastUiUpdate < 250)) return@download
                lastUiUpdate = now
                DownloadStore.update(id, persist = false) {
                    if (it.status.isTerminal) return@update it
                    it.copy(
                        status = status,
                        progress = if (p.percent >= 0f) p.percent / 100f else it.progress,
                        etaSeconds = p.etaSeconds,
                        detail = if (status == Status.CONVERTING) {
                            if (it.mode == Mode.AUDIO) "Converting to MP3…" else "Finishing MP4…"
                        } else null,
                    )
                }
            }
            DownloadStore.update(id) {
                it.copy(
                    status = Status.DONE,
                    progress = 1f,
                    detail = null,
                    savedPath = saved.file.absolutePath,
                    savedName = saved.file.name,
                    title = it.title ?: saved.file.nameWithoutExtension,
                )
            }
            _events.tryEmit("Saved ${saved.file.name}")
        } catch (e: CancellationException) {
            DownloadStore.update(id) { it.copy(status = Status.CANCELED, detail = null) }
        } catch (t: Throwable) {
            val message = friendlyError(t)
            DownloadStore.update(id) { it.copy(status = Status.FAILED, detail = null, error = message) }
            _events.tryEmit("Download failed: $label")
        }
    }

    fun friendlyError(t: Throwable): String {
        val raw = (t.message ?: t.javaClass.simpleName).trim()
        val lines = raw.lines().filter { it.isNotBlank() }
        val lastError = lines.lastOrNull { it.contains("ERROR", ignoreCase = true) } ?: lines.lastOrNull() ?: raw
        val text = lastError.substringAfter("ERROR:").trim()
        return when {
            text.contains("Unsupported URL", true) -> "This link isn't supported."
            text.contains("Private video", true) || text.contains("login", true) ||
                text.contains("cookies", true) -> "This video needs a login (private or restricted)."
            text.contains("Sign in to confirm", true) -> "YouTube asked to confirm you're not a bot. Try again later or update the engine."
            text.contains("Unable to resolve host", true) || text.contains("Network is unreachable", true) ||
                text.contains("getaddrinfo failed", true) || text.contains("Failed to resolve", true) ||
                text.contains("Name or service not known", true) || text.contains("nodename nor servname", true) ||
                text.contains("timed out", true) -> "Network problem. Check your connection."
            text.contains("No space left", true) || text.contains("not enough space", true) -> "Not enough disk space."
            text.contains("Requested format is not available", true) -> "That quality isn't available. Try \"Best\"."
            text.contains("ffmpeg", true) && text.contains("not found", true) -> "ffmpeg is missing. Restart the app to reinstall it."
            else -> text.take(300)
        }
    }
}
