package com.omnigallery.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF4CC9A0),
    onPrimary = Color(0xFF00382A),
    background = Color(0xFF0E1113),
    surface = Color(0xFF171C1F),
    onBackground = Color(0xFFE6ECEA),
    onSurface = Color(0xFFE6ECEA),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0B6E4F),
    onPrimary = Color.White,
    background = Color(0xFFF7FAF8),
    surface = Color.White,
    onBackground = Color(0xFF14201B),
    onSurface = Color(0xFF14201B),
)

@Composable
fun OmniGalleryTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, content = content)
}
