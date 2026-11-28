package com.zeynsoft.music.ui

import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Casino
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.R
import com.zeynsoft.music.data.Collection
import com.zeynsoft.music.data.Discover
import com.zeynsoft.music.data.Library
import com.zeynsoft.music.data.Song
import com.zeynsoft.music.data.YouTubeSource
import com.zeynsoft.music.player.PlayerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import java.util.Calendar

/** Keeps the infinite feed state when switching tabs. */
private object Feed {
    val songs = androidx.compose.runtime.mutableStateListOf<Song>()
    var loading by androidx.compose.runtime.mutableStateOf(false)
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)

    fun loadMore() {
        if (loading || com.zeynsoft.music.data.Trending.exhausted) return
        loading = true
        scope.launch {
            try { songs.addAll(withContext(Dispatchers.IO) { com.zeynsoft.music.data.Trending.next(20) }) }
            finally { loading = false }
        }
    }
}

@Composable
fun HomeScreen(open: (Screen) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var randomBusy by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    // Load the next page when 6 items are left.
    val nearEnd by androidx.compose.runtime.remember {
        androidx.compose.runtime.derivedStateOf {
            val info = list.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 6
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { com.zeynsoft.music.data.Trending.warmUp() } } }
    // Loading runs independently of scrolling (in app scope); scrolling does not cancel it.
    androidx.compose.runtime.LaunchedEffect(nearEnd, Feed.songs.size) { if (nearEnd || Feed.songs.isEmpty()) Feed.loadMore() }
    val recent by Library.history(8).collectAsState(emptyList())
    // Show cached data instantly, then refresh in the background.
    val charts by produceState(androidx.compose.runtime.remember { Discover.peekAll(Discover.charts) }) { value = loadAll(Discover.charts) }
    val genres by produceState(androidx.compose.runtime.remember { Discover.peekAll(Discover.genres) }) { value = loadAll(Discover.genres) }
    // For you: songs similar to your most played (regional filter applied).
    val forYou by produceState(androidx.compose.runtime.remember { com.zeynsoft.music.data.Cache.peek("foryou3", com.zeynsoft.music.data.Cache.decSongs) ?: emptyList() }, recent.isNotEmpty()) {
        if (recent.isEmpty()) return@produceState
        val fresh = com.zeynsoft.music.data.Cache.peek("foryou3-at") { it.toLong() }?.let { System.currentTimeMillis() - it < 3 * com.zeynsoft.music.data.Cache.HOUR } ?: false
        if (fresh && value.isNotEmpty()) return@produceState
        value = withContext(Dispatchers.IO) {
            val seeds = Library.topPlayed(8).filterNot(Discover::isTurkish).take(3)
            seeds.flatMap { s -> runCatching { YouTubeSource.resolve(s.id).related }.getOrDefault(emptyList()).take(8).map { with(YouTubeSource) { it.tidy() } } }
                .let(Discover::forHome).distinctBy { it.id }.filter { r -> seeds.none { it.id == r.id } }.shuffled().take(16)
                .also { if (it.isNotEmpty()) { com.zeynsoft.music.data.Cache.put("foryou3", it, com.zeynsoft.music.data.Cache.encSongs); com.zeynsoft.music.data.Cache.put("foryou3-at", System.currentTimeMillis().toString()) { s -> s } } }
                .ifEmpty { value }
        }
    }

    LazyColumn(state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                Text(stringResource(when (h) { in 5..11 -> R.string.good_morning; in 12..17 -> R.string.good_afternoon; else -> R.string.good_evening }),
                    color = Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                // Random: worldwide hits, different from earlier ones on every tap.
                Row(Modifier.clip(RoundedCornerShape(50)).background(Palette.Accent).clickable(enabled = !randomBusy) {
                    randomBusy = true
                    scope.launch {
                        val pick = withContext(Dispatchers.IO) { com.zeynsoft.music.data.Trending.random(ctx) }
                        if (pick.isNotEmpty()) PlayerConnection.play(pick)
                        randomBusy = false
                    }
                }.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (randomBusy) androidx.compose.material3.CircularProgressIndicator(color = androidx.compose.ui.graphics.Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    else androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Casino, null, tint = androidx.compose.ui.graphics.Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.random), color = androidx.compose.ui.graphics.Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        // Spotify-like 2-column short cards: recently played.
        if (recent.isNotEmpty()) item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recent.take(6).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { s -> QuickTile(s, Modifier.weight(1f)) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (forYou.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.made_for_you)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(forYou, key = { it.id }) { s ->
                        Card(s.thumbnail, s.title, s.artist) { PlayerConnection.play(forYou, forYou.indexOf(s)) }
                    }
                }
            }
        }
        item { SectionTitle(stringResource(R.string.charts)) }
        item { Shelf(charts, open) }
        item { SectionTitle(stringResource(R.string.moods_genres)) }
        item { Shelf(genres, open) }
        if (recent.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.recently_played)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recent, key = { it.id }) { s -> Card(s.thumbnail, s.title, s.artist) { PlayerConnection.play(recent, recent.indexOf(s)) } }
                }
            }
        }
        // World trending: never ends as you scroll.
        item { SectionTitle(stringResource(R.string.trending_now)) }
        items(Feed.songs.size, key = { "feed-" + Feed.songs[it].id }) { i ->
            val s = Feed.songs[i]
            SongRow(s, onClick = { PlayerConnection.play(Feed.songs.toList(), i) })
        }
        if (Feed.loading) item {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(color = Palette.Accent)
            }
        }
    }
}

private suspend fun loadAll(queries: List<String>): List<Collection> = withContext(Dispatchers.IO) {
    coroutineScope { queries.map { q -> async { Discover.firstPlaylist(q) } }.awaitAll().filterNotNull().distinctBy { it.url } }
}

@Composable
private fun Shelf(items: List<Collection>, open: (Screen) -> Unit) {
    if (items.isEmpty()) { Spacer(Modifier.height(170.dp)); return }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(items, key = { it.url }) { c -> Card(c.thumbnail, c.title, c.subtitle) { open(Screen.RemotePlaylist(c.url, c.title, c.thumbnail)) } }
    }
}

@Composable
fun Card(image: String?, title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.width(150.dp).clickable(onClick = onClick)) {
        Artwork(image, 150.dp)
        // Always two lines tall so cards in a row line up and the row never changes height while scrolling.
        Text(title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(subtitle, color = Palette.TextDim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickTile(s: Song, modifier: Modifier) {
    Row(modifier.height(56.dp).clip(RoundedCornerShape(4.dp)).background(Palette.SurfaceHigh).clickable { PlayerConnection.play(s) },
        verticalAlignment = Alignment.CenterVertically) {
        Artwork(s.thumbnail, 56.dp, RoundedCornerShape(0.dp))
        Text(s.title, color = Palette.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp).fillMaxWidth())
    }
}
