package io.github.zzeehhqo59.yt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zzeehhqo59.yt.core.settings.CaptionAppearance
import io.github.zzeehhqo59.yt.core.settings.CaptionDefaults
import java.util.Locale

@Composable
private fun CaptionPreview(value: CaptionAppearance) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large)
        .background(Brush.verticalGradient(listOf(Color(0xFF485A75), Color(0xFF91A4B7), Color(0xFF233C4B)))),
        contentAlignment = Alignment.BottomCenter) {
        Text(stringResource(R.string.caption_preview), modifier = Modifier.padding(12.dp)
            .background(Color.Black.copy(alpha = value.background / 100f)).padding(horizontal = 5.dp, vertical = 3.dp),
            color = Color(value.color).copy(alpha = value.opacity / 100f), fontSize = (18f * value.size / 100f).sp)
    }
}

@Composable
private fun CaptionOption(title: String, summary: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = action).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text("›", style = MaterialTheme.typography.titleLarge)
    }
}

private fun languageName(tag: String): String {
    val locale = Locale.forLanguageTag(tag)
    return locale.getDisplayName(locale).ifBlank { tag }
}

@Composable
internal fun CaptionPreferenceControls(value: CaptionAppearance, defaults: CaptionDefaults,
                                      select: (CaptionDefaults) -> Unit, openStyle: () -> Unit, failed: Boolean) {
    var languageOpen by remember { mutableStateOf(false) }
    val automatic = stringResource(R.string.caption_default_language)
    val language = defaults.language?.let(::languageName) ?: automatic
    CaptionPreview(value)
    Text(stringResource(R.string.caption_preferences_help), color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall)
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.caption_default_enabled), Modifier.weight(1f))
                Switch(checked = defaults.enabled, onCheckedChange = { select(defaults.copy(enabled = it)) })
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            CaptionOption(stringResource(R.string.caption_style_detail), value.size.toString() + "%", openStyle)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            CaptionOption(stringResource(R.string.caption_language_title), language) { languageOpen = true }
        }
    }
    if (failed) Text(stringResource(R.string.caption_save_failed), color = MaterialTheme.colorScheme.error)
    if (languageOpen) {
        val languages = remember {
            Locale.getISOLanguages().map { Locale.forLanguageTag(it).language }.filter { it.isNotBlank() }
                .distinct().filter { it != "th" }.sortedBy { languageName(it).lowercase(Locale.ROOT) }
        }
        AlertDialog(onDismissRequest = { languageOpen = false }, title = { Text(stringResource(R.string.caption_language_title)) },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                    items(listOf<String?>(null, "th") + languages, key = { it ?: "auto" }) { tag ->
                        Row(Modifier.fillMaxWidth().selectable(selected = defaults.language == tag, role = Role.RadioButton,
                            onClick = { select(defaults.copy(language = tag)); languageOpen = false })
                            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(tag?.let(::languageName) ?: automatic, Modifier.weight(1f))
                            RadioButton(selected = defaults.language == tag, onClick = null)
                        }
                    }
                }
            }, confirmButton = { TextButton(onClick = { languageOpen = false }) { Text(stringResource(android.R.string.cancel)) } })
    }
}

@Composable
internal fun CaptionStyleControls(value: CaptionAppearance, select: (CaptionAppearance) -> Unit) {
    CaptionPreview(value)
    Text(stringResource(R.string.caption_style_size), style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(75, 100, 125, 150, 175).forEach { size ->
            FilterChip(selected = value.size == size, onClick = { select(value.copy(size = size)) }, label = { Text("$size%") })
        }
    }
    Text(stringResource(R.string.caption_style_color), style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(-1 to R.string.caption_white, -256 to R.string.caption_yellow, -16711681 to R.string.caption_cyan).forEach { (color, label) ->
            FilterChip(selected = value.color == color, onClick = { select(value.copy(color = color)) }, label = { Text(stringResource(label)) })
        }
    }
    Text(stringResource(R.string.caption_foreground_opacity, value.opacity), style = MaterialTheme.typography.labelLarge)
    Slider(value = value.opacity.toFloat(), onValueChange = { select(value.copy(opacity = it.toInt())) },
        valueRange = 0f..100f, steps = 3, modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.caption_style_background, value.background), style = MaterialTheme.typography.labelLarge)
    Slider(value = value.background.toFloat(), onValueChange = { select(value.copy(background = it.toInt())) },
        valueRange = 0f..100f, steps = 3, modifier = Modifier.fillMaxWidth())
    TextButton(onClick = { select(CaptionAppearance()) }) { Text(stringResource(R.string.caption_style_reset)) }
}
