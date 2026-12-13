package com.transcode.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.transcode.app.Links
import com.transcode.app.engine.DownloadStore
import com.transcode.app.engine.DownloadWorker
import com.transcode.app.engine.Downloader
import com.transcode.app.engine.Engine
import com.transcode.app.engine.Mode
import com.transcode.app.engine.Quality
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InputState(
    val text: String = "",
    val url: String? = null,
    val mode: Mode = Mode.VIDEO,
    val quality: Quality = Quality.BEST,
    val probing: Boolean = false,
    val preview: Downloader.Info? = null,
    val probeError: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val downloads = DownloadStore.items
    val engine = Engine.state

    private val _input = MutableStateFlow(InputState())
    val input: StateFlow<InputState> = _input.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _updating = MutableStateFlow(false)
    val updating: StateFlow<Boolean> = _updating.asStateFlow()

    private var probeJob: Job? = null

    fun onTextChange(text: String) {
        val url = Links.extract(text)
        val changed = url != _input.value.url
        _input.update { it.copy(text = text, url = url, preview = if (changed) null else it.preview, probeError = null) }
        if (changed) probe(url)
    }

    /** Called when a link arrives from the share sheet. */
    fun onShared(text: String?, mode: Mode? = null) {
        val url = Links.extract(text) ?: return
        _input.update { it.copy(mode = mode ?: it.mode) }
        onTextChange(url)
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
        probeJob = viewModelScope.launch {
            _input.update { it.copy(probing = true) }
            val result = runCatching { Downloader.probe(getApplication(), url) }
            if (_input.value.url != url) return@launch
            _input.update {
                it.copy(
                    probing = false,
                    preview = result.getOrNull(),
                    probeError = result.exceptionOrNull()?.let(DownloadWorker::friendlyError),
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
        DownloadWorker.enqueue(getApplication(), url, state.mode, state.quality, state.preview)
        _message.value = if (state.mode == Mode.AUDIO) "MP3 download started" else "MP4 download started"
        clearInput()
    }

    fun cancel(id: String) = DownloadWorker.cancel(getApplication(), id)
    fun retry(id: String) = DownloadWorker.retry(getApplication(), id)
    fun remove(id: String) = DownloadStore.remove(id)
    fun clearFinished() = DownloadStore.clearFinished()
    fun consumeMessage() { _message.value = null }
    fun showMessage(text: String) { _message.value = text }

    fun updateEngine() {
        if (_updating.value) return
        viewModelScope.launch {
            _updating.value = true
            _message.value = "Checking for engine updates…"
            _message.value = Engine.update(getApplication())
            _updating.value = false
        }
    }
}
