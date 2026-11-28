package com.zeynsoft.music

import android.app.Application
import kotlinx.coroutines.launch

class ZeynMusicApp : Application(), coil.ImageLoaderFactory {
    /** Covers: 25% of memory + 256 MB disk; kept long term regardless of network cache headers. */
    override fun newImageLoader(): coil.ImageLoader = coil.ImageLoader.Builder(this)
        .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.25).build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(256L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .crossfade(true)
        .build()

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.zeynsoft.music.data.Cache.init(this)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { com.zeynsoft.music.data.Cache.trim() }
        com.zeynsoft.music.data.OkHttpDownloader.httpCacheDir = cacheDir.resolve("http")
        com.zeynsoft.music.data.Library.init(this)
        // Prepare the Random pool in the background.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { runCatching { com.zeynsoft.music.data.Trending.warmUp() } }
        com.zeynsoft.music.player.StreamResolver.localFile = { id -> com.zeynsoft.music.data.Downloads.file(this, id).takeIf { it.exists() } }
        com.zeynsoft.music.player.AutoQueue.onPlayed = { com.zeynsoft.music.data.Library.recordPlay(it) }
    }

    companion object {
        lateinit var instance: ZeynMusicApp
            private set
    }
}
