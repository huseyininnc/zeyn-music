package com.zeynsoft.music.player

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import com.zeynsoft.music.data.Song
import com.zeynsoft.music.data.YouTubeSource
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * MediaItem URIs have the form "zm://<videoId>". They are resolved to the real stream URL at play time;
 * YouTube URLs expire within hours, so they are re-resolved after 4 hours. A downloaded file is played if present.
 */
@UnstableApi
object StreamResolver : ResolvingDataSource.Resolver {
    const val SCHEME = "zm"
    private const val TTL_MS = 4 * 60 * 60 * 1000L

    private data class Entry(val url: String, val at: Long)
    private val urls = ConcurrentHashMap<String, Entry>()
    /** Track loudness above the -14 LUFS target (dB) from recent resolutions, and a hook for the player. */
    val loudness = ConcurrentHashMap<String, Double>()
    @Volatile var onResolved: (String) -> Unit = {}

    /** Related tracks from recent resolutions (for autoplay). */
    val related = ConcurrentHashMap<String, List<Song>>()

    /** Returns the location of a downloaded file (wired to DownloadStore). */
    @Volatile var localFile: (String) -> File? = { null }

    fun uriFor(id: String): Uri = Uri.parse("$SCHEME://$id")

    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        if (dataSpec.uri.scheme != SCHEME) return dataSpec
        val id = dataSpec.uri.host ?: return dataSpec
        localFile(id)?.takeIf { it.exists() }?.let {
            android.util.Log.i("ZeynMusic", "playing from local file: $id")
            return dataSpec.buildUpon().setUri(Uri.fromFile(it)).build()
        }
        val url = urlFor(id)
        return dataSpec.buildUpon().setUri(Uri.parse(url)).setKey(id).build()
    }

    fun urlFor(id: String): String {
        val now = System.currentTimeMillis()
        urls[id]?.takeIf { now - it.at < TTL_MS }?.let { return it.url }
        val r = YouTubeSource.resolve(id, force = forced.remove(id))
        urls[id] = Entry(r.url, now)
        related[id] = r.related
        r.loudnessDb?.let { loudness[id] = it }
        onResolved(id)
        return r.url
    }

    private val forced = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    /** URL rejected (403 etc.): remove it from memory and disk so the next resolution hits the network. */
    fun invalidate(id: String) { urls.remove(id); forced.add(id) }
}
