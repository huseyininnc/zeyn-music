package com.zeynsoft.music.data

import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.Locale

/**
 * YouTube / YouTube Music source (NewPipeExtractor). Network calls are blocking: call them on the IO dispatcher.
 */
object YouTubeSource {
    @Volatile private var ready = false
    private val yt get() = ServiceList.YouTube

    @Synchronized
    fun init(locale: Locale = Locale.getDefault()) {
        if (ready) return
        // Content country is US on purpose: global suggestions/charts (no regional bias); UI language comes from the device.
        NewPipe.init(OkHttpDownloader(), Localization(locale.language.ifBlank { "en" }, locale.country.ifBlank { "US" }), ContentCountry("US"))
        ready = true
    }

    /** Search with the YouTube Music "Songs" filter. */
    fun searchSongs(query: String): List<Song> =
        Cache.get("search:" + query.trim().lowercase(), 6 * Cache.HOUR, Cache.encSongs, Cache.decSongs) { searchSongsNet(query) }

    private fun searchSongsNet(query: String): List<Song> {
        init()
        val ex = yt.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        ex.fetchPage()
        return ex.initialPage.items.mapNotNull { (it as? StreamInfoItem)?.toSong() }
    }

    /** Search suggestions (while typing). */
    fun suggestions(query: String): List<String> = runCatching {
        Cache.get("sug:" + query.trim().lowercase(), Cache.DAY, Cache.encStrings, Cache.decStrings) {
            init(); yt.suggestionExtractor.suggestionList(query)
        }
    }.getOrDefault(emptyList())

    /** loudnessDb: how many dB the track is above YouTube's -14 LUFS target (null if unknown). */
    data class Resolved(val url: String, val mime: String?, val bitrate: Int, val related: List<Song>, val song: Song, val loudnessDb: Double? = null)

    /** Best playable audio stream (m4a first, then opus) + related tracks. */
    /** Cached: the stream URL is kept on disk until 20 min before its own "expire" time (plays instantly after a restart). */
    fun resolve(id: String, force: Boolean = false): Resolved {
        val key = "res:$id"
        if (!force) Cache.peek(key, ::decResolved)?.let { r ->
            val exp = Regex("""[?&]expire=(\d+)""").find(r.url)?.groupValues?.get(1)?.toLongOrNull()
            if (exp != null && exp * 1000 - System.currentTimeMillis() > 20 * Cache.MIN) return r
        }
        return resolveNet(id).also { Cache.put(key, it, ::encResolved) }
    }

    /** Loudness from the on-disk resolve cache (also works for downloaded songs played offline). */
    fun cachedLoudness(id: String): Double? = Cache.peek("res:$id", ::decResolved)?.loudnessDb

    private fun encResolved(r: Resolved) = org.json.JSONObject().put("url", r.url).put("mime", r.mime ?: "").put("br", r.bitrate)
        .put("ld", r.loudnessDb ?: Double.NaN)
        .put("song", Cache.songJson(r.song)).put("rel", Cache.encSongs(r.related)).toString()

    private fun decResolved(s: String): Resolved = org.json.JSONObject(s).let {
        Resolved(it.getString("url"), it.optString("mime").ifEmpty { null }, it.optInt("br"), Cache.decSongs(it.getString("rel")),
            Cache.songOf(it.getJSONObject("song")), it.optDouble("ld").takeIf { d -> !d.isNaN() })
    }

