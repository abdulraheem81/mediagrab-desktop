package com.transcode.app.engine

import com.transcode.app.Platform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Builds and runs the yt-dlp command for a single download, then moves the finished file
 * into the user's Videos/Music folder. Work happens in a scratch directory per download so
 * we can reliably find the output file afterwards.
 */
object Downloader {

    class DownloadFailed(message: String) : Exception(message)

    data class Progress(val percent: Float, val etaSeconds: Long, val line: String)

    data class Saved(val file: File)

    data class Info(val title: String?, val uploader: String?, val thumbnail: String?, val source: String?)

    private const val PROGRESS_TAG = "[MG]"

    private val running = ConcurrentHashMap<String, Process>()
    private val canceled: MutableSet<String> = ConcurrentHashMap.newKeySet()

    init {
        // Don't leave yt-dlp/ffmpeg running in the background after the window closes.
        Runtime.getRuntime().addShutdownHook(Thread { running.values.forEach(::kill) })
    }

    /** Metadata probe, used to show a title/thumbnail before the download starts. */
    suspend fun probe(url: String): Info {
        Engine.ensureReady()
        val process = Engine.processBuilder(
            listOf("--dump-single-json", "--skip-download", "--no-playlist", "--no-warnings", url)
        ).start()
        val (code, out, err) = awaitProcess(process) {
            val errText = StringBuilder()
            val errReader = thread(isDaemon = true) {
                errText.append(process.errorStream.bufferedReader(Charsets.UTF_8).readText())
            }
            val outText = process.inputStream.bufferedReader(Charsets.UTF_8).readText()
            val exit = process.waitFor()
            errReader.join(2000)
            Triple(exit, outText, errText.toString())
        }
        val jsonLine = out.lines().lastOrNull { it.trimStart().startsWith("{") }
        if (code != 0 || jsonLine == null) throw DownloadFailed(err.ifBlank { out }.ifBlank { "yt-dlp exited with $code" })
        val info = JSONObject(jsonLine)
        fun str(key: String) = info.optString(key, "").takeIf { it.isNotBlank() && it != "null" }
        return Info(
            title = str("title") ?: str("fulltitle"),
            uploader = str("uploader") ?: str("channel"),
            thumbnail = str("thumbnail"),
            source = str("extractor_key") ?: str("extractor"),
        )
    }

