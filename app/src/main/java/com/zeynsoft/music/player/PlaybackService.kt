package com.zeynsoft.music.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.zeynsoft.music.MainActivity
import com.zeynsoft.music.data.OkHttpDownloader
import okhttp3.OkHttpClient
import java.io.File

/**
 * Background player. Notification, lock screen and headset buttons come through the MediaSession.
 * Pipeline: ResolvingDataSource (zm://id -> googlevideo URL) -> CacheDataSource (512 MB LRU) -> OkHttp.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val http = OkHttpDataSource.Factory(OkHttpClient()).setUserAgent(OkHttpDownloader.USER_AGENT)
        val upstream = DefaultDataSource.Factory(this, http)
        val cached = CacheDataSource.Factory()
            .setCache(cache(this))
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val resolving = ResolvingDataSource.Factory(cached, StreamResolver)

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolving))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(object : Player.Listener {
            // If the URL expired (403), resolve once more and resume where it left off.
            override fun onPlayerError(error: PlaybackException) {
                val id = player.currentMediaItem?.mediaId ?: return
                if (retried == id) return
                retried = id
                StreamResolver.invalidate(id)
                val pos = player.currentPosition
                player.prepare(); player.seekTo(pos); player.play()
            }
            override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) { retried = null }
        })
        AutoQueue.attach(player)
        // Built-in sound tuning (gentle bass and air, limiter): follows the player's audio session.
        // ExoPlayer only creates an audio session lazily; create it up front so the effect can attach now.
        val sessionId = androidx.media3.common.util.Util.generateAudioSessionIdV21(this)
        player.audioSessionId = sessionId
        SoundTuning.attach(this, sessionId)
        // Per-track loudness normalization: apply when a track starts, or as soon as its stream is resolved.
        val loudnessOf = { id: String -> StreamResolver.loudness[id] ?: com.zeynsoft.music.data.YouTubeSource.cachedLoudness(id) }
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) {
                item?.mediaId?.let { SoundTuning.setTrackLoudness(loudnessOf(it)) }
            }
        })
        StreamResolver.onResolved = { id ->
            android.os.Handler(mainLooper).post { if (player.currentMediaItem?.mediaId == id) SoundTuning.setTrackLoudness(loudnessOf(id)) }
        }
        player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onAudioSessionIdChanged(eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, audioSessionId: Int) {
                SoundTuning.attach(this@PlaybackService, audioSessionId)
                player.currentMediaItem?.mediaId?.let { SoundTuning.setTrackLoudness(loudnessOf(it)) }
            }
        })
        // When playback starts with media volume muted/very low, show Android's own volume prompt (at most once per 30 s).
        var lastVolumeWarn = 0L
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) return
                val am = getSystemService(android.media.AudioManager::class.java)
                val vol = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                val now = System.currentTimeMillis()
                if ((vol == 0 || vol * 100 / max < 10) && now - lastVolumeWarn > 30_000) {
                    lastVolumeWarn = now
                    android.widget.Toast.makeText(this@PlaybackService, com.zeynsoft.music.R.string.volume_low, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        })
        // Preload the next song: resolve its URL and cache the first 512 KB (so the transition starts instantly).
        val prefetch = java.util.concurrent.Executors.newSingleThreadExecutor()
        val prefetched = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) {
                val i = player.nextMediaItemIndex
                if (i == androidx.media3.common.C.INDEX_UNSET) return
                val nextId = player.getMediaItemAt(i).mediaId
                if (!prefetched.add(nextId)) return
                prefetch.execute {
                    runCatching {
                        if (StreamResolver.localFile(nextId)?.exists() == true) return@runCatching
                        val url = StreamResolver.urlFor(nextId)
                        val spec = androidx.media3.datasource.DataSpec.Builder().setUri(android.net.Uri.parse(url)).setKey(nextId)
                            .setLength(512L * 1024).build()
                        androidx.media3.datasource.cache.CacheWriter(cached.createDataSource(), spec, null, null).cache()
                    }
                }
            }
        })
        QueueStore.restore(this, player)
        // Save on queue/track change and on pause; also save the position every 15 s while playing.
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED))
                    QueueStore.save(this@PlaybackService, p)
            }
        })
        val saver = android.os.Handler(mainLooper)
        saver.post(object : Runnable { override fun run() { if (player.isPlaying) QueueStore.save(this@PlaybackService, player); saver.postDelayed(this, 15_000) } })

        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this, player).setSessionActivity(open).build()
    }

    private var retried: String? = null

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    /** Stop the service when the app is removed from recents and nothing is playing. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.player?.let { QueueStore.save(this, it) }
        SoundTuning.release()
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var simpleCache: SimpleCache? = null
        fun cache(c: android.content.Context): SimpleCache = simpleCache ?: synchronized(this) {
            simpleCache ?: SimpleCache(File(c.cacheDir, "media"), LeastRecentlyUsedCacheEvictor(1024L * 1024 * 1024),
                StandaloneDatabaseProvider(c)).also { simpleCache = it }
        }
    }
}
