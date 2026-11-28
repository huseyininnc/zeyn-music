package com.zeynsoft.music.data

/** Track model used throughout the app (source independent). */
data class Song(
    val id: String,          // YouTube video id
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnail: String?,
) {
    val url get() = "https://www.youtube.com/watch?v=$id"
}

data class Collection(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnail: String?,
    val url: String,
)

fun idFromUrl(url: String): String? =
    Regex("""(?:v=|youtu\.be/|/shorts/)([A-Za-z0-9_-]{11})""").find(url)?.groupValues?.get(1)