    suspend fun download(item: DownloadItem, onProgress: (Progress) -> Unit): Saved {
        Engine.ensureReady()

        val workDir = File(Platform.dataDir, "work/${item.id}").apply {
            deleteRecursively()
            mkdirs()
        }

        try {
            canceled.remove(item.id)
            val process = Engine.processBuilder(buildArgs(item, workDir)).redirectErrorStream(true).start()
            running[item.id] = process
            val tail = ArrayDeque<String>()

            val exitCode = try {
                awaitProcess(process) {
                    process.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.forEach { line ->
                            tail.addLast(line)
                            if (tail.size > 40) tail.removeFirst()
                            onProgress(parse(line))
                        }
                    }
                    process.waitFor()
                }
            } finally {
                running.remove(item.id)
            }

            if (item.id in canceled) throw CancellationException("Canceled")

            val expectedExt = if (item.mode == Mode.AUDIO) "mp3" else "mp4"
            val produced = pickOutputFile(workDir)
            // yt-dlp can exit non-zero over a small post-processing hiccup (e.g. cover art)
            // even though the finished file is there; accept it if it has the right type.
            if (exitCode != 0 && produced?.extension?.lowercase() != expectedExt) {
                throw DownloadFailed(tail.filter { it.isNotBlank() && !it.startsWith(PROGRESS_TAG) }.joinToString("\n"))
            }
            produced ?: throw DownloadFailed("The download finished but no media file was produced.")

            val dest = uniqueTarget(Platform.outputDir(item.mode == Mode.AUDIO), produced.name)
            Files.move(produced.toPath(), dest.toPath())
            return Saved(dest)
        } finally {
            workDir.deleteRecursively()
        }
    }

    fun cancel(id: String) {
        canceled.add(id)
        running[id]?.let(::kill)
    }

    /** Kills yt-dlp and everything it started (ffmpeg, and on Windows the PyInstaller child). */
    private fun kill(process: Process) {
        runCatching { process.descendants().forEach { it.destroyForcibly() } }
        process.destroyForcibly()
    }

    /** Runs blocking process I/O on its own thread; cancelling the coroutine kills the process. */
    private suspend fun <T> awaitProcess(process: Process, block: () -> T): T =
        suspendCancellableCoroutine { cont ->
            thread(isDaemon = true, name = "yt-dlp-io") {
                val result = runCatching(block)
                if (cont.isActive) cont.resumeWith(result)
            }
            cont.invokeOnCancellation { kill(process) }
        }

    private fun buildArgs(item: DownloadItem, workDir: File): List<String> = buildList {
        // Keep names short on Windows so the full path stays under the 260-character limit.
        val titleBytes = if (Platform.os == Platform.Os.WINDOWS) 100 else 180
        add("-o"); add(File(workDir, "%(title).${titleBytes}B.%(ext)s").absolutePath)
        add("--no-playlist")
        add("--no-warnings")
        add("--no-mtime")
        add("--newline")
        add("--retries"); add("5")
        add("--no-part")
        // Machine-readable progress lines; parsed in [parse].
        add("--progress-template")
        add(
            "download:$PROGRESS_TAG%(progress.downloaded_bytes)s|%(progress.total_bytes)s|" +
                "%(progress.total_bytes_estimate)s|%(progress.eta)s"
        )

        when (item.mode) {
            Mode.AUDIO -> {
                add("-f"); add("bestaudio/best")
                add("--extract-audio")
                add("--audio-format"); add("mp3")
                add("--audio-quality"); add("0")
                add("--embed-thumbnail")
                add("--add-metadata")
            }

            Mode.VIDEO -> {
                val height = item.quality.maxHeight
                add("-f"); add("bv*+ba/b")
                // Prefer the highest resolution under the cap, then MP4/M4A streams so the
                // result plays everywhere without re-encoding.
                add("-S"); add(if (height == null) "res,ext:mp4:m4a" else "res:$height,ext:mp4:m4a")
                add("--merge-output-format"); add("mp4")
                add("--remux-video"); add("mp4")
                add("--add-metadata")
            }
        }
        add(item.url)
    }

    private fun parse(line: String): Progress {
        val trimmed = line.trim()
        if (!trimmed.startsWith(PROGRESS_TAG)) return Progress(-1f, -1, line)
        val parts = trimmed.removePrefix(PROGRESS_TAG).split('|')
        fun num(i: Int) = parts.getOrNull(i)?.trim()?.toDoubleOrNull()
        val done = num(0) ?: 0.0
        val total = num(1) ?: num(2)
        val percent = if (total != null && total > 0) (done / total * 100).coerceIn(0.0, 100.0).toFloat() else -1f
        val eta: Long = num(3)?.toLong() ?: -1L
        return Progress(percent, eta, line)
    }

    /** The largest media file in the work dir is the finished download. */
    private fun pickOutputFile(workDir: File): File? =
        workDir.walkTopDown()
            .filter { it.isFile && it.length() > 0 }
            .filterNot { it.name.endsWith(".part") || it.name.endsWith(".ytdl") }
            .maxByOrNull { it.length() }

    /** "Name.mp4", or "Name (2).mp4" if that's taken. */
    private fun uniqueTarget(dir: File, name: String): File {
        var candidate = File(dir, name)
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        var n = 2
        while (candidate.exists()) {
            candidate = File(dir, if (ext.isEmpty()) "$base ($n)" else "$base ($n).$ext")
            n++
        }
        return candidate
    }
}
