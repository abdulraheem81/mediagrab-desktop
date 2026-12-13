package com.transcode.app.engine

/** What kind of file the user wants out of a link. */
enum class Mode { VIDEO, AUDIO }

/** Video height ceiling, or [BEST] for whatever the site offers. */
enum class Quality(val label: String, val maxHeight: Int?) {
    BEST("Best", null),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480),
    P360("360p", 360);

    companion object {
        fun from(name: String?) = entries.firstOrNull { it.name == name } ?: BEST
    }
}

enum class Status { QUEUED, PREPARING, DOWNLOADING, CONVERTING, SAVING, DONE, FAILED, CANCELED }

val Status.isTerminal: Boolean
    get() = this == Status.DONE || this == Status.FAILED || this == Status.CANCELED

/** One row in the downloads list. */
data class DownloadItem(
    val id: String,
    val url: String,
    val mode: Mode,
    val quality: Quality = Quality.BEST,
    val title: String? = null,
    val uploader: String? = null,
    val thumbnail: String? = null,
    val source: String? = null,
    val status: Status = Status.QUEUED,
    val progress: Float = 0f,
    val etaSeconds: Long = -1,
    val detail: String? = null,
    /** Absolute path of the finished file on disk. */
    val savedPath: String? = null,
    val savedName: String? = null,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
