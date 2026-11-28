package com.zeynsoft.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.R
import com.zeynsoft.music.data.Library
import com.zeynsoft.music.data.Song
import com.zeynsoft.music.player.PlayerConnection

@Composable
fun Artwork(url: String?, size: Dp, shape: Shape = RoundedCornerShape(4.dp), modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(shape).background(Palette.SurfaceHigh), contentAlignment = Alignment.Center) {
        if (url == null) Icon(Icons.Filled.MusicNote, null, tint = Palette.TextDim)
        else {
            // Lightweight AsyncImage (no subcompose) + decoding downscaled to the display size.
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }
            val req = androidx.compose.runtime.remember(url, px) {
                coil.request.ImageRequest.Builder(ctx).data(url).size(px).crossfade(120).build()
            }
            coil.compose.AsyncImage(model = req, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}

@Composable
fun LikeButton(song: Song, modifier: Modifier = Modifier) {
    val liked by Library.likedIds.collectAsState()
    val on = song.id in liked
    IconButton(onClick = { Library.toggleLike(song) }, modifier = modifier) {
        Icon(if (on) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            stringResource(if (on) R.string.unlike else R.string.like),
            tint = if (on) Palette.Accent else Palette.TextDim)
    }
}

/** Spotify-style song row: cover, title, artist, ⋮ menu. The playing song's title is highlighted. */
@Composable
fun SongRow(song: Song, onClick: () -> Unit, modifier: Modifier = Modifier, extraMenu: List<Pair<Int, () -> Unit>> = emptyList()) {
    val currentId by PlayerConnection.currentId.collectAsState()
    val current = currentId == song.id
    var menu by remember { mutableStateOf(false) }
    var addTo by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.thumbnail, 52.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = if (current) Palette.Accent else Palette.Text, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.by_artist, song.artist), color = Palette.TextDim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more), tint = Palette.TextDim) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val liked by Library.likedIds.collectAsState()
                DropdownMenuItem(text = { Text(stringResource(if (song.id in liked) R.string.unlike else R.string.like)) }, onClick = { Library.toggleLike(song); menu = false })
                DropdownMenuItem(text = { Text(stringResource(R.string.play_next)) }, onClick = { PlayerConnection.playNext(song); menu = false })
                DropdownMenuItem(text = { Text(stringResource(R.string.add_to_queue)) }, onClick = { PlayerConnection.enqueue(song); menu = false })
                DropdownMenuItem(text = { Text(stringResource(R.string.add_to_playlist)) }, onClick = { addTo = true; menu = false })
                val downloaded by Library.downloadedIds.collectAsState()
                DropdownMenuItem(text = { Text(stringResource(if (song.id in downloaded) R.string.remove_download else R.string.download)) },
                    onClick = { Library.toggleDownload(song); menu = false })
                extraMenu.forEach { (label, action) -> DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { action(); menu = false }) }
            }
        }
    }
    if (addTo) AddToPlaylistDialog(song) { addTo = false }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp))
}

fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}
