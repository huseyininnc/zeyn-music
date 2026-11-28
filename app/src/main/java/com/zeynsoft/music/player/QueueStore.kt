package com.zeynsoft.music.player

import android.content.Context
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.zeynsoft.music.data.Song
import org.json.JSONArray
import org.json.JSONObject

/** Last queue, track and position: after the app restarts it is ready where you left off (like Spotify). */
@UnstableApi
object QueueStore {
    private const val PREF = "queue"

    fun save(c: Context, p: Player) {
        if (p.mediaItemCount == 0) return
        val items = JSONArray()
        for (i in 0 until p.mediaItemCount) {
            val s = p.getMediaItemAt(i).toSong()
            items.put(JSONObject().put("id", s.id).put("t", s.title).put("a", s.artist).put("d", s.durationSec).put("th", s.thumbnail ?: ""))
        }
        c.getSharedPreferences(PREF, 0).edit()
            .putString("items", items.toString())
            .putInt("index", p.currentMediaItemIndex)
            .putLong("pos", p.currentPosition.coerceAtLeast(0))
            .apply()
    }

    fun restore(c: Context, p: Player) {
        val sp = c.getSharedPreferences(PREF, 0)
        val arr = runCatching { JSONArray(sp.getString("items", "[]")) }.getOrNull() ?: return
        if (arr.length() == 0) return
        val songs = (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            Song(it.getString("id"), it.optString("t"), it.optString("a"), it.optLong("d"), it.optString("th").ifBlank { null })
        }
        val idx = sp.getInt("index", 0).coerceIn(0, songs.lastIndex)
        p.setMediaItems(songs.map { it.toMediaItem() }, idx, sp.getLong("pos", 0))
        p.prepare()  // playWhenReady false: does not play, just waits ready
    }
}
