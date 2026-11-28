package com.zeynsoft.music

import android.app.SearchManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.zeynsoft.music.data.YouTubeSource
import com.zeynsoft.music.player.PlayerConnection
import com.zeynsoft.music.ui.ZeynApp
import com.zeynsoft.music.ui.ZeynTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PlayerConnection.connect(applicationContext)
        if (Build.VERSION.SDK_INT >= 33) registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
            .launch(android.Manifest.permission.POST_NOTIFICATIONS)
        setContent { ZeynTheme { ZeynApp() } }
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** "Play X" (MEDIA_PLAY_FROM_SEARCH) plays the first song; SEARCH opens the search screen. */
    private fun handle(i: Intent?) {
        if (i?.action == "com.zeynsoft.music.COMMAND") {
            val bg = i.getBooleanExtra("bg", false)
            lifecycleScope.launch {
                val out = runCatching { com.zeynsoft.music.api.ControlApi.handle(applicationContext, i) }.getOrElse { org.json.JSONObject().put("ok", false).put("error", it.message) }
                android.util.Log.i("ZeynMusic", "command: $out".take(300))
                if (bg) moveTaskToBack(true)
            }
            return
        }
        val query = i?.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() } ?: return
        when (i.action) {
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> lifecycleScope.launch {
                val songs = withContext(Dispatchers.IO) { runCatching { YouTubeSource.searchSongs(query) }.onFailure { android.util.Log.e("ZeynMusic", "search error: $it | ${it.cause} | ${it.cause?.cause}") }.getOrDefault(emptyList()) }
                android.util.Log.i("ZeynMusic", "play '$query': ${songs.size} results, connected=${PlayerConnection.ready}")
                if (songs.isNotEmpty()) {
                    // Wait until the connection is ready (cold start).
                    var tries = 0
                    while (!PlayerConnection.ready && tries++ < 50) kotlinx.coroutines.delay(100)
                    PlayerConnection.play(songs.take(1))
                }
                pendingSearch.value = query
            }
            Intent.ACTION_SEARCH -> pendingSearch.value = query
        }
    }

    companion object {
        /** Query passed to the search screen from outside. */
        val pendingSearch = MutableStateFlow<String?>(null)
    }
}
