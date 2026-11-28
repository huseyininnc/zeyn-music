package com.zeynsoft.music.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Synced lyrics from LRCLIB (lrclib.net, free, no API key). */
object Lyrics {
    data class Line(val ms: Long, val text: String)
    data class Result(val synced: List<Line>, val plain: String?)

    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build()
    private val cache = HashMap<String, Result?>()

    fun fetch(song: Song): Result? = synchronized(cache) { cache[song.id] }?.let { return it } ?: run {
        val title = cleanTitle(song.title)
        // Kept on disk for 30 days (1 day for not-found results).
        val key = "lyr:${song.id}"
        Cache.peek(key) { it }?.let { raw ->
            val o = JSONObject(raw)
            val age = System.currentTimeMillis() - o.optLong("at")
            if (o.optBoolean("none") && age < Cache.DAY) return null
            if (!o.optBoolean("none")) return Result(parseLrc(o.optString("lrc")), o.optString("plain").ifEmpty { null }).also { synchronized(cache) { cache[song.id] = it } }
        }
        val r = runCatching { get(title, song.artist, song.durationSec) ?: search("$title ${song.artist}", song.durationSec) }.getOrNull()
        val lrc = r?.synced?.joinToString("\n") { l -> "[%02d:%02d.%02d]%s".format(l.ms / 60000, (l.ms / 1000) % 60, (l.ms % 1000) / 10, l.text) }.orEmpty()
        Cache.put(key, JSONObject().put("at", System.currentTimeMillis()).put("none", r == null).put("lrc", lrc).put("plain", r?.plain ?: "").toString()) { it }
        synchronized(cache) { cache[song.id] = r }
        r
    }

    private fun get(title: String, artist: String, dur: Long): Result? {
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title).addQueryParameter("artist_name", artist)
            .apply { if (dur > 0) addQueryParameter("duration", dur.toString()) }.build()
        val body = call(url.toString()) ?: return null
        return parse(JSONObject(body))
    }

    private fun search(q: String, dur: Long): Result? {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder().addQueryParameter("q", q).build()
        val arr = JSONArray(call(url.toString()) ?: return null)
        val items = (0 until arr.length()).map { arr.getJSONObject(it) }
        val best = items.filter { !it.isNull("syncedLyrics") }.minByOrNull { kotlin.math.abs(it.optDouble("duration", 0.0) - dur) }
            ?: items.firstOrNull() ?: return null
        return parse(best)
    }

    private fun call(url: String): String? = http.newCall(Request.Builder().url(url)
        .header("User-Agent", "ZeynMusic (open source music player)").build()).execute().use { if (it.isSuccessful) it.body?.string() else null }

    private fun parse(o: JSONObject): Result? {
        val synced = o.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }?.let(::parseLrc).orEmpty()
        val plain = o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return if (synced.isEmpty() && plain == null) null else Result(synced, plain)
    }

    fun parseLrc(lrc: String): List<Line> = lrc.lines().mapNotNull { line ->
        val m = Regex("""^\[(\d+):(\d+)(?:[.:](\d+))?]\s*(.*)$""").find(line.trim()) ?: return@mapNotNull null
        val (mm, ss, frac, text) = m.destructured
        val fracMs = when (frac.length) { 0 -> 0; 1 -> frac.toInt() * 100; 2 -> frac.toInt() * 10; else -> frac.take(3).toInt() }
        Line(mm.toLong() * 60_000 + ss.toLong() * 1000 + fracMs, text)
    }

    /** "Song (Official Video) [4K]" -> "Song" */
    fun cleanTitle(t: String) = t.replace(Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|4k|hd|remaster|visualizer)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "").trim()
}
