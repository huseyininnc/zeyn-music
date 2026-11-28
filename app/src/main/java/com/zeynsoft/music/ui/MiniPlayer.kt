package com.zeynsoft.music.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zeynsoft.music.R
import com.zeynsoft.music.player.PlayerConnection

/** Small player above the bottom tabs: tinted with the cover color, thin progress line at the bottom. */
@Composable
fun MiniPlayer(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val st by PlayerConnection.state.collectAsState()
    val song = st.song ?: return
    val bg by animateColorAsState(rememberArtColor(song.thumbnail), label = "mini")
    Box(modifier.padding(horizontal = 8.dp).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(bg).clickable(onClick = onOpen)) {
        Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(song.thumbnail, 42.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                // Long titles scroll (marquee) like Spotify instead of being cut.
                Text(song.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, velocity = 30.dp))
                Text(song.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LikeButton(song)
            IconButton(onClick = PlayerConnection::toggle) {
                Icon(if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    stringResource(if (st.playing) R.string.pause else R.string.play), tint = Color.White)
            }
        }
        MiniProgress(st.durationMs, Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp).fillMaxWidth().height(2.dp))
    }
}

/** Updates only in the draw phase when the position changes (the card is not recomposed). */
@Composable
private fun MiniProgress(durationMs: Long, modifier: Modifier) {
    val pos = PlayerConnection.position.collectAsState()
    androidx.compose.foundation.Canvas(modifier) {
        drawRect(Color.White.copy(alpha = 0.25f))
        val f = if (durationMs > 0) (pos.value.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        drawRect(Color.White, size = size.copy(width = size.width * f))
    }
}
