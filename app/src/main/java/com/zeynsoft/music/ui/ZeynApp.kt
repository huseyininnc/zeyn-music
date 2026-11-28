package com.zeynsoft.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.MainActivity
import com.zeynsoft.music.R

/** App shell: a back stack per tab, mini player + tabs at the bottom, full player on top. */
@Composable
fun ZeynApp() {
    var tab by remember { mutableStateOf<Screen>(Screen.Home) }
    val stacks = remember { mapOf<Screen, MutableList<Screen>>(Screen.Home to mutableStateListOf(), Screen.Search to mutableStateListOf(), Screen.Library to mutableStateListOf()) }
    var full by remember { mutableStateOf(false) }
    val stack = stacks.getValue(tab)
    val open: (Screen) -> Unit = { stack.add(it) }
    val incoming by MainActivity.pendingSearch.collectAsState()
    LaunchedEffect(incoming) { if (incoming != null) { tab = Screen.Search; stacks.getValue(Screen.Search).clear() } }

    BackHandler(enabled = !full && (stack.isNotEmpty() || tab != Screen.Home)) {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) else tab = Screen.Home
    }

    Box(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
                when (val s = stack.lastOrNull() ?: tab) {
                    Screen.Home -> HomeScreen(open)
                    Screen.Search -> SearchScreen(open)
                    Screen.Library -> LibraryScreen(open)
                    Screen.Liked, Screen.Downloads, Screen.History, is Screen.LocalPlaylist, is Screen.RemotePlaylist, is Screen.SongList ->
                        CollectionScreen(s) { stack.removeAt(stack.lastIndex) }
                }
            }
            // Mini player and tabs on a background that darkens toward the bottom, like Spotify.
            Column(Modifier.background(Brush.verticalGradient(listOf(Color.Transparent, Palette.Bg.copy(alpha = 0.96f), Palette.Bg)))) {
                MiniPlayer(onOpen = { full = true })
                NavigationBar(containerColor = Color.Transparent, modifier = Modifier.navigationBarsPadding(), windowInsets = androidx.compose.foundation.layout.WindowInsets(0)) {
                    listOf(
                        Triple(Screen.Home, R.string.tab_home, Icons.Filled.Home to Icons.Outlined.Home),
                        Triple(Screen.Search, R.string.tab_search, Icons.Filled.Search to Icons.Outlined.Search),
                        Triple(Screen.Library, R.string.tab_library, Icons.Filled.LibraryMusic to Icons.Filled.LibraryMusic),
                    ).forEach { (screen, label, icons) ->
                        val sel = tab == screen
                        NavigationBarItem(
                            selected = sel,
                            onClick = { if (sel) stacks.getValue(screen).clear() else tab = screen },
                            icon = { Icon(if (sel) icons.first else icons.second, null) },
                            label = { Text(stringResource(label), fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White, selectedTextColor = Color.White,
                                unselectedIconColor = Palette.TextDim, unselectedTextColor = Palette.TextDim, indicatorColor = Color.Transparent),
                        )
                    }
                }
            }
        }
        AnimatedVisibility(full, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            FullPlayer(onClose = { full = false })
        }
    }
}

