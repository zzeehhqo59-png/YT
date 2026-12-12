package io.github.zzeehhqo59.yt.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFFC90028),
    background = Color.White,
    surface = Color.White,
    onBackground = Color(0xFF0F0F0F),
    onSurface = Color(0xFF0F0F0F),
    surfaceVariant = Color(0xFFF1F1F1),
    onSurfaceVariant = Color(0xFF515151),
    outlineVariant = Color(0xFFE5E5E5)
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFF657A),
    background = Color(0xFF0F0F0F),
    surface = Color(0xFF0F0F0F),
    onBackground = Color(0xFFF5F5F5),
    onSurface = Color(0xFFF5F5F5),
    surfaceVariant = Color(0xFF272727),
    onSurfaceVariant = Color(0xFFAAAAAA),
    outlineVariant = Color(0xFF323232)
)

@Composable
fun YtTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
