package com.zeynsoft.music.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.zeynsoft.music.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The UI's single entry point to the player: MediaController + state flows for Compose to observe. */
object PlayerConnection {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controller: MediaController? = null
    val ready get() = controller != null
    suspend fun awaitReady() { var n = 0; while (controller == null && n++ < 100) delay(50) }

    data class State(
        val song: Song? = null,
        val playing: Boolean = false,
        /** User intent: true while playing or buffering to play (isPlaying drops briefly while buffering). */
        val playWhenReady: Boolean = false,
        val ended: Boolean = false,
        val buffering: Boolean = false,
        val positionMs: Long = 0,
        val durationMs: Long = 0,
        val queue: List<Song> = emptyList(),
        val index: Int = 0,
        val shuffle: Boolean = false,
        val repeat: Int = Player.REPEAT_MODE_OFF,
        val error: String? = null,
    )
    // Separate flows: the UI recomposes only when the part it uses changes.
    // state: song/playing/queue status (on events), position: position only (every 500 ms while playing), queue: queue (on timeline change).
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position
    private val _currentId = MutableStateFlow<String?>(null)
    val currentId: StateFlow<String?> = _currentId
    private var queueCache: List<Song> = emptyList()
    private var queueDirty = true

    /** Full current state for the API and CLI (including position). */
    fun snapshot(): State = _state.value.copy(positionMs = controller?.currentPosition?.coerceAtLeast(0) ?: _position.value)

    fun connect(c: Context) {
        if (controller != null) return
        scope.launch {
            val token = SessionToken(c, ComponentName(c, PlaybackService::class.java))
            val ctl = MediaController.Builder(c, token).buildAsync().await()
            controller = ctl
            ctl.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    if (events.contains(Player.EVENT_TIMELINE_CHANGED)) queueDirty = true
                    refresh()
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    _state.value = _state.value.copy(error = error.errorCodeName)
                }
            })
            refresh()
            while (isActive) { delay(500); if (ctl.isPlaying) _position.value = ctl.currentPosition.coerceAtLeast(0) }
        }
    }

    private fun refresh() {
        val p = controller ?: return
        if (queueDirty) { queueCache = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).toSong() }; queueDirty = false }
        val q = queueCache
        _position.value = p.currentPosition.coerceAtLeast(0)
        _currentId.value = p.currentMediaItem?.mediaId
        _state.value = State(
            song = p.currentMediaItem?.toSong(),
            playing = p.isPlaying,
            playWhenReady = p.playWhenReady,
            ended = p.playbackState == Player.STATE_ENDED,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            positionMs = 0,
            durationMs = p.duration.takeIf { it > 0 } ?: ((p.currentMediaItem?.toSong()?.durationSec ?: 0) * 1000),
            queue = q, index = p.currentMediaItemIndex,
            shuffle = p.shuffleModeEnabled, repeat = p.repeatMode,
            error = if (p.playerError != null) _state.value.error else null,
        )
    }

    /** Play the list starting from the given track. */
    fun play(songs: List<Song>, start: Int = 0) {
        val p = controller ?: return
        p.setMediaItems(songs.map { it.toMediaItem() }, start, 0)
        p.prepare(); p.play()
    }
    fun play(song: Song) = play(listOf(song))
    fun playNext(song: Song) { controller?.let { it.addMediaItem((it.currentMediaItemIndex + 1).coerceAtMost(it.mediaItemCount), song.toMediaItem()) } }
    fun enqueue(song: Song) { controller?.addMediaItem(song.toMediaItem()) }
    fun toggle() { controller?.let { if (it.isPlaying) it.pause() else { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.play() } } }
    fun next() = controller?.seekToNextMediaItem()
    fun previous() = controller?.seekToPrevious()
    fun seek(ms: Long) = controller?.seekTo(ms)
    fun skipTo(index: Int) = controller?.seekTo(index, 0)
    fun remove(index: Int) = controller?.removeMediaItem(index)
    fun move(from: Int, to: Int) = controller?.moveMediaItem(from, to)
    fun setShuffle(on: Boolean) { controller?.shuffleModeEnabled = on }
    fun cycleRepeat() { controller?.let { it.repeatMode = (it.repeatMode + 1) % 3 } }
    fun setSpeed(speed: Float) { controller?.setPlaybackSpeed(speed) }
    fun pause() = controller?.pause()
    fun resume() { controller?.let { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.play() } }

    // ---- sleep timer ----
    private var sleepJob: kotlinx.coroutines.Job? = null
    private var sleepAtEnd = false
    fun sleepIn(ms: Long) { cancelSleep(); sleepJob = scope.launch { delay(ms); controller?.pause() } }
    fun sleepAtEndOfTrack() {
        cancelSleep(); sleepAtEnd = true
        val p = controller ?: return
        sleepJob = scope.launch {
            val id = p.currentMediaItem?.mediaId
            while (isActive) {
                delay(500)
                val left = p.duration - p.currentPosition
                if (p.currentMediaItem?.mediaId != id || (p.duration > 0 && left < 700)) { p.pause(); break }
            }
            sleepAtEnd = false
        }
    }
    fun cancelSleep() { sleepJob?.cancel(); sleepJob = null; sleepAtEnd = false }
    val currentItem: MediaItem? get() = controller?.currentMediaItem
}
