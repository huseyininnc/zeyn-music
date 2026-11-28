package com.zeynsoft.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.zeynsoft.music.R
import com.zeynsoft.music.player.PlayerConnection

/** Full-screen player (Spotify layout): cover color gradient, large cover, title + heart, progress, controls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayer(onClose: () -> Unit) {
    val st by PlayerConnection.state.collectAsState()
    val song = st.song ?: run { onClose(); return }
    val top by animateColorAsState(rememberArtColor(song.thumbnail), label = "full")
    var sheet by remember { mutableStateOf<String?>(null) }
    BackHandler { if (sheet != null) sheet = null else onClose() }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, Palette.Bg), endY = 1800f))
            .clickable(enabled = false) {}
            .statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.back), tint = Color.White, modifier = Modifier.size(32.dp)) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.now_playing).uppercase(), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, letterSpacing = 1.sp)
            }
            IconButton(onClick = { sheet = "sleep" }) { Icon(Icons.Filled.Bedtime, stringResource(R.string.sleep_timer), tint = Color.White) }
        }
        Spacer(Modifier.weight(0.6f))
        Artwork(song.thumbnail, 360.dp, RoundedCornerShape(8.dp), Modifier.fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.weight(0.6f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(song.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, velocity = 30.dp))
                Text(song.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp, maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, velocity = 30.dp))
            }
            LikeButton(song)
        }
        ProgressBar(st.durationMs)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { PlayerConnection.setShuffle(!st.shuffle) }) {
                Icon(Icons.Filled.Shuffle, stringResource(R.string.shuffle), tint = if (st.shuffle) Palette.Accent else Color.White)
            }
            IconButton(onClick = { PlayerConnection.previous() }, Modifier.size(56.dp)) {
                Icon(Icons.Filled.SkipPrevious, stringResource(R.string.previous), tint = Color.White, modifier = Modifier.size(40.dp))
            }
            Box(Modifier.size(68.dp).clip(CircleShape).background(Color.White).clickable(onClick = PlayerConnection::toggle), contentAlignment = Alignment.Center) {
                if (st.buffering && !st.playing) CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                else Icon(if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, stringResource(if (st.playing) R.string.pause else R.string.play),
                    tint = Color.Black, modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = { PlayerConnection.next() }, Modifier.size(56.dp)) {
                Icon(Icons.Filled.SkipNext, stringResource(R.string.next), tint = Color.White, modifier = Modifier.size(40.dp))
            }
            IconButton(onClick = PlayerConnection::cycleRepeat) {
                Icon(if (st.repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat, stringResource(R.string.repeat),
                    tint = if (st.repeat != Player.REPEAT_MODE_OFF) Palette.Accent else Color.White)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { sheet = "lyrics" }) { Icon(Icons.Filled.Lyrics, stringResource(R.string.lyrics), tint = Color.White) }
            IconButton(onClick = { sheet = "queue" }) { Icon(Icons.AutoMirrored.Filled.QueueMusic, stringResource(R.string.queue), tint = Color.White) }
        }
        Spacer(Modifier.height(4.dp))
    }
    when (sheet) {
        "queue" -> QueueSheet { sheet = null }
        "lyrics" -> LyricsSheet(song, top) { sheet = null }
        "sleep" -> SleepTimerDialog { sheet = null }
    }
}

/** Separate position bar: only this part is redrawn twice a second. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgressBar(durationMs: Long) {
    val pos by PlayerConnection.position.collectAsState()
    // Progress: local value while dragging, seek on release.
    var dragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(0f) }
    val frac = if (dragging) dragFrac else if (durationMs > 0) pos.toFloat() / durationMs else 0f
    Slider(
        value = frac.coerceIn(0f, 1f),
        onValueChange = { dragging = true; dragFrac = it },
        onValueChangeFinished = { PlayerConnection.seek((dragFrac * durationMs).toLong()); dragging = false },
        // Thin track and small round thumb, like Spotify.
        thumb = { Box(Modifier.size(12.dp).clip(CircleShape).background(Color.White)) },
        track = { st2 ->
            val f = (st2.value - st2.valueRange.start) / (st2.valueRange.endInclusive - st2.valueRange.start)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f))) {
                Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(4.dp).background(Color.White))
            }
        },
        modifier = Modifier.padding(top = 12.dp),
    )
    Row {
        Text(fmtTime(if (dragging) (dragFrac * durationMs).toLong() else pos), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Text(fmtTime(durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
    }}
