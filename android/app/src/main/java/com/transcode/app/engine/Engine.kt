package com.transcode.app.engine

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One-time unpacking of the bundled python + yt-dlp + ffmpeg, plus the optional
 * self-update of yt-dlp (sites change often, so a fresh extractor fixes most breakages).
 */
object Engine {
    sealed interface State {
        data object Starting : State
        data object Updating : State
        data object Ready : State
        data class Failed(val message: String) : State
    }

    private const val TAG = "Engine"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initLock = Mutex()

    private val _state = MutableStateFlow<State>(State.Starting)
    val state: StateFlow<State> = _state.asStateFlow()

    fun start(context: Context) {
        val app = context.applicationContext
        scope.launch { ensureReady(app) }
    }

    /** Blocks (suspends) until the binaries are unpacked; safe to call from any worker. */
    suspend fun ensureReady(context: Context) = initLock.withLock {
        if (_state.value == State.Ready) return@withLock
        try {
            YoutubeDL.init(context)
            FFmpeg.init(context)
            autoUpdateIfStale(context)
            _state.value = State.Ready
        } catch (t: Throwable) {
            Log.e(TAG, "init failed", t)
            _state.value = State.Failed(t.message ?: t.javaClass.simpleName)
            throw t
        }
    }

    /**
     * The yt-dlp bundled in the library is older than the `--js-runtimes` flag the library
     * always passes (needed for YouTube), so a fresh install can't download anything until
     * yt-dlp is updated. Update on first run, then at most every few days to keep site
     * extractors current. A failed update (offline) isn't fatal; we retry next launch.
     */
    private fun autoUpdateIfStale(context: Context) {
        val prefs = context.getSharedPreferences("engine", Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_UPDATE, 0L)
        if (System.currentTimeMillis() - last < UPDATE_INTERVAL_MS) return
        _state.value = State.Updating
        try {
            YoutubeDL.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
            prefs.edit().putLong(KEY_LAST_UPDATE, System.currentTimeMillis()).apply()
            Log.i(TAG, "yt-dlp now ${version(context)}")
        } catch (t: Throwable) {
            Log.w(TAG, "auto-update failed; will retry next launch", t)
        }
    }

    private const val KEY_LAST_UPDATE = "last_update"
    private const val UPDATE_INTERVAL_MS = 3L * 24 * 60 * 60 * 1000

    fun version(context: Context): String? = runCatching { YoutubeDL.versionName(context) }.getOrNull()

    /** Returns a human-readable result string. */
    suspend fun update(context: Context): String {
        ensureReady(context)
        return try {
            val status = YoutubeDL.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
            context.getSharedPreferences("engine", Context.MODE_PRIVATE).edit()
                .putLong(KEY_LAST_UPDATE, System.currentTimeMillis()).apply()
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "Updated to ${version(context) ?: "latest"}"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date"
                null -> "Update check finished"
            }
        } catch (t: Throwable) {
            Log.e(TAG, "update failed", t)
            "Update failed: ${t.message ?: t.javaClass.simpleName}"
        }
    }
}
