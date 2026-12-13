package com.transcode.app.ui

import com.transcode.app.Links
import com.transcode.app.Platform
import com.transcode.app.Settings
import com.transcode.app.engine.DownloadManager
import com.transcode.app.engine.DownloadStore
import com.transcode.app.engine.Downloader
import com.transcode.app.engine.Engine
import com.transcode.app.engine.Mode
import com.transcode.app.engine.Quality
import com.transcode.app.engine.isTerminal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class InputState(
    val text: String = "",
    val url: String? = null,
    val mode: Mode = Mode.VIDEO,
    val quality: Quality = Quality.BEST,
    val probing: Boolean = false,
    val preview: Downloader.Info? = null,
    val probeError: String? = null,
)

class MainViewModel {

    // Dispatchers.Main is the Swing/AWT event thread on desktop.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val downloads = DownloadStore.items
    val engine = Engine.state
    val engineVersion = Engine.version

    private val _input = MutableStateFlow(InputState())
    val input: StateFlow<InputState> = _input.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _updating = MutableStateFlow(false)
    val updating: StateFlow<Boolean> = _updating.asStateFlow()

    private val _folderLabel = MutableStateFlow(Platform.outputLabel(audio = false))
    val folderLabel: StateFlow<String> = _folderLabel.asStateFlow()

    private var probeJob: Job? = null
    private var lastAutoPasted: String? = null

    init {
        scope.launch { DownloadManager.events.collect { _message.value = it } }
    }

    fun onTextChange(text: String) {
        val url = Links.extract(text)
        val changed = url != _input.value.url
        _input.update { it.copy(text = text, url = url, preview = if (changed) null else it.preview, probeError = null) }
        if (changed) probe(url)
    }

    /**
     * Desktop replacement for Android's share sheet: when the window comes to the front with
     * an empty box and a new link on the clipboard, drop it in.
     */
    fun onWindowFocused() {
        if (_input.value.text.isNotEmpty()) return
        val url = Links.extract(Platform.clipboardText()) ?: return
        if (url == lastAutoPasted || DownloadStore.items.value.any { it.url == url }) return
        lastAutoPasted = url
        onTextChange(url)
    }

    fun pasteFromClipboard() {
        val clip = Platform.clipboardText()
        if (Links.extract(clip) != null) onTextChange(clip!!) else showMessage("No link found in the clipboard.")
    }

    fun setMode(mode: Mode) = _input.update { it.copy(mode = mode) }
    fun setQuality(quality: Quality) = _input.update { it.copy(quality = quality) }

    fun clearInput() {
        probeJob?.cancel()
        _input.update { InputState(mode = it.mode, quality = it.quality) }
    }

    private fun probe(url: String?) {
        probeJob?.cancel()
        if (url == null) {
            _input.update { it.copy(probing = false) }
            return
        }
        probeJob = scope.launch {
            _input.update { it.copy(probing = true) }
            val result = runCatching { Downloader.probe(url) }
            if (_input.value.url != url) return@launch
            _input.update {
                it.copy(
                    probing = false,
                    preview = result.getOrNull(),
                    probeError = result.exceptionOrNull()
                        ?.takeIf { e -> e !is kotlinx.coroutines.CancellationException }
                        ?.let(DownloadManager::friendlyError),
                )
            }
        }
    }

    fun download() {
        val state = _input.value
        val url = state.url ?: run {
            _message.value = "Paste a video link first."
            return
        }
        DownloadManager.enqueue(url, state.mode, state.quality, state.preview)
        lastAutoPasted = url
        _message.value = if (state.mode == Mode.AUDIO) "MP3 download started" else "MP4 download started"
        clearInput()
    }

    fun cancel(id: String) = DownloadManager.cancel(id)
    fun retry(id: String) = DownloadManager.retry(id)
    fun remove(id: String) = DownloadStore.remove(id)
    fun clearFinished() = DownloadStore.clearFinished()
    fun consumeMessage() { _message.value = null }
    fun showMessage(text: String) { _message.value = text }
    fun retryEngine() = Engine.start()

    fun open(path: String?) {
        val file = path?.let(::File)
        if (file == null || !file.exists()) return showMessage("That file was moved or deleted.")
        if (!Platform.open(file)) showMessage("No app found to open this file.")
    }

    fun reveal(path: String?) {
        val file = path?.let(::File)
        if (file == null || !file.exists()) return showMessage("That file was moved or deleted.")
        Platform.reveal(file)
    }

    fun openDownloadsFolder(audio: Boolean) {
        Platform.open(Platform.outputDir(audio))
    }

    fun chooseFolder() {
        val start = Settings.folder?.let(::File) ?: Platform.outputDir(audio = false)
        val picked = Platform.chooseFolder("Choose where MediaGrab saves files", start) ?: return
        Settings.folder = picked.absolutePath
        _folderLabel.value = Platform.outputLabel(audio = false)
        showMessage("Saving to ${picked.absolutePath}")
    }

    fun resetFolder() {
        Settings.folder = null
        _folderLabel.value = Platform.outputLabel(audio = false)
        showMessage("Saving to the default Videos and Music folders")
    }

    fun hasActiveDownloads(): Boolean = DownloadStore.items.value.any { !it.status.isTerminal }
    fun cancelAll() = DownloadManager.cancelAll()

    fun updateEngine() {
        if (_updating.value) return
        scope.launch {
            _updating.value = true
            _message.value = "Checking for engine updates…"
            _message.value = Engine.update()
            _updating.value = false
        }
    }

}
