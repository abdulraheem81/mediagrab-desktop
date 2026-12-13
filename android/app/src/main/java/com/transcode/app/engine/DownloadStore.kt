package com.transcode.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * In-memory list of downloads backed by a small JSON file, so history survives restarts.
 * Progress updates only touch memory; the file is rewritten when an item changes state.
 */
object DownloadStore {

    private const val FILE = "downloads.json"
    private const val MAX_ITEMS = 200

    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private lateinit var appContext: Context
    private var loaded = false

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        appContext = context.applicationContext
        _items.value = read().map {
            // Anything mid-flight when the process died will be re-run or is gone; mark it.
            if (!it.status.isTerminal && it.status != Status.QUEUED) {
                it.copy(status = Status.FAILED, error = "Interrupted. Tap retry.")
            } else it
        }
        loaded = true
    }

    fun get(id: String): DownloadItem? = _items.value.firstOrNull { it.id == id }

    fun add(item: DownloadItem) {
        _items.update { (listOf(item) + it).take(MAX_ITEMS) }
        persist()
    }

    /** Updates an item. Set [persist] for status changes; leave false for progress ticks. */
    fun update(id: String, persist: Boolean = true, transform: (DownloadItem) -> DownloadItem) {
        _items.update { list -> list.map { if (it.id == id) transform(it) else it } }
        if (persist) persist()
    }

    fun remove(id: String) {
        _items.update { list -> list.filterNot { it.id == id } }
        persist()
    }

    fun clearFinished() {
        _items.update { list -> list.filterNot { it.status.isTerminal } }
        persist()
    }

    @Synchronized
    private fun persist() {
        val array = JSONArray()
        _items.value.forEach { array.put(it.toJson()) }
        appContext.openFileOutput(FILE, Context.MODE_PRIVATE).use {
            it.write(array.toString().toByteArray())
        }
    }

    private fun read(): List<DownloadItem> = runCatching {
        val text = appContext.openFileInput(FILE).bufferedReader().use { it.readText() }
        val array = JSONArray(text)
        (0 until array.length()).mapNotNull { runCatching { array.getJSONObject(it).toItem() }.getOrNull() }
    }.getOrDefault(emptyList())

    private fun DownloadItem.toJson() = JSONObject().apply {
        put("id", id)
        put("url", url)
        put("mode", mode.name)
        put("quality", quality.name)
        putOpt("title", title)
        putOpt("uploader", uploader)
        putOpt("thumbnail", thumbnail)
        putOpt("source", source)
        put("status", status.name)
        put("progress", progress.toDouble())
        putOpt("savedUri", savedUri)
        putOpt("savedName", savedName)
        putOpt("error", error)
        put("createdAt", createdAt)
    }

    private fun JSONObject.toItem() = DownloadItem(
        id = getString("id"),
        url = getString("url"),
        mode = Mode.valueOf(getString("mode")),
        quality = Quality.from(optString("quality")),
        title = optStringOrNull("title"),
        uploader = optStringOrNull("uploader"),
        thumbnail = optStringOrNull("thumbnail"),
        source = optStringOrNull("source"),
        status = runCatching { Status.valueOf(getString("status")) }.getOrDefault(Status.FAILED),
        progress = optDouble("progress", 0.0).toFloat(),
        savedUri = optStringOrNull("savedUri"),
        savedName = optStringOrNull("savedName"),
        error = optStringOrNull("error"),
        createdAt = optLong("createdAt", System.currentTimeMillis()),
    )

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null
}
