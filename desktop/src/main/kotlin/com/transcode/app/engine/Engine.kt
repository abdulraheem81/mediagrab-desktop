package com.transcode.app.engine

import com.transcode.app.Platform
import com.transcode.app.Platform.Os
import com.transcode.app.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * The desktop equivalent of the Android library's bundled python/ffmpeg.
 *
 * On first launch it downloads, for the current OS and CPU:
 *  - the official standalone **yt-dlp** executable (it already contains Python and the
 *    yt-dlp-ejs scripts YouTube needs),
 *  - **ffmpeg + ffprobe** (skipped if they're already installed on the system),
 *  - **Deno**, the JavaScript runtime yt-dlp uses to solve YouTube's challenges (skipped if
 *    already installed).
 * Everything goes into the app's data folder; nothing needs admin rights.
 */
object Engine {

    sealed interface State {
        data object Starting : State
        /** Fetching a component. [fraction] is 0..1, or -1 when the size is unknown. */
        data class Installing(val what: String, val fraction: Float) : State
        data object Updating : State
        data object Ready : State
        data class Failed(val message: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initLock = Mutex()

    private val _state = MutableStateFlow<State>(State.Starting)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _version = MutableStateFlow<String?>(null)
    val version: StateFlow<String?> = _version.asStateFlow()

    private val binDir: File get() = File(Platform.dataDir, "bin").apply { mkdirs() }
    private val ytDlp: File get() = File(binDir, "yt-dlp${Platform.exe}")

    @Volatile private var ffmpegDir: File? = null
    @Volatile private var deno: File? = null

    private const val UPDATE_INTERVAL_MS = 3L * 24 * 60 * 60 * 1000

    private val http: HttpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.ALWAYS)
        .connectTimeout(Duration.ofSeconds(20))
        .build()

    fun start() {
        scope.launch { runCatching { ensureReady() } }
    }

    /** Suspends until the engine is installed; safe to call from any coroutine. */
    suspend fun ensureReady() = initLock.withLock {
        if (_state.value == State.Ready) return@withLock
        _state.value = State.Starting
        try {
            withContext(Dispatchers.IO) {
                val fresh = installYtDlp()
                installFfmpeg()
                installDeno()
                if (fresh) Settings.lastEngineUpdate = System.currentTimeMillis() else autoUpdateIfStale()
                _version.value = queryVersion()
            }
            _state.value = State.Ready
        } catch (t: Throwable) {
            _state.value = State.Failed(t.message ?: t.javaClass.simpleName)
            throw t
        }
    }

    // ---- Running yt-dlp ---------------------------------------------------------------

    /** A ready-to-start yt-dlp process with the engine's ffmpeg/Deno wired in. */
    fun processBuilder(args: List<String>): ProcessBuilder {
        val cmd = buildList {
            add(ytDlp.absolutePath)
            add("--ignore-config")
            ffmpegDir?.let { add("--ffmpeg-location"); add(it.absolutePath) }
            deno?.let { add("--js-runtimes"); add("deno:${it.absolutePath}") }
            addAll(args)
        }
        return ProcessBuilder(cmd).apply {
            // Make yt-dlp talk UTF-8 so titles in any language survive (Windows defaults to a code page).
            environment()["PYTHONIOENCODING"] = "utf-8"
            environment()["PYTHONUTF8"] = "1"
            directory(binDir)
        }
    }

    /** Runs a short yt-dlp command and returns (exit code, combined output). */
    private fun runCapture(vararg args: String, timeoutSeconds: Long = 180): Pair<Int, String> {
        val process = processBuilder(args.toList()).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader(Charsets.UTF_8).readText()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IOException("yt-dlp timed out")
        }
        return process.exitValue() to output
    }

    private fun queryVersion(): String? =
        runCatching { runCapture("--version", timeoutSeconds = 60).second.trim().lines().last() }.getOrNull()

    // ---- Updating -----------------------------------------------------------------------

    private fun autoUpdateIfStale() {
        if (System.currentTimeMillis() - Settings.lastEngineUpdate < UPDATE_INTERVAL_MS) return
        _state.value = State.Updating
        // Offline isn't fatal: keep the current copy and try again next launch.
        runCatching { selfUpdate() }.onSuccess { Settings.lastEngineUpdate = System.currentTimeMillis() }
    }

    private fun selfUpdate(): String {
        val (code, out) = runCapture("-U")
        val text = out.trim()
        return when {
            text.contains("up to date", ignoreCase = true) -> "Already up to date"
            text.contains("Updated yt-dlp to", ignoreCase = true) -> "Updated to ${queryVersion() ?: "latest"}"
            code != 0 -> throw IOException(text.lines().lastOrNull { it.isNotBlank() } ?: "exit code $code")
            else -> "Update check finished"
        }
    }

