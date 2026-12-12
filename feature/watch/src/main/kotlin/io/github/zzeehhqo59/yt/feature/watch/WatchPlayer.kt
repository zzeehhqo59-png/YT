package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import java.util.Locale

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun WatchPlayer(state: WatchState, player: Player, fullscreen: Boolean, minimize: () -> Unit,
                         full: () -> Unit, settings: () -> Unit, retry: () -> Unit, modifier: Modifier) {
    var controls by remember(state.activeId, fullscreen) { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var position by remember(state.activeId) { mutableLongStateOf(0) }
    var duration by remember(state.activeId) { mutableLongStateOf(0) }
    var seekable by remember(state.activeId) { mutableStateOf(false) }
    var ended by remember(state.activeId) { mutableStateOf(false) }
    var scrub by remember(state.activeId) { mutableStateOf<Float?>(null) }
    LaunchedEffect(player, state.activeId) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            seekable = duration > 0 && player.isCurrentMediaItemSeekable
            ended = player.playbackState == Player.STATE_ENDED
            delay(250)
        }
    }
    LaunchedEffect(state.playRequested, state.phase, ended) {
        if (!state.playRequested || state.phase != WatchPhase.READY || ended) controls = true
    }
    LaunchedEffect(controls, interaction, state.playing, scrub) {
        if (controls && state.playing && scrub == null) {
            delay(3500)
            controls = false
        }
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(factory = { context ->
            PlayerView(context).apply {
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                this.player = player
            }
        }, update = { it.player = player }, onReset = null, onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize())
        Box(Modifier.matchParentSize().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClickLabel = stringResource(R.string.watch_controls),
            onClick = { controls = !controls; interaction++ }))
        if (controls) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                Color.Black.copy(alpha = .65f), Color.Transparent, Color.Black.copy(alpha = .75f)))))
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!fullscreen) PlayerIcon(R.drawable.watch_down, R.string.watch_minimize, minimize)
                Spacer(Modifier.weight(1f))
                PlayerIcon(R.drawable.watch_gear, R.string.watch_settings, settings)
            }
            if (state.error == null && state.phase != WatchPhase.RESOLVING) {
                val playing = state.playRequested && !ended
                PlayerIcon(if (playing) R.drawable.mini_pause else R.drawable.mini_play,
                    if (playing) R.string.watch_pause else R.string.watch_play, {
                        interaction++
                        if (ended) { player.seekToDefaultPosition(); player.play() }
                        else if (player.playWhenReady) player.pause() else player.play()
                    }, Modifier.align(Alignment.Center).size(56.dp), 34)
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val displayed = scrub?.let { (it * duration.toDouble()).toLong() } ?: position
                    Text(if (duration > 0) formatWatchTime(displayed) + " / " + formatWatchTime(duration) else formatWatchTime(displayed),
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    PlayerIcon(if (fullscreen) R.drawable.watch_full_exit else R.drawable.watch_full_enter,
                        if (fullscreen) R.string.watch_exit_full else R.string.watch_full, full)
                }
                if (seekable) Slider(value = scrub ?: (position.toDouble() / duration).toFloat().coerceIn(0f, 1f),
                    onValueChange = { scrub = it; interaction++ },
                    onValueChangeFinished = {
                        scrub?.let { if (player.isCurrentMediaItemSeekable && duration > 0) player.seekTo((it * duration.toDouble()).toLong()) }
                        scrub = null; interaction++
                    }, modifier = Modifier.fillMaxWidth().height(28.dp),
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFFFF0033),
                        inactiveTrackColor = Color.White.copy(alpha = .35f)))
            }
        } else if (seekable) {
            LinearProgressIndicator(progress = { (position.toDouble() / duration).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp),
                color = Color(0xFFFF0033), trackColor = Color.White.copy(alpha = .25f))
        }
        if (state.phase == WatchPhase.RESOLVING) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
                Text(stringResource(R.string.watch_resolving), color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
        state.error?.let { error ->
            Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .97f), shape = MaterialTheme.shapes.medium,
                modifier = Modifier.padding(horizontal = 28.dp)) {
                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(when (error.kind) {
                        WatchFailure.NETWORK -> R.string.watch_network
                        WatchFailure.LIMITED -> R.string.watch_limited
                        WatchFailure.EXTRACTOR -> R.string.watch_extract
                        WatchFailure.NO_STREAM -> R.string.watch_no_stream
                        WatchFailure.PLAYBACK -> R.string.watch_play_error
                    }), style = MaterialTheme.typography.bodySmall)
                    Text(error.code + " · " + error.traceId.take(8), style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = retry) { Text(stringResource(R.string.watch_retry)) }
                }
            }
        }
    }
}

@Composable
private fun PlayerIcon(icon: Int, label: Int, action: () -> Unit, modifier: Modifier = Modifier, size: Int = 24) {
    IconButton(onClick = action, modifier = modifier) {
        Icon(painterResource(icon), contentDescription = stringResource(label), tint = Color.White,
            modifier = Modifier.size(size.dp))
    }
}

internal fun formatWatchTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val h = seconds / 3600
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}
