package com.zeynsoft.music.ui

import com.zeynsoft.music.data.Song

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object Library : Screen
    data object Liked : Screen
    data object Downloads : Screen
    data object History : Screen
    data class LocalPlaylist(val id: Long, val name: String) : Screen
    data class RemotePlaylist(val url: String, val title: String, val cover: String?) : Screen
    data class SongList(val title: String, val songs: List<Song>) : Screen
}
