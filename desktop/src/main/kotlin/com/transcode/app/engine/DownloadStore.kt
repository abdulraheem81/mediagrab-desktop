package com.transcode.app.engine

import com.transcode.app.Platform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * In-memory list of downloads backed by a small JSON file, so history survives restarts.
 * Progress updates only touch memory; the file is rewritten when an item changes state.
 */
object DownloadStore {

    private const val MAX_ITEMS = 200
    private val file get() = File(Platform.dataDir, "downloads.json")

    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()

    private var loaded = false

    @Synchronized
    fun init() {
        if (loaded) return
        _items.value = read().map {
            // Anything mid-flight when the app quit didn't finish; mark it so it can be retried.
            if (!it.status.isTerminal) it.copy(status = Status.FAILED, error = "Interrupted. Click retry.") else it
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
        runCatching {
            val tmp = File(file.parentFile, "downloads.json.tmp")
            tmp.writeText(array.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }
    }

    private fun read(): List<DownloadItem> = runCatching {
        val array = JSONArray(file.readText(Charsets.UTF_8))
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
        putOpt("savedPath", savedPath)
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
        savedPath = optStringOrNull("savedPath"),
        savedName = optStringOrNull("savedName"),
        error = optStringOrNull("error"),
        createdAt = optLong("createdAt", System.currentTimeMillis()),
    )

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) getString(key) else null
}
