package com.zeynsoft.music.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Dark palette close to Spotify's; the accent green can be changed in one place. */
object Palette {
    val Bg = Color(0xFF121212)
    val Surface = Color(0xFF181818)
    val SurfaceHigh = Color(0xFF282828)
    val Accent = Color(0xFF1FD565)
    val AccentSoft = Color(0xFF7FE8A6)
    val Text = Color(0xFFFFFFFF)
    val TextDim = Color(0xFFB3B3B3)
}

@Composable
fun ZeynTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent, onPrimary = Color.Black,
            secondary = Palette.AccentSoft,
            background = Palette.Bg, onBackground = Palette.Text,
            surface = Palette.Surface, onSurface = Palette.Text,
            surfaceVariant = Palette.SurfaceHigh, onSurfaceVariant = Palette.TextDim,
        ),
        content = content,
    )
}
