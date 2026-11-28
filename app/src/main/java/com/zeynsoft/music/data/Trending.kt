package com.zeynsoft.music.data

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * World trending: an endless feed and "Random", fed from current global charts (Billboard, UK, Global, viral,
 * new releases...). Regional and Turkish songs are filtered out (by design).
 */
object Trending {
    /** Sources consumed in order: the most current charts first, then hits by genre. */
    val sources = listOf(
        "Top 100 Songs Global", "Billboard Hot 100 This Week", "Viral Hits Global", "New Music Friday",
        "Top Songs United Kingdom", "Today's Top Hits", "Trending Music This Week", "Hot Hits 2026",
        "TikTok Viral Songs", "Global Top 50", "New Pop Releases", "Hip Hop Hits 2026", "Dance Hits 2026",
        "Rock Hits 2026", "Latin Hits 2026", "R&B Hits 2026", "Indie Hits 2026", "Country Hits 2026",
        "K-Pop Hits", "Afrobeats Hits", "Electronic Hits", "Throwback Hits", "Pop Rising", "Alternative Hits",
    )

    // ---- infinite feed -----------------------------------------------------------
    // Several lists are kept open at once and interleaved (so it does not get stuck on one list).
    private class Cursor(val url: String, var page: org.schabi.newpipe.extractor.Page?, val buf: ArrayDeque<Song> = ArrayDeque(), var done: Boolean = false)
    private val mutex = Mutex()
    private var sourceIdx = 0
    private val active = ArrayList<Cursor>()
    private val seen = HashSet<String>()
    @Volatile var exhausted = false; private set
    private const val ACTIVE = 4

    /** The next [n] songs of the feed (no repeats, mixed across lists). */
    suspend fun next(n: Int = 20): List<Song> = mutex.withLock {
        // Top up the number of active lists.
        while (active.count { !it.done } < ACTIVE && sourceIdx < sources.size) {
            Discover.firstPlaylist(sources[sourceIdx++])?.url?.let { active += Cursor(it, null) }
        }
        val out = ArrayList<Song>()
        var rounds = 0
        while (out.size < n && rounds++ < 8) {
            val live = active.filter { !it.done || it.buf.isNotEmpty() }
            if (live.isEmpty()) break
            for (c in live) {
                if (c.buf.size < 3 && !c.done) {
                    val (songs, np) = runCatching { YouTubeSource.playlistPage(c.url, c.page) }.getOrElse { emptyList<Song>() to null }
                    Discover.forHome(songs).filter { seen.add(it.id) && it.durationSec in 60..600 }.forEach(c.buf::addLast)
                    c.page = np; if (np == null) c.done = true
                }
                repeat(3) { c.buf.removeFirstOrNull()?.let(out::add) }
                if (out.size >= n) break
            }
            if (active.all { it.done && it.buf.isEmpty() }) {
                active.clear()
                if (sourceIdx < sources.size) Discover.firstPlaylist(sources[sourceIdx++])?.url?.let { active += Cursor(it, null) }
            }
        }
        exhausted = out.isEmpty() && sourceIdx >= sources.size
        out
    }

    // ---- random --------------------------------------------------------------------
    private const val PREF = "random"
    private val poolMutex = Mutex()
    private var pool: List<Song> = emptyList()

    /** [n] of the world's most popular songs not yet served by Random. History resets when the pool runs out. */
    suspend fun random(c: Context, n: Int = 25): List<Song> {
        val all = poolMutex.withLock {
            if (pool.isEmpty()) pool = cachedPool()
            pool
        }
        val sp = c.getSharedPreferences(PREF, 0)
        var used = sp.getStringSet("used", emptySet())!!.toMutableSet()
        var fresh = all.filter { it.id !in used }
        if (fresh.size < n) { used = mutableSetOf(); fresh = all }
        val pick = fresh.shuffled().take(n)
        used.addAll(pick.map { it.id })
        sp.edit().putStringSet("used", used).apply()
        return pick
    }

    /** First pages of the most popular sources (~300-500 songs), loaded in parallel. */
    private suspend fun buildPool(): List<Song> = kotlinx.coroutines.coroutineScope {
        val ids = HashSet<String>()
        sources.take(10).map { q ->
            async(kotlinx.coroutines.Dispatchers.IO) {
                val url = Discover.firstPlaylist(q)?.url ?: return@async emptyList()
                runCatching { YouTubeSource.playlistPage(url, null).first }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten().let(Discover::forHome).filter { ids.add(it.id) && it.durationSec in 60..600 }
    }

    /** Prepare the pool at app start (so tapping Random does not wait). */
    suspend fun warmUp() = poolMutex.withLock { if (pool.isEmpty()) pool = cachedPool() }

    /** The pool is kept on disk for 6 hours: ready instantly at startup. */
    private suspend fun cachedPool(): List<Song> {
        Cache.peek("randpool", Cache.decSongs)?.takeIf { it.isNotEmpty() }?.let { cached ->
            val fresh = Cache.peek("randpool-at") { it.toLong() }?.let { System.currentTimeMillis() - it < 6 * Cache.HOUR } ?: false
            if (fresh) return cached
            // Stale: use it now, refresh in the background.
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                val p = buildPool(); if (p.isNotEmpty()) { pool = p; savePool(p) }
            }
            return cached
        }
        return buildPool().also { if (it.isNotEmpty()) savePool(it) }
    }

    private fun savePool(p: List<Song>) {
        Cache.put("randpool", p, Cache.encSongs)
        Cache.put("randpool-at", System.currentTimeMillis().toString()) { it }
    }
}
