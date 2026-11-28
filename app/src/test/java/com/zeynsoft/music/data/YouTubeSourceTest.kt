package com.zeynsoft.music.data

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.Locale

/** Network test: runs only with ZM_NET=1 (off by default in CI). */
class YouTubeSourceTest {
    private fun net() = assumeTrue(System.getenv("ZM_NET") == "1")

    @Test fun searchAndResolve() {
        net()
        YouTubeSource.init(Locale("tr", "TR"))
        val songs = YouTubeSource.searchSongs("Tarkan")
        println("search: " + songs.take(3))
        assertTrue(songs.isNotEmpty())
        val r = YouTubeSource.resolve(songs.first().id)
        println("stream: ${r.mime} ${r.bitrate} ${r.url.take(80)}… related=${r.related.size}")
        assertTrue(r.url.startsWith("https://"))
    }

    @Test fun suggestions() {
        net()
        println("suggestions: " + YouTubeSource.suggestions("tark"))
    }

    @Test fun idParse() {
        assertTrue(idFromUrl("https://music.youtube.com/watch?v=abcdefghijk&list=x") == "abcdefghijk")
    }
}
