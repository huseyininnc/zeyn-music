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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.R
import com.zeynsoft.music.data.Library

@Composable
fun LibraryScreen(open: (Screen) -> Unit) {
    val liked by Library.likedIds.collectAsState()
    val downloads by Library.downloadedIds.collectAsState()
    val lists by Library.playlists.collectAsState(emptyList())
    var creating by remember { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.tab_library), color = Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                IconButton(onClick = { creating = true }) { Icon(Icons.Filled.Add, stringResource(R.string.new_playlist), tint = Palette.Text) }
            }
        }
        item { LibRow(Icons.Filled.Favorite, Brush.linearGradient(listOf(Color(0xFF450AF5), Color(0xFFC4EFD9))), stringResource(R.string.liked_songs),
            stringResource(R.string.songs_count, liked.size)) { open(Screen.Liked) } }
        item { LibRow(Icons.Filled.Download, Brush.linearGradient(listOf(Color(0xFF0D5C3A), Palette.Accent)), stringResource(R.string.downloads),
            stringResource(R.string.songs_count, downloads.size)) { open(Screen.Downloads) } }
        item { LibRow(Icons.Filled.History, Brush.linearGradient(listOf(Color(0xFF2D46B9), Color(0xFF7B9BFF))), stringResource(R.string.history), "") { open(Screen.History) } }
        items(lists, key = { it.id }) { p ->
            Row(Modifier.fillMaxWidth().clickable { open(Screen.LocalPlaylist(p.id, p.name)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Artwork(p.cover, 64.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(p.name, color = Palette.Text, fontSize = 16.sp)
                    Text(stringResource(R.string.playlist) + " • " + stringResource(R.string.songs_count, p.count), color = Palette.TextDim, fontSize = 13.sp)
                }
            }
        }
        if (liked.isEmpty() && lists.isEmpty()) item { Text(stringResource(R.string.empty_library), color = Palette.TextDim, modifier = Modifier.padding(16.dp)) }
    }
    if (creating) NewPlaylistDialog { creating = false }
}

@Composable
private fun LibRow(icon: ImageVector, brush: Brush, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(4.dp)).background(brush), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = Palette.Text, fontSize = 16.sp)
            if (subtitle.isNotEmpty()) Text(subtitle, color = Palette.TextDim, fontSize = 13.sp)
        }
    }
}
