package com.transcode.app.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * Publishes a finished file into the user's shared Movies/Music collection so it shows up
 * in the gallery and music players. On API 29+ this needs no storage permission.
 */
object MediaSaver {

    private const val FOLDER = "MediaGrab"

    data class Saved(val uri: Uri, val displayName: String)

    fun save(context: Context, file: File, mode: Mode): Saved {
        val name = file.name
        val collection = when (mode) {
            Mode.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            Mode.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }
        val relative = when (mode) {
            Mode.VIDEO -> "${Environment.DIRECTORY_MOVIES}/$FOLDER"
            Mode.AUDIO -> "${Environment.DIRECTORY_MUSIC}/$FOLDER"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(file.extension, mode))
            put(MediaStore.MediaColumns.RELATIVE_PATH, relative)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values)
            ?: error("Could not create an entry in the media library")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out, DEFAULT_BUFFER_SIZE * 8) }
            } ?: error("Could not open the media library file for writing")
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }

        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)

        return Saved(uri, name)
    }

    private fun mimeOf(extension: String, mode: Mode): String = when (extension.lowercase()) {
        "mp4" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> if (mode == Mode.AUDIO) "audio/webm" else "video/webm"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "opus" -> "audio/opus"
        "ogg" -> "audio/ogg"
        else -> if (mode == Mode.AUDIO) "audio/*" else "video/*"
    }
}
