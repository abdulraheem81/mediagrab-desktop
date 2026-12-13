package com.transcode.app

import android.app.Application
import com.transcode.app.engine.DownloadStore
import com.transcode.app.engine.DownloadWorker
import com.transcode.app.engine.Engine

class MediaGrabApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadStore.init(this)
        DownloadWorker.createChannels(this)
        // Unpacking python/ffmpeg takes a few seconds on first launch; start it right away.
        Engine.start(this)
    }
}
