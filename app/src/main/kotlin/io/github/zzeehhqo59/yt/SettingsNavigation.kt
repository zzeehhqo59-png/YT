package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Restore older saved routes into their new, flat category. Unknown routes return to settings root. */
internal fun normalizedSettingsPage(page: String?): String? = when (page) {
    "general", "language", "content" -> "general"
    "playback", "quality", "gestures" -> "playback"
    "shorts_settings" -> "shorts_settings"
    "captions", "caption_style" -> "captions"
    "recommendations", "privacy" -> "recommendations"
    "downloads" -> "downloads"
    "data", "storage" -> "data"
    "diagnostics" -> "diagnostics"
    else -> null
}

@Composable
internal fun SettingsSubheading(title: String) {
    HorizontalDivider(Modifier.padding(top = 6.dp))
    Text(title, style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary)
}
