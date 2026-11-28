package com.zeynsoft.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.R
import com.zeynsoft.music.data.Lyrics
import com.zeynsoft.music.data.Song
import com.zeynsoft.music.player.PlayerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Spotify-style lyrics screen: background in the cover color, current line in white, tap a line to seek there. */
@Composable
fun LyricsSheet(song: Song, bg: Color, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val lyrics by produceState<Lyrics.Result?>(null, song.id) { value = withContext(Dispatchers.IO) { Lyrics.fetch(song) } }
    val loadedState = androidx.compose.runtime.remember(song.id) { androidx.compose.runtime.mutableStateOf(false) }
    var loaded by loadedState
    LaunchedEffect(lyrics) { if (lyrics != null) loaded = true }
    LaunchedEffect(song.id) { kotlinx.coroutines.delay(8000); loaded = true }
    val pos by PlayerConnection.position.collectAsState()
    Box(Modifier.fillMaxSize().background(bg).clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding()) {
        Column {
            IconButton(onClick = onClose) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.back), tint = Color.White) }
            Text(song.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 24.dp))
            val l = lyrics
            when {
                l != null && l.synced.isNotEmpty() -> {
                    val cur = l.synced.indexOfLast { it.ms <= pos + 300 }.coerceAtLeast(0)
                    val list = rememberLazyListState()
                    LaunchedEffect(cur) { list.animateScrollToItem((cur - 2).coerceAtLeast(0)) }
                    LazyColumn(state = list, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) {
                        itemsIndexed(l.synced) { i, line ->
                            Text(line.text.ifBlank { "♪" }, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp,
                                color = if (i <= cur) Color.White else Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier.padding(vertical = 6.dp).clickable { PlayerConnection.seek(line.ms) })
                        }
                    }
                }
                l?.plain != null -> Text(l.plain, color = Color.White, fontSize = 20.sp, lineHeight = 30.sp,
                    modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp))
                !loaded -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.lyrics_not_found), color = Color.White) }
            }
        }
    }
}
