package com.zeynsoft.music.player

import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.zeynsoft.music.data.Song
import com.zeynsoft.music.data.YouTubeSource
import java.util.concurrent.Executors

/**
 * Autoplay (radio): when the last track is reached, adds related tracks to the queue.
 * onPlayed is also called to record every played track in history.
 */
@UnstableApi
object AutoQueue {
    @Volatile var enabled = true
    @Volatile var onPlayed: (Song) -> Unit = {}
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun attach(player: Player) {
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                item?.let { onPlayed(it.toSong()) }
                maybeExtend(player)
            }
        })
    }

    private fun maybeExtend(player: Player) {
        if (!enabled || player.mediaItemCount == 0) return
        if (player.currentMediaItemIndex < player.mediaItemCount - 2) return
        val seed = player.currentMediaItem?.mediaId ?: return
        val have = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
        io.execute {
            val rel = StreamResolver.related[seed] ?: runCatching { YouTubeSource.resolve(seed).related }.getOrDefault(emptyList())
            val add = com.zeynsoft.music.data.Discover.filterSongs(rel).filter { it.id !in have && it.durationSec in 60..900 }.take(10)
            if (add.isNotEmpty()) main.post { player.addMediaItems(add.map { it.toMediaItem() }) }
        }
    }
}
