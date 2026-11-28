package com.zeynsoft.music.data

/**
 * Home page content: world charts and genre playlists (via YouTube Music playlist search).
 * By design: songs the world loves, no regional (Turkish/Indian) bias.
 */
object Discover {
    data class Shelf(val titleRes: Int, val queries: List<String>)

    /** Query -> first matching playlist. */
    val charts = listOf(
        "Top 100 Songs Global", "Top Songs USA Billboard Hot 100", "Top Songs United Kingdom",
        "Today's Top Hits", "Viral Hits",
    )
    val genres = listOf(
        "Pop Hits", "Hip Hop Hits", "Rock Classics", "Dance Electronic Hits", "R&B Hits", "Chill Vibes",
        "Workout Hits", "Indie Hits", "Classic Hits 80s", "Lo-fi Beats", "Latin Hits", "Metal Essentials",
    )

    private val cache = HashMap<String, Collection?>()

    fun firstPlaylist(query: String): Collection? = synchronized(cache) { if (cache.containsKey(query)) return cache[query] }.let {
        val c = runCatching { YouTubeSource.searchPlaylists(query).firstOrNull { !it.isRegional() } }.getOrNull()
        synchronized(cache) { cache[query] = c }
        c
    }

    /** Playlist cards instantly from cache (no network) if available, so the home page does not open empty. */
    fun peekAll(queries: List<String>): List<Collection> = queries.mapNotNull { q ->
        synchronized(cache) { cache[q] } ?: Cache.peek("plsearch:" + q.trim().lowercase(), Cache.decColls)?.firstOrNull { !it.isRegional() }
    }.distinctBy { it.url }

    /** Regional (Indian subcontinent) content filter: scripts and keywords. */
    private val regionalScript = Regex("""[ऀ-෿]""") // Devanagari, Bengali, Gurmukhi, Gujarati, Tamil, Telugu, Kannada, Malayalam, Sinhala
    private val regionalWords = Regex("""\b(bollywood|hindi|punjabi|tamil|telugu|bhojpuri|haryanvi|t-series|desi|arijit|marathi|kannada|malayalam)\b""", RegexOption.IGNORE_CASE)

    fun isRegional(text: String) = regionalScript.containsMatchIn(text) || regionalWords.containsMatchIn(text)
    fun Collection.isRegional() = isRegional("$title $subtitle")
    fun Song.isRegional() = isRegional("$title $artist")

    fun filterSongs(songs: List<Song>) = songs.filterNot { it.isRegional() }

    /** Letters specific to Turkish (ğ ı ş İ): avoid Turkish bias in home page picks (search is unaffected). */
    private val turkish = Regex("""[ğışİĞŞ]""")
    fun isTurkish(s: Song) = turkish.containsMatchIn("${s.title} ${s.artist}")
    /** Non-song videos: reactions, full albums/EPs, mixes, podcasts, interviews, live streams, compilations. */
    private val notSong = Regex("""\b(reaction|react|full (album|ep)|album completo|mix 20\d\d|megamix|non[- ]?stop|playlist|podcast|interview|live ?stream|compilation|hour|hours|1 hour|10 hours|tutorial|review)\b""", RegexOption.IGNORE_CASE)
    fun isSong(s: Song) = s.durationSec in 60..600 && !notSong.containsMatchIn(s.title)
    fun forHome(songs: List<Song>) = filterSongs(songs).filterNot(::isTurkish).filter(::isSong)
}