    /** Menu action. Returns a human-readable result. */
    suspend fun update(): String {
        runCatching { ensureReady() }.onFailure { return "Engine isn't ready: ${it.message}" }
        return withContext(Dispatchers.IO) {
            try {
                val result = selfUpdate()
                Settings.lastEngineUpdate = System.currentTimeMillis()
                _version.value = queryVersion()
                result
            } catch (t: Throwable) {
                "Update failed: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    // ---- Installing ---------------------------------------------------------------------

    /** Returns true if yt-dlp was just downloaded (so it's already the latest). */
    private fun installYtDlp(): Boolean {
        if (ytDlp.isFile && ytDlp.length() > 0) return false
        val asset = when (Platform.os) {
            Os.WINDOWS -> "yt-dlp.exe"
            Os.MAC -> "yt-dlp_macos" // universal binary: Intel + Apple Silicon
            Os.LINUX -> if (Platform.isArm) "yt-dlp_linux_aarch64" else "yt-dlp_linux"
        }
        fetch("https://github.com/yt-dlp/yt-dlp/releases/latest/download/$asset", ytDlp, "yt-dlp")
        ytDlp.setExecutable(true, false)
        return true
    }

    private fun installFfmpeg() {
        val local = File(binDir, "ffmpeg")
        if (File(local, "ffmpeg${Platform.exe}").isFile && File(local, "ffprobe${Platform.exe}").isFile) {
            ffmpegDir = local
            return
        }
        // Already installed system-wide (Homebrew, apt, winget…)? Use that and skip a big download.
        val sysFfmpeg = Platform.which("ffmpeg")
        val sysProbe = Platform.which("ffprobe")
        if (sysFfmpeg != null && sysProbe != null && sysFfmpeg.parentFile == sysProbe.parentFile) {
            ffmpegDir = sysFfmpeg.parentFile
            return
        }

        local.mkdirs()
        when (Platform.os) {
            Os.WINDOWS -> {
                // The shared build is half the size of the static one; it needs its DLLs, so keep all of bin/.
                val zip = File(binDir, "ffmpeg.zip")
                fetch(
                    "https://github.com/BtbN/FFmpeg-Builds/releases/download/latest/ffmpeg-master-latest-win64-gpl-shared.zip",
                    zip, "ffmpeg",
                )
                unzip(zip, local) { name -> if ("/bin/" in name) name.substringAfterLast('/') else null }
                zip.delete()
            }
            Os.MAC, Os.LINUX -> {
                val os = if (Platform.os == Os.MAC) "macos" else "linux"
                val arch = if (Platform.isArm) "arm64" else "amd64"
                for (tool in listOf("ffmpeg", "ffprobe")) {
                    val zip = File(binDir, "$tool.zip")
                    fetch("https://ffmpeg.martin-riedl.de/redirect/latest/$os/$arch/release/$tool.zip", zip, tool)
                    unzip(zip, local) { name -> if (name.substringAfterLast('/') == tool) tool else null }
                    zip.delete()
                }
            }
        }
        local.listFiles()?.forEach { it.setExecutable(true, false) }
        if (!File(local, "ffmpeg${Platform.exe}").isFile) throw IOException("ffmpeg download didn't contain ffmpeg")
        ffmpegDir = local
    }

    private fun installDeno() {
        val local = File(binDir, "deno${Platform.exe}")
        if (local.isFile) {
            deno = local
            return
        }
        Platform.which("deno")?.let { deno = it; return }

        val target = when (Platform.os) {
            Os.WINDOWS -> "x86_64-pc-windows-msvc"
            Os.MAC -> if (Platform.isArm) "aarch64-apple-darwin" else "x86_64-apple-darwin"
            Os.LINUX -> if (Platform.isArm) "aarch64-unknown-linux-gnu" else "x86_64-unknown-linux-gnu"
        }
        // Not fatal: most sites work without it, and YouTube still partly works.
        runCatching {
            val zip = File(binDir, "deno.zip")
            fetch("https://github.com/denoland/deno/releases/latest/download/deno-$target.zip", zip, "JavaScript runtime")
            unzip(zip, binDir) { name -> if (name.substringAfterLast('/') == "deno${Platform.exe}") name.substringAfterLast('/') else null }
            zip.delete()
            local.setExecutable(true, false)
            if (local.isFile) deno = local
        }
    }

    // ---- Helpers ------------------------------------------------------------------------

    private fun fetch(url: String, dest: File, label: String) {
        _state.value = State.Installing(label, -1f)
        val request = HttpRequest.newBuilder(URI(url))
            .header("User-Agent", "MediaGrab-Desktop")
            .GET()
            .build()
        val response = try {
            http.send(request, HttpResponse.BodyHandlers.ofInputStream())
        } catch (e: IOException) {
            throw IOException("Couldn't download $label. Check your internet connection.", e)
        }
        if (response.statusCode() !in 200..299) {
            response.body().close()
            throw IOException("Couldn't download $label (HTTP ${response.statusCode()})")
        }
        val total = response.headers().firstValueAsLong("content-length").orElse(-1L)
        val tmp = File(dest.parentFile, dest.name + ".part")
        response.body().use { input ->
            tmp.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                var lastTick = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    done += n
                    val now = System.currentTimeMillis()
                    if (now - lastTick > 150) {
                        lastTick = now
                        _state.value = State.Installing(label, if (total > 0) done.toFloat() / total else -1f)
                    }
                }
            }
        }
        dest.delete()
        if (!tmp.renameTo(dest)) throw IOException("Couldn't save $dest")
    }

    /** Extracts the entries for which [target] returns a file name, flattened into [destDir]. */
    private fun unzip(zip: File, destDir: File, target: (String) -> String?) {
        destDir.mkdirs()
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            while (true) {
                val entry = zin.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = target(entry.name.replace('\\', '/'))?.takeIf { it.isNotBlank() } ?: continue
                File(destDir, name).outputStream().use { zin.copyTo(it) }
            }
        }
    }
}
