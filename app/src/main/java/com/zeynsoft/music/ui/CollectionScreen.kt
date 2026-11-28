package com.zeynsoft.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.R
import com.zeynsoft.music.data.Discover
import com.zeynsoft.music.data.Library
import com.zeynsoft.music.data.Song
import com.zeynsoft.music.data.YouTubeSource
import com.zeynsoft.music.player.ListPlayback
import com.zeynsoft.music.player.PlayerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** List page (liked, downloaded, history, local/remote playlist): Spotify-style header + large play button. */
@Composable
fun CollectionScreen(screen: Screen, onBack: () -> Unit) {
    val flow = androidx.compose.runtime.remember(screen) { when (screen) {
        Screen.Liked -> Library.liked
        Screen.Downloads -> Library.downloaded
        Screen.History -> Library.history(200)
        is Screen.LocalPlaylist -> Library.playlistSongs(screen.id)
        is Screen.SongList -> flowOf(screen.songs)
        else -> null
    } }
    val local = flow?.collectAsState(null)?.value
    val remote by produceState<Pair<String, List<Song>>?>(null, screen) {
        if (screen is Screen.RemotePlaylist) value = withContext(Dispatchers.IO) {
            runCatching { YouTubeSource.playlist(screen.url) }.getOrNull()?.let { (n, s) -> n to Discover.filterSongs(s) }
        }
    }
    val title = when (screen) {
        Screen.Liked -> stringResource(R.string.liked_songs)
        Screen.Downloads -> stringResource(R.string.downloads)
        Screen.History -> stringResource(R.string.history)
        is Screen.LocalPlaylist -> screen.name
        is Screen.RemotePlaylist -> screen.title
        is Screen.SongList -> screen.title
        else -> ""
    }
    val songs = local ?: remote?.second
    val cover = (screen as? Screen.RemotePlaylist)?.cover ?: songs?.firstOrNull()?.thumbnail
    val tint = rememberArtColor(cover, Color(0xFF404040))
    // The big button follows the player live: pause while this list's queue is playing, resume when paused,
    // otherwise start this list from the top.
    val player by PlayerConnection.state.collectAsState()
    val fromList = androidx.compose.runtime.remember(player.queue, songs) {
        songs != null && ListPlayback.isFromList(player.queue.map { it.id }, songs.map { it.id })
    }
    val showPause = ListPlayback.showPause(fromList, player.playWhenReady, player.ended)
    val onBigButton = {
        when (ListPlayback.action(fromList, player.playWhenReady, player.ended)) {
            ListPlayback.Action.PAUSE -> { PlayerConnection.pause(); Unit }
            ListPlayback.Action.RESUME -> PlayerConnection.resume()
            ListPlayback.Action.PLAY_LIST -> { songs?.takeIf { it.isNotEmpty() }?.let { PlayerConnection.play(it) }; Unit }
        }
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(tint, Palette.Bg))).padding(bottom = 8.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), tint = Color.White) }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Artwork(cover, 220.dp) }
                Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp))
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(songs?.let { stringResource(R.string.songs_count, it.size) } ?: "", color = Palette.TextDim, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (screen is Screen.LocalPlaylist) IconButton(onClick = { Library.deletePlaylist(screen.id); onBack() }) {
                        Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = Palette.TextDim)
                    }
                    IconButton(onClick = { songs?.takeIf { it.isNotEmpty() }?.let { PlayerConnection.play(it.shuffled()) } }) {
                        Icon(Icons.Filled.Shuffle, stringResource(R.string.shuffle_play), tint = Palette.TextDim)
                    }
                    Spacer(Modifier.size(8.dp))
                    Box(Modifier.size(56.dp).clip(CircleShape).background(Palette.Accent).clickable(onClick = onBigButton),
                        contentAlignment = Alignment.Center) {
                        Icon(if (showPause) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            stringResource(if (showPause) R.string.pause else R.string.play), tint = Color.Black, modifier = Modifier.size(32.dp))
                    }
                }
            }
        }
        if (songs == null) item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Accent) } }
        else items(songs, key = { it.id }) { s ->
            SongRow(s, onClick = { PlayerConnection.play(songs, songs.indexOf(s)) },
                extraMenu = if (screen is Screen.LocalPlaylist) listOf(R.string.delete to { Library.removeFromPlaylist(screen.id, s) }) else emptyList())
        }
    }
}