    private fun resolveNet(id: String): Resolved {
        init()
        val extractor = yt.getStreamExtractor("https://www.youtube.com/watch?v=$id")
        extractor.fetchPage()
        val info = StreamInfo.getInfo(extractor)
        val audio = info.audioStreams
            .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl }
            .sortedWith(compareByDescending<AudioStream> { if (it.format?.mimeType?.contains("mp4") == true) 1 else 0 }
                .thenByDescending { it.averageBitrate })
            .firstOrNull() ?: error("no audio stream: $id")
        val song = Song(id, info.name, info.uploaderName.cleanArtist(), info.duration, bestThumb(info.thumbnails))
        val related = info.relatedItems.mapNotNull { (it as? StreamInfoItem)?.toSong()?.tidy() }
        return Resolved(audio.content, audio.format?.mimeType, audio.averageBitrate, related, song, loudnessOf(extractor))
    }

    /**
     * Track loudness relative to YouTube's normalization target, read from the player response
     * (playerConfig.audioConfig: trackAbsoluteLoudnessLkfs and loudnessTargetLkfs, both LUFS).
     * NewPipeExtractor keeps the response in a private field, so this is best effort and returns null on any change.
     */
    private fun loudnessOf(extractor: Any): Double? = runCatching {
        val f = extractor.javaClass.getDeclaredField("playerResponse").apply { isAccessible = true }
        val audioConfig = ((f.get(extractor) as? Map<*, *>)?.get("playerConfig") as? Map<*, *>)?.get("audioConfig") as? Map<*, *>
            ?: run { android.util.Log.w("ZeynSound", "no audioConfig; keys=${(f.get(extractor) as? Map<*, *>)?.keys} type=${f.get(extractor)?.javaClass}"); return null }
        val absolute = (audioConfig["trackAbsoluteLoudnessLkfs"] ?: audioConfig["perceptualLoudnessDb"]) as? Number ?: return null
        val target = (audioConfig["loudnessTargetLkfs"] as? Number)?.toDouble() ?: -14.0
        absolute.toDouble() - target
    }.onFailure { android.util.Log.w("ZeynSound", "loudness unavailable: $it") }.getOrNull()
        .also { android.util.Log.i("ZeynSound", "track loudness: $it dB") }

    /** Tracks of a YouTube / YT Music playlist (for home page lists). */
    fun playlist(url: String): Pair<String, List<Song>> {
        val songs = Cache.get("pl:$url", 6 * Cache.HOUR, Cache.encSongs, Cache.decSongs) {
            init()
            val info = PlaylistInfo.getInfo(yt, url)
            info.relatedItems.mapNotNull { it.toSong()?.tidy() }
        }
        return "" to songs
    }

    /** Reads a playlist page by page (for the infinite feed). A null page means the first page. */
    fun playlistPage(url: String, page: org.schabi.newpipe.extractor.Page?): Pair<List<Song>, org.schabi.newpipe.extractor.Page?> {
        init()
        return if (page == null) {
            Cache.get("plp:$url", 6 * Cache.HOUR, ::encPage, ::decPage) {
                val info = PlaylistInfo.getInfo(yt, url)
                info.relatedItems.mapNotNull { it.toSong()?.tidy() } to info.nextPage
            }
        } else {
            val more = PlaylistInfo.getMoreItems(yt, url, page)
            more.items.mapNotNull { it.toSong()?.tidy() } to more.nextPage
        }
    }

    private fun encPage(v: Pair<List<Song>, org.schabi.newpipe.extractor.Page?>): String {
        val o = org.json.JSONObject().put("songs", Cache.encSongs(v.first))
        v.second?.let { p ->
            o.put("url", p.url ?: "").put("id", p.id ?: "")
                .put("ids", org.json.JSONArray(p.ids ?: emptyList<String>()))
                .put("body", p.body?.let { android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP) } ?: "")
        }
        return o.toString()
    }

    private fun decPage(s: String): Pair<List<Song>, org.schabi.newpipe.extractor.Page?> {
        val o = org.json.JSONObject(s)
        val songs = Cache.decSongs(o.getString("songs"))
        val page = if (!o.has("url")) null else {
            val ids = o.getJSONArray("ids").let { a -> (0 until a.length()).map { a.getString(it) } }
            val body = o.optString("body").takeIf { it.isNotEmpty() }?.let { android.util.Base64.decode(it, android.util.Base64.NO_WRAP) }
            org.schabi.newpipe.extractor.Page(o.optString("url").ifEmpty { null }, o.optString("id").ifEmpty { null }, ids.ifEmpty { null }, null, body)
        }
        return songs to page
    }

    /** Playlist search (for home page genres). */
    fun searchPlaylists(query: String): List<Collection> =
        Cache.get("plsearch:" + query.trim().lowercase(), Cache.DAY, Cache.encColls, Cache.decColls) { searchPlaylistsNet(query) }

    private fun searchPlaylistsNet(query: String): List<Collection> {
        init()
        val ex = yt.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS), "")
        ex.fetchPage()
        return ex.initialPage.items.mapNotNull { it as? PlaylistInfoItem }.map {
            Collection(it.url, it.name, it.uploaderName.orEmpty(), bestThumb(it.thumbnails), it.url)
        }
    }

    private fun StreamInfoItem.toSong(): Song? {
        val id = idFromUrl(url) ?: return null
        return Song(id, name, uploaderName.orEmpty().cleanArtist(), duration, bestThumb(thumbnails))
    }

    private fun InfoItem.toSong(): Song? = (this as? StreamInfoItem)?.toSong()

    /** Playlist videos: "Artist - Song (Official Video)" -> separate, clean artist/title (not the channel name). */
    fun Song.tidy(): Song {
        val t = Lyrics.cleanTitle(title).replace(Regex("""\s*[(\[][^)\]]*(lyrics?|letra|sözleri|official|video|audio|mv|m/v|visualizer)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s*\|.*$"""), "").trim()
        val parts = t.split(Regex("""\s+[-–—]\s+"""), limit = 2)
        return if (parts.size == 2 && parts[0].length in 1..60) copy(artist = parts[0].trim(), title = parts[1].trim()) else copy(title = t.ifBlank { title })
    }

    private fun String.cleanArtist() = removeSuffix(" - Topic").removeSuffix("VEVO").trim()

    /** Largest cover; for square YT Music covers, increase the size parameter. */
    fun bestThumb(images: List<Image>): String? =
        images.maxByOrNull { it.height }?.url?.replace(Regex("""=w\d+-h\d+"""), "=w544-h544")
}
