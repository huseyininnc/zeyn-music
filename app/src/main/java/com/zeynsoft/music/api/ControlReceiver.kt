package com.zeynsoft.music.api

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zeynsoft.music.data.Library
import com.zeynsoft.music.data.YouTubeSource
import com.zeynsoft.music.player.PlayerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

/**
 * External control API (launcher, Tasker, ADB, CLI/MCP on a PC): controls the app without opening it.
 *
 *   am broadcast -a com.zeynsoft.music.CONTROL -n com.zeynsoft.music/.api.ControlReceiver --es cmd <command> [--es query "..."] [--el ms N] [--ei min N]
 *
 * Commands: state, play_query, enqueue_query, play_next_query, search, play, pause, toggle, next, previous,
 * seek(ms), shuffle(on), repeat, like, sleep(min; 0 = cancel), speed(rate), queue.
 * The result is returned as JSON in the ordered broadcast's result data (the am broadcast "data=" line).
 */
class ControlReceiver : BroadcastReceiver() {
    // Commands that START playback cannot get audio focus from the background (Android); for those
    // `am start -a com.zeynsoft.music.COMMAND --ez bg true ...` (MainActivity runs it and moves to the background).
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        scope.launch {
            val out = runCatching { withTimeout(25_000) { ControlApi.handle(app, intent) } }
                .getOrElse { JSONObject().put("ok", false).put("error", it.message ?: it.javaClass.simpleName) }
            pending.resultCode = if (out.optBoolean("ok", true)) 1 else 0
            pending.resultData = out.toString()
            pending.finish()
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    }
}

/** Command executor: used by both ControlReceiver (broadcast) and MainActivity (COMMAND intent). */
object ControlApi {
    suspend fun handle(c: Context, i: Intent): JSONObject {
        PlayerConnection.connect(c)
        PlayerConnection.awaitReady()
        val q = i.getStringExtra("query")?.trim().orEmpty()
        val p = PlayerConnection
        when (val cmd = i.getStringExtra("cmd") ?: "state") {
            "state" -> {}
            "play_query", "enqueue_query", "play_next_query" -> {
                require(q.isNotEmpty()) { "query is required" }
                val songs = withContext(Dispatchers.IO) { YouTubeSource.searchSongs(q) }
                val first = songs.firstOrNull() ?: return err("no results: $q")
                when (cmd) {
                    "play_query" -> p.play(first)
                    "enqueue_query" -> p.enqueue(first)
                    else -> p.playNext(first)
                }
                return state().put("matched", songJson(first))
            }
            "search" -> {
                require(q.isNotEmpty()) { "query is required" }
                val songs = withContext(Dispatchers.IO) { YouTubeSource.searchSongs(q) }.take(i.getIntExtra("limit", 10))
                return JSONObject().put("ok", true).put("results", JSONArray(songs.map(::songJson)))
            }
            "play_id" -> {
                val id = i.getStringExtra("id") ?: return err("id is required")
                val r = withContext(Dispatchers.IO) { YouTubeSource.resolve(id) }
                p.play(r.song)
            }
            "random" -> {
                val pick = withContext(Dispatchers.IO) { com.zeynsoft.music.data.Trending.random(c, i.getIntExtra("limit", 25)) }
                if (pick.isEmpty()) return err("could not load list")
                p.play(pick)
            }
            "play" -> if (!p.state.value.playing) p.toggle()
            "pause" -> p.pause()
            "toggle" -> p.toggle()
            "next" -> p.next()
            "previous" -> p.previous()
            "seek" -> p.seek(i.getLongExtra("ms", 0))
            "shuffle" -> p.setShuffle(i.getBooleanExtra("on", !p.state.value.shuffle))
            "repeat" -> p.cycleRepeat()
            "like" -> p.state.value.song?.let { Library.toggleLike(it) } ?: return err("nothing is playing")
            "sleep" -> i.getIntExtra("min", 0).let { if (it <= 0) p.cancelSleep() else p.sleepIn(it * 60_000L) }
            "download" -> {
                val song = p.state.value.song ?: return err("nothing is playing")
                if (song.id !in Library.downloadedIds.value) Library.toggleDownload(song)
            }
            "playlist_build" -> {
                val name = i.getStringExtra("name")?.trim().orEmpty()
                val queries = i.getStringExtra("queries").orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }
                require(name.isNotEmpty() && queries.isNotEmpty()) { "name and queries are required" }
                val found = ArrayList<com.zeynsoft.music.data.Song>()
                val missing = JSONArray()
                for (qq in queries) {
                    val s = runCatching { withContext(Dispatchers.IO) { YouTubeSource.searchSongs(qq) }.firstOrNull() }.getOrNull()
                    if (s != null) found += s else missing.put(qq)
                }
                val id = withContext(Dispatchers.IO) { Library.buildPlaylist(name, found, i.getBooleanExtra("download", true)) }
                return JSONObject().put("ok", true).put("playlist_id", id).put("name", name)
                    .put("added", JSONArray(found.map(::songJson))).put("missing", missing)
            }
            "playlist_play" -> {
                val name = i.getStringExtra("name")?.trim().orEmpty()
                val songs = withContext(Dispatchers.IO) { kotlinx.coroutines.withTimeoutOrNull(5_000) { Library.playlistByName(name) } }.orEmpty()
                if (songs.isEmpty()) return err("playlist not found or empty: $name")
                p.play(songs)
            }
            "downloads" -> return JSONObject().put("ok", true).put("downloaded", JSONArray(Library.downloadedIds.value.toList()))
            "speed" -> p.setSpeed(i.getFloatExtra("rate", 1f))
            "queue" -> return state().put("queue", JSONArray(p.state.value.queue.map(::songJson)))
            else -> return err("unknown command: $cmd")
        }
        kotlinx.coroutines.delay(400)
        return state()
    }

    fun state(): JSONObject {
        val s = PlayerConnection.snapshot()
        return JSONObject().put("ok", true)
            .put("playing", s.playing).put("buffering", s.buffering)
            .put("song", s.song?.let(::songJson) ?: JSONObject.NULL)
            .put("position_ms", s.positionMs).put("duration_ms", s.durationMs)
            .put("queue_index", s.index).put("queue_size", s.queue.size)
            .put("shuffle", s.shuffle).put("repeat", s.repeat)
            .put("liked", s.song?.id?.let { it in Library.likedIds.value } ?: false)
    }

    fun songJson(s: com.zeynsoft.music.data.Song) = JSONObject()
        .put("id", s.id).put("title", s.title).put("artist", s.artist).put("duration_s", s.durationSec)

    fun err(m: String) = JSONObject().put("ok", false).put("error", m)

}
