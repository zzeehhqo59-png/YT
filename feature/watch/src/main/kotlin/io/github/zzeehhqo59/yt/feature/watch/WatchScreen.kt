package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import io.github.zzeehhqo59.yt.core.model.SourceKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.VideoCard
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun WatchScreen(state: WatchState, player: Player, fullscreen: Boolean,
                onClose: () -> Unit, onFullscreen: () -> Unit,
                onQuality: (String) -> Unit, onSpeed: (Float) -> Unit, onRetry: () -> Unit,
                onVideoOpen: (VideoSummary) -> Unit, onChannelOpen: (String) -> Unit, videoActions: @Composable (VideoSummary) -> Unit = {}) {
    val inset = if (fullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().then(inset)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text(stringResource(if (fullscreen) R.string.watch_exit_full else R.string.watch_minimize)) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onFullscreen) {
                    Text(stringResource(if (fullscreen) R.string.watch_exit_full else R.string.watch_full))
                }
            }
            Box(
                (if (fullscreen) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    .background(Color.Black), contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { context ->
                        PlayerView(context).apply {
                            useController = true
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                            this.player = player
                        }
                    },
                    update = { it.player = player },
                    onReset = null,
                    onRelease = { it.player = null },
                    modifier = Modifier.fillMaxSize()
                )
                if (state.phase == WatchPhase.RESOLVING) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = Color.White)
                        Text(stringResource(R.string.watch_resolving), color = Color.White)
                    }
                }
                state.error?.let { error ->
                    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
                        shape = MaterialTheme.shapes.medium, modifier = Modifier.padding(16.dp)) {
                        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(when (error.kind) {
                                WatchFailure.NETWORK -> R.string.watch_network
                                WatchFailure.LIMITED -> R.string.watch_limited
                                WatchFailure.EXTRACTOR -> R.string.watch_extract
                                WatchFailure.NO_STREAM -> R.string.watch_no_stream
                                WatchFailure.PLAYBACK -> R.string.watch_play_error
                            }))
                            Text(error.code + " · " + error.traceId.take(8), style = MaterialTheme.typography.labelSmall)
                            TextButton(onClick = onRetry) { Text(stringResource(R.string.watch_retry)) }
                        }
                    }
                }
            }
            WatchOptions(state, onQuality, onSpeed)
            if (!fullscreen) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.video?.let { video ->
                        item(key = "metadata") {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(video.title, style = MaterialTheme.typography.headlineSmall)
                                video.viewCount?.let { Text(stringResource(R.string.watch_views, java.text.NumberFormat.getIntegerInstance().format(it))) }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ChannelAvatar(video.channelAvatarUrl, video.channelName, video.channelUrl?.let { url -> { onChannelOpen(url) } })
                                    Text(video.channelName, modifier = if (video.channelUrl != null) Modifier.clickable { video.channelUrl?.let(onChannelOpen) } else Modifier,
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                                videoActions(video)
                            }
                        }
                    }
                    if (state.related.isNotEmpty()) item(key = "related") {
                        Text(stringResource(R.string.watch_related), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
                    }
                    items(state.related, key = { "related:" + it.id }) { video ->
                        VideoCard(video, onChannelOpen) { onVideoOpen(video) }
                    }
                }
            }
        }
    }
}

@Composable
private fun qualityLabel(choice: QualityChoice): String = when (choice.kind) {
    SourceKind.HLS -> stringResource(R.string.watch_auto_hls)
    SourceKind.DASH -> stringResource(R.string.watch_auto_dash)
    else -> choice.height?.let { "${it}p" } ?: stringResource(R.string.watch_auto)
}

@Composable
private fun WatchOptions(state: WatchState, onQuality: (String) -> Unit, onSpeed: (Float) -> Unit) {
    var qualityOpen by remember { mutableStateOf(false) }
    var speedOpen by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            TextButton(enabled = state.choices.isNotEmpty() && state.phase != WatchPhase.RESOLVING,
                onClick = { qualityOpen = true }) {
                val choice = state.choices.firstOrNull { it.id == state.selectedId }
                Text(stringResource(R.string.watch_quality) + " · " + (choice?.let { qualityLabel(it) } ?: "—"))
            }
            DropdownMenu(expanded = qualityOpen, onDismissRequest = { qualityOpen = false }) {
                state.choices.forEach { choice ->
                    DropdownMenuItem(text = { Text(qualityLabel(choice) + if (choice.id == state.selectedId) " ✓" else "") },
                        onClick = { qualityOpen = false; onQuality(choice.id) })
                }
            }
        }
        Box {
            TextButton(onClick = { speedOpen = true }) { Text(stringResource(R.string.watch_speed) + " · ${state.speed}×") }
            DropdownMenu(expanded = speedOpen, onDismissRequest = { speedOpen = false }) {
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).forEach { speed ->
                    DropdownMenuItem(text = { Text("${speed}×" + if (speed == state.speed) " ✓" else "") },
                        onClick = { speedOpen = false; onSpeed(speed) })
                }
            }
        }
    }
}
