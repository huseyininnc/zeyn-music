package com.zeynsoft.music.data

import android.content.Context
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * Two-level cache: memory (LRU) + disk (zm-cache folder under cacheDir, JSON with expiry).
 * get(): skips the network if a fresh entry exists; otherwise fetches and stores; returns the stale entry if the fetch fails.
 * peek(): returns instantly ignoring expiry (to avoid an empty screen), then refreshes in the background.
 */
object Cache {
    const val MIN = 60_000L
    const val HOUR = 60 * MIN
    const val DAY = 24 * HOUR

    private lateinit var dir: File
    private val mem = LruCache<String, Pair<Long, String>>(600)

    fun init(c: Context) {
        dir = File(c.cacheDir, "zm-cache").apply { mkdirs() }
    }

    private fun file(key: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$h.json")
    }

    /** (write time, text) */
    private fun read(key: String): Pair<Long, String>? {
        mem.get(key)?.let { return it }
        if (!::dir.isInitialized) return null
        val f = file(key)
        if (!f.exists()) return null
        return runCatching { JSONObject(f.readText()) }.getOrNull()?.let {
            (it.getLong("t") to it.getString("v")).also { e -> mem.put(key, e) }
        }
    }

    private fun write(key: String, value: String, at: Long = System.currentTimeMillis()) {
        mem.put(key, at to value)
        if (!::dir.isInitialized) return
        runCatching {
            val tmp = File(dir, "${file(key).name}.tmp")
            tmp.writeText(JSONObject().put("t", at).put("v", value).toString())
            tmp.renameTo(file(key))
        }
    }

    fun <T> get(key: String, ttl: Long, enc: (T) -> String, dec: (String) -> T, fetch: () -> T): T {
        val hit = read(key)
        if (hit != null && System.currentTimeMillis() - hit.first < ttl) runCatching { return dec(hit.second) }
        return try {
            fetch().also { runCatching { write(key, enc(it)) } }
        } catch (e: Exception) {
            hit?.let { runCatching { dec(it.second) }.getOrNull() } ?: throw e
        }
    }

    fun <T> peek(key: String, dec: (String) -> T): T? = read(key)?.let { runCatching { dec(it.second) }.getOrNull() }
    fun <T> put(key: String, value: T, enc: (T) -> String) = write(key, enc(value))

    /** Clean up old files (at startup: older than 30 days or total over 64 MB). */
    fun trim(maxBytes: Long = 64L * 1024 * 1024, maxAge: Long = 30 * DAY) {
        if (!::dir.isInitialized) return
        val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        var total = 0L
        val now = System.currentTimeMillis()
        files.forEach { f ->
            total += f.length()
            if (total > maxBytes || now - f.lastModified() > maxAge) f.delete()
        }
    }

    // ---- codecs --------------------------------------------------------------------
    fun songJson(s: Song) = JSONObject().put("id", s.id).put("t", s.title).put("a", s.artist).put("d", s.durationSec).put("th", s.thumbnail ?: "")
    fun songOf(o: JSONObject) = Song(o.getString("id"), o.optString("t"), o.optString("a"), o.optLong("d"), o.optString("th").ifBlank { null })
    val encSongs: (List<Song>) -> String = { l -> JSONArray(l.map(::songJson)).toString() }
    val decSongs: (String) -> List<Song> = { s -> JSONArray(s).let { a -> (0 until a.length()).map { songOf(a.getJSONObject(it)) } } }
    val encStrings: (List<String>) -> String = { l -> JSONArray(l).toString() }
    val decStrings: (String) -> List<String> = { s -> JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }
    val encColls: (List<Collection>) -> String = { l ->
        JSONArray(l.map { JSONObject().put("id", it.id).put("t", it.title).put("s", it.subtitle).put("th", it.thumbnail ?: "").put("u", it.url) }).toString()
    }
    val decColls: (String) -> List<Collection> = { s ->
        JSONArray(s).let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { Collection(it.getString("id"), it.optString("t"), it.optString("s"), it.optString("th").ifBlank { null }, it.getString("u")) } }
    }
}
