package com.zeynsoft.music.player

import android.net.Uri
import androidx.core.os.bundleOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.zeynsoft.music.data.Song

@androidx.annotation.OptIn(UnstableApi::class)
fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id)
    .setUri(StreamResolver.uriFor(id))
    .setCustomCacheKey(id)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title).setArtist(artist)
            .setArtworkUri(thumbnail?.let(Uri::parse))
            .setIsPlayable(true).setIsBrowsable(false)
            .setExtras(bundleOf("dur" to durationSec))
            .build()
    ).build()

fun MediaItem.toSong(): Song = Song(
    id = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    durationSec = mediaMetadata.extras?.getLong("dur") ?: 0L,
    thumbnail = mediaMetadata.artworkUri?.toString(),
)
