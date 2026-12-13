package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.settings.CaptionAppearance

@Composable
internal fun CaptionStyleControls(value: CaptionAppearance, select: (CaptionAppearance) -> Unit) {
    Text(stringResource(R.string.caption_style_size), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(75, 100, 125, 150).forEach { size ->
            FilterChip(selected = value.size == size, onClick = { select(value.copy(size = size)) }, label = { Text("$size%") })
        }
    }
    Text(stringResource(R.string.caption_style_color), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(-1 to R.string.caption_white, -256 to R.string.caption_yellow, -16711681 to R.string.caption_cyan).forEach { (color, label) ->
            FilterChip(selected = value.color == color, onClick = { select(value.copy(color = color)) }, label = { Text(stringResource(label)) })
        }
    }
    Text(stringResource(R.string.caption_style_background, value.background), style = MaterialTheme.typography.labelLarge)
    Slider(value = value.background.toFloat(), onValueChange = { select(value.copy(background = it.toInt())) },
        valueRange = 0f..100f, steps = 3, modifier = Modifier.fillMaxWidth())
    TextButton(onClick = { select(CaptionAppearance()) }) { Text(stringResource(R.string.caption_style_reset)) }
}
