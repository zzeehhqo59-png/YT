package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import io.github.zzeehhqo59.yt.designsystem.PlaylistCover

@Composable
fun WatchScreen(state: WatchState, player: Player, fullscreen: Boolean,
                onClose: () -> Unit, onFullscreen: () -> Unit,
                onQuality: (Int?) -> Unit, onSpeed: (Float) -> Unit, onRetry: () -> Unit,
                onVideoOpen: (VideoSummary) -> Unit, onChannelOpen: (String) -> Unit,
                seekSeconds: Int = 10,
                onAudio: (String?) -> Unit = {}, onCaption: (String?) -> Unit = {},
                onHashtag: (String) -> Unit = {}, onComments: () -> Unit = {},
                controlsTimeoutSeconds: Int = 4,
                onPip: (() -> Unit)? = null,
                onQueueAdd: ((VideoSummary, Boolean) -> Unit)? = null,
                videoActions: @Composable (VideoSummary) -> Unit = {}) {
    var settingsOpen by rememberSaveable(state.activeId) { mutableStateOf(false) }
    var descriptionOpen by rememberSaveable(state.activeId) { mutableStateOf(false) }
    val list = key(state.activeId) { rememberLazyListState() }
    val inset = if (fullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
    Surface(Modifier.fillMaxSize(), color = if (fullscreen) androidx.compose.ui.graphics.Color.Black else MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().then(inset)) {
            WatchPlayer(state, player, fullscreen, onClose, onFullscreen, { settingsOpen = true }, onRetry, seekSeconds,
                if (fullscreen) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().aspectRatio(16f / 9f), pip = onPip, controlsTimeoutSeconds = controlsTimeoutSeconds)
            if (!fullscreen) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list,
                    contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.video?.let { video ->
                        item(key = "metadata") {
                            WatchMetadata(video, onChannelOpen, state.description != null, { descriptionOpen = true }) { videoActions(video) }
                        }
                    }
                    if (state.video != null) item(key = "comments") {
                        OutlinedButton(onClick = onComments, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            Text(stringResource(R.string.comments_title))
                        }
                    }
                    if (state.related.isNotEmpty()) item(key = "related") {
                        HorizontalDivider()
                        Text(stringResource(R.string.watch_related), Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            style = MaterialTheme.typography.titleMedium)
                    }
                    items(state.related, key = { "related:" + it.id }) { video ->
                        RelatedVideo(video, { onVideoOpen(video) }, onQueueAdd?.let { add -> { next -> add(video, next) } })
                    }
                }
            }
        }
    }
    if (settingsOpen) WatchSettingsDialog(state, player, { settingsOpen = false }, onQuality, onSpeed, onAudio, onCaption)
    if (descriptionOpen) state.description?.let { description ->
        VideoDescriptionDialog(description, player, { descriptionOpen = false }, onHashtag)
    }
}

@Composable
private fun WatchMetadata(video: VideoSummary, channel: (String) -> Unit, hasDescription: Boolean,
                          onDescription: () -> Unit, actions: @Composable () -> Unit) {
    var expanded by rememberSaveable(video.id) { mutableStateOf(false) }
    val details = listOfNotNull(video.viewCount?.let {
        stringResource(R.string.watch_views, java.text.NumberFormat.getIntegerInstance().format(it))
    }, video.publishedLabel?.takeIf { it.isNotBlank() }).joinToString(" · ")
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(video.title, Modifier.clickable { if (hasDescription) onDescription() else expanded = !expanded }, style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
        if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (hasDescription) TextButton(onClick = onDescription, contentPadding = PaddingValues(0.dp)) {
            Text(stringResource(R.string.watch_description_more))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ChannelAvatar(video.channelAvatarUrl, video.channelName, video.channelUrl?.let { url -> { channel(url) } })
            Text(video.channelName, Modifier.weight(1f).then(if (video.channelUrl != null) Modifier.clickable {
                video.channelUrl?.let(channel)
            } else Modifier), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
private fun RelatedVideo(video: VideoSummary, open: () -> Unit, add: ((Boolean) -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(144.dp).aspectRatio(16f / 9f)) {
            PlaylistCover(video.thumbnailUrl, Modifier.fillMaxSize())
            video.durationSeconds?.takeIf { it > 0 }?.let { seconds ->
                Surface(Modifier.align(Alignment.BottomEnd).padding(4.dp),
                    color = androidx.compose.ui.graphics.Color.Black.copy(alpha = .8f),
                    shape = MaterialTheme.shapes.extraSmall) {
                    Text(formatWatchTime(seconds * 1000), Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall, color = androidx.compose.ui.graphics.Color.White)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (add != null && !video.membersOnly) {
            var menu by remember(video.id) { mutableStateOf(false) }
            val queueLabel = stringResource(R.string.watch_add_queue)
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                    Text("⋮", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { contentDescription = queueLabel })
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.watch_play_next)) }, onClick = { menu = false; add(true) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.watch_add_queue)) }, onClick = { menu = false; add(false) })
                }
            }
        }
    }
}
