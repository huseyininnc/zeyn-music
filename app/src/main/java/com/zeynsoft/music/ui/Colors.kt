package com.zeynsoft.music.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette as AndroidPalette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import android.graphics.drawable.BitmapDrawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Dominant color from the cover, darkened (for a Spotify-like background gradient). */
@Composable
fun rememberArtColor(url: String?, fallback: Color = Color(0xFF3A3A3A)): Color {
    val ctx = LocalContext.current
    var color by remember(url) { mutableStateOf(fallback) }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        val bmp = runCatching {
            val r = ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).size(96).allowHardware(false).build())
            ((r as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
        }.getOrNull() ?: return@LaunchedEffect
        val sw = withContext(Dispatchers.Default) {
            val p = AndroidPalette.from(bmp).generate()
            p.vibrantSwatch ?: p.dominantSwatch ?: p.mutedSwatch
        } ?: return@LaunchedEffect
        color = lerp(Color(sw.rgb), Color.Black, 0.35f)
    }
    return color
}
