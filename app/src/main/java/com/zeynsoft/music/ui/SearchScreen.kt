package com.zeynsoft.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.MainActivity
import com.zeynsoft.music.R
import com.zeynsoft.music.data.Discover
import com.zeynsoft.music.data.Library
import com.zeynsoft.music.data.Song
import com.zeynsoft.music.data.YouTubeSource
import com.zeynsoft.music.player.PlayerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val tileColors = listOf(0xFFE13300, 0xFF1E3264, 0xFF8D67AB, 0xFF27856A, 0xFFE8115B, 0xFF148A08,
    0xFFBC5900, 0xFF509BF5, 0xFF777777, 0xFFAF2896, 0xFF0D73EC, 0xFFDC148C).map { Color(it) }

@Composable
fun SearchScreen(open: (Screen) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var submitted by rememberSaveable { mutableStateOf<String?>(null) }
    var results by mutableStateOfSaveable<List<Song>?>(null)
    var loading by mutableStateOfSaveable(false)
    var error by mutableStateOfSaveable(false)
    var suggestions by mutableStateOfSaveable(emptyList<String>())
    val history by Library.searches.collectAsState(emptyList())
    val focus = LocalFocusManager.current
    val keyboardCtl = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val view = androidx.compose.ui.platform.LocalView.current
    // Reliably hide the keyboard: Compose controller + InputMethodManager directly (one alone is not enough on some keyboards).
    val keyboard = androidx.compose.runtime.remember(view, keyboardCtl) {
        object {
            fun hide() {
                keyboardCtl?.hide()
                view.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                    ?.hideSoftInputFromWindow(view.windowToken, 0)
            }
        }
    }
    val scope = rememberCoroutineScope()

    fun submit(q: String) {
        if (q.isBlank()) return
        query = q; submitted = q; keyboard.hide(); focus.clearFocus(force = true); Library.addSearch(q)
        loading = true; error = false; results = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { YouTubeSource.searchSongs(q) } }
            results = r.getOrNull(); error = r.isFailure; loading = false
        }
    }
    val incoming by MainActivity.pendingSearch.collectAsState()
    LaunchedEffect(incoming) { incoming?.let { submit(it); MainActivity.pendingSearch.value = null } }
    LaunchedEffect(query) {
        if (query.isBlank() || query == submitted) { suggestions = emptyList(); return@LaunchedEffect }
        delay(250)
        suggestions = withContext(Dispatchers.IO) { YouTubeSource.suggestions(query) }.filterNot(Discover::isRegional).take(8)
    }

    // Title and search box are pinned on top (not in the list), so focus/keyboard do not come back when the list refreshes.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // Hide the keyboard when the list is scrolled.
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) { keyboard.hide(); focus.clearFocus(force = true) } }
    // Clear focus when leaving the screen (so the keyboard does not pop up when returning to the tab).
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { focus.clearFocus(force = true) } }
    androidx.compose.foundation.layout.Column {
        Text(stringResource(R.string.tab_search), color = Palette.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
            Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, null, tint = Color.Black)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(stringResource(R.string.search_hint), color = Color(0xFF555555), fontSize = 15.sp)
                    BasicTextField(query, { query = it; if (it != submitted) submitted = null }, singleLine = true,
                        textStyle = TextStyle(color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(Color.Black),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                        modifier = Modifier.fillMaxWidth())
                }
                if (query.isNotEmpty()) IconButton(onClick = { query = ""; submitted = null; results = null }) { Icon(Icons.Filled.Close, stringResource(R.string.clear), tint = Color.Black) }
            }
    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        when {
            submitted == null && suggestions.isNotEmpty() -> items(suggestions) { s ->
                Row(Modifier.fillMaxWidth().clickable { submit(s) }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Search, null, tint = Palette.TextDim); Spacer(Modifier.width(16.dp))
                    Text(s, color = Palette.Text, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.NorthWest, null, tint = Palette.TextDim, modifier = Modifier.clickable { query = s })
                }
            }
            submitted == null -> {
                if (history.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle(stringResource(R.string.recent_searches), Modifier.weight(1f))
                            TextButton(onClick = { Library.clearSearches() }) { Text(stringResource(R.string.clear), color = Palette.TextDim) }
                        }
                    }
                    items(history.take(6)) { h ->
                        Row(Modifier.fillMaxWidth().clickable { submit(h) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.History, null, tint = Palette.TextDim); Spacer(Modifier.width(16.dp)); Text(h, color = Palette.Text)
                        }
                    }
                }
                item { SectionTitle(stringResource(R.string.browse_all)) }
                items(Discover.genres.chunked(2)) { row ->
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { g ->
                            val color = tileColors[Discover.genres.indexOf(g) % tileColors.size]
                            Box(Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(6.dp)).background(color).clickable {
                                scope.launch {
                                    val c = withContext(Dispatchers.IO) { Discover.firstPlaylist(g) }
                                    if (c != null) open(Screen.RemotePlaylist(c.url, c.title, c.thumbnail))
                                }
                            }.padding(12.dp)) {
                                Text(g, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            loading -> item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Accent) } }
            error -> item {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { submit(submitted!!) }) { Text(stringResource(R.string.error_network) + " " + stringResource(R.string.retry), color = Palette.Text) }
                }
            }
            results.isNullOrEmpty() -> item { Text(stringResource(R.string.no_results, submitted.orEmpty()), color = Palette.TextDim, modifier = Modifier.padding(16.dp)) }
            else -> {
                item { SectionTitle(stringResource(R.string.songs)) }
                val list = results!!
                items(list, key = { it.id }) { s -> SongRow(s, onClick = { PlayerConnection.play(list, list.indexOf(s)) }) }
            }
        }
    }
    }
}

@Composable
private fun <T> mutableStateOfSaveable(initial: T) = androidx.compose.runtime.remember { mutableStateOf(initial) }
