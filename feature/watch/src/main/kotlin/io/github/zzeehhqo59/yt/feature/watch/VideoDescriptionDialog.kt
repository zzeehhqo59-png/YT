package io.github.zzeehhqo59.yt.feature.watch

import android.text.Html
import android.text.style.URLSpan
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import io.github.zzeehhqo59.yt.core.model.VideoDescription
import java.net.URI

private val timePattern = Regex("""(?<!\d)(?:\d{1,3}:)?\d{1,2}:\d{2}(?!\d)""")
private val urlPattern = Regex("""https?://[^\s<>]+""", RegexOption.IGNORE_CASE)
private val tagPattern = Regex("""#[\p{L}\p{N}_]+""")

internal fun timestampMillis(value: String): Long? {
    val parts = value.split(':').map { it.toLongOrNull() ?: return null }
    if (parts.size !in 2..3 || parts.any { it < 0 } || parts.last() >= 60 || (parts.size == 3 && parts[1] >= 60)) return null
    return parts.fold(0L) { total, part -> total * 60 + part } * 1000L
}

private fun safeWebUrl(value: String): String? = runCatching {
    val url = URI(value)
    value.takeIf { url.scheme in listOf("https", "http") && !url.host.isNullOrBlank() && url.userInfo == null }
}.getOrNull()

@Composable
fun VideoDescriptionDialog(description: VideoDescription, player: Player, close: () -> Unit, onHashtag: (String) -> Unit) {
    val formatted = remember(description) {
        if (description.html) Html.fromHtml(description.text, Html.FROM_HTML_MODE_LEGACY) else null
    }
    val text = formatted?.toString() ?: description.text
    val links = remember(description) {
        ((formatted?.getSpans(0, formatted.length, URLSpan::class.java)?.map { it.url }.orEmpty()) +
            urlPattern.findAll(text).map { it.value.trimEnd('.', ',', ')', ']') }.toList())
            .mapNotNull(::safeWebUrl).distinct().take(50)
    }
    val tags = remember(text) { tagPattern.findAll(text).map { it.value }.distinct().take(50).toList() }
    val times = remember(text) { timePattern.findAll(text).map { it.value }.distinct().take(50).toList() }
    val uri = LocalUriHandler.current
    var failed by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.watch_description)) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectionContainer { Text(text, style = MaterialTheme.typography.bodyMedium) }
                if (times.isNotEmpty() && player.isCurrentMediaItemSeekable) {
                    HorizontalDivider()
                    Text(stringResource(R.string.watch_description_times), style = MaterialTheme.typography.titleSmall)
                    times.forEach { value ->
                        val position = timestampMillis(value)
                        if (position != null && position <= player.duration) TextButton(onClick = {
                            if (player.isCurrentMediaItemSeekable && position <= player.duration) player.seekTo(position)
                            close()
                        }) { Text(value) }
                    }
                }
                if (links.isNotEmpty()) {
                    HorizontalDivider()
                    Text(stringResource(R.string.watch_description_links), style = MaterialTheme.typography.titleSmall)
                    links.forEach { link -> TextButton(onClick = { failed = runCatching { uri.openUri(link) }.isFailure }) { Text(link) } }
                }
                if (tags.isNotEmpty()) {
                    HorizontalDivider()
                    Text(stringResource(R.string.watch_description_tags), style = MaterialTheme.typography.titleSmall)
                    tags.forEach { tag -> TextButton(onClick = { close(); onHashtag(tag) }) { Text(tag) } }
                }
                if (failed) Text(stringResource(R.string.watch_link_failed), color = MaterialTheme.colorScheme.error)
            }
        }, confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.watch_done)) } })
}
