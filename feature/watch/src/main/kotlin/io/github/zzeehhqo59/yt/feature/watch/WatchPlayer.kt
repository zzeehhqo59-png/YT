package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
                         full: () -> Unit, settings: () -> Unit, retry: () -> Unit, seekSeconds: Int, modifier: Modifier, pip: (() -> Unit)? = null, controlsTimeoutSeconds: Int = 4) {
    var controls by remember(state.activeId, fullscreen) { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var position by remember(state.activeId) { mutableLongStateOf(0) }
    var duration by remember(state.activeId) { mutableLongStateOf(0) }
    var seekable by remember(state.activeId) { mutableStateOf(false) }
    var ended by remember(state.activeId) { mutableStateOf(false) }
    var scrub by remember(state.activeId) { mutableStateOf<Long?>(null) }
    var skipDelta by remember(state.activeId) { mutableIntStateOf(0) }
    var skipEvent by remember(state.activeId) { mutableIntStateOf(0) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val translation by animateFloatAsState(dragOffset * .35f, label = "video drag")
    LaunchedEffect(state.activeId, skipEvent) {
        if (skipDelta != 0) { delay(900); skipDelta = 0 }
    }
    fun seek(target: Long) {
        if (player.isCurrentMediaItemSeekable && player.duration > 0 && state.phase == WatchPhase.READY) {
            player.seekTo(target.coerceIn(0L, player.duration))
            position = target.coerceIn(0L, player.duration)
        }
        interaction++
    }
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
    LaunchedEffect(controls, interaction, state.playing, scrub, dragOffset, controlsTimeoutSeconds) {
        if (controlsTimeoutSeconds > 0 && controls && state.playing && scrub == null && dragOffset == 0f) {
            delay(controlsTimeoutSeconds * 1000L)
            controls = false
        }
    }
    val swipeModifier = Modifier.playerVerticalSwipe(controls, swipe = { down ->
        if (down) { if (fullscreen) full() else minimize() }
        else if (!fullscreen) full()
    }, drag = { dragOffset = it })
    Box(modifier.then(swipeModifier).background(Color.Black), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer { translationY = translation }, contentAlignment = Alignment.Center) {
        AndroidView(factory = { context ->
            PlayerView(context).apply {
                useController = false
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                this.player = player
            }
        }, update = { it.player = player; applyCaptionAppearance(it, state) }, onReset = null, onRelease = { it.player = null },
            modifier = Modifier.fillMaxSize())
        if (state.audioOnly) {
            Box(Modifier.matchParentSize().background(Color.Black), contentAlignment = Alignment.Center) {
                coil.compose.AsyncImage(state.video?.thumbnailUrl, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit, alpha = .7f)
                Surface(color = Color.Black.copy(alpha = .72f), shape = MaterialTheme.shapes.medium) {
                    Text(stringResource(R.string.watch_audio_only), Modifier.padding(12.dp), color = Color.White)
                }
            }
        }
        PlayerGestureLayer(Modifier.matchParentSize(),
            tap = { controls = !controls; interaction++ },
            doubleTap = { forward ->
                if (seekable && state.phase == WatchPhase.READY) {
                    val before = player.currentPosition
                    val target = GestureMath.skip(before, player.duration, seekSeconds, forward)
                    val direction = if (forward) 1 else -1
                    val amount = ((target - before) / 1000L).toInt()
                    if (target != before) {
                        skipDelta = if (skipDelta * direction > 0) skipDelta + amount else amount
                        skipEvent++
                        seek(target)
                    }
                }
            })
        if (controls) {
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                Color.Black.copy(alpha = .65f), Color.Transparent, Color.Black.copy(alpha = .75f)))))
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (!fullscreen) PlayerIcon(R.drawable.watch_down, R.string.watch_minimize, minimize)
                Spacer(Modifier.weight(1f))
                if (pip != null && !state.audioOnly && state.phase == WatchPhase.READY && state.playRequested) {
                    PlayerIcon(R.drawable.watch_pip, R.string.watch_pip, pip)
                }
                PlayerIcon(R.drawable.watch_gear, R.string.watch_settings, settings)
            }
            if (state.error == null && state.phase != WatchPhase.RESOLVING) {
                val playing = state.playRequested && !ended
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (seekable && state.phase == WatchPhase.READY) SeekControl(false, seekSeconds) {
                        seek(GestureMath.skip(player.currentPosition, player.duration, seekSeconds, false))
                    }
                    PlayerIcon(if (playing) R.drawable.mini_pause else R.drawable.mini_play,
                        if (playing) R.string.watch_pause else R.string.watch_play, {
                            interaction++
                            if (ended) { player.seekToDefaultPosition(); player.play() }
                            else if (player.playWhenReady) player.pause() else player.play()
                        }, Modifier.size(56.dp), 30)
                    if (seekable && state.phase == WatchPhase.READY) SeekControl(true, seekSeconds) {
                        seek(GestureMath.skip(player.currentPosition, player.duration, seekSeconds, true))
                    }
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val displayed = scrub ?: position
                    Text(if (duration > 0) formatWatchTime(displayed) + " / " + formatWatchTime(duration) else formatWatchTime(displayed),
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    PlayerIcon(if (fullscreen) R.drawable.watch_full_exit else R.drawable.watch_full_enter,
                        if (fullscreen) R.string.watch_exit_full else R.string.watch_full, full)
                }
                if (seekable) RelativeTimeBar(position, duration, scrub,
                    onPreview = { scrub = it; interaction++ },
                    onSeek = ::seek)
            }
        } else if (seekable) {
            LinearProgressIndicator(progress = { (position.toDouble() / duration).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp),
                color = Color(0xFFFF0033), trackColor = Color.White.copy(alpha = .25f))
        }
        }
        if (skipDelta != 0) Surface(
            modifier = Modifier.align(if (skipDelta > 0) Alignment.CenterEnd else Alignment.CenterStart).padding(12.dp),
            color = Color.Black.copy(alpha = .65f), shape = MaterialTheme.shapes.large) {
            Text(stringResource(if (skipDelta > 0) R.string.watch_skip_forward else R.string.watch_skip_backward,
                kotlin.math.abs(skipDelta)), Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = Color.White)
        }
        if (state.audioOnlyUnavailable && state.phase == WatchPhase.READY) {
            Surface(Modifier.align(Alignment.TopCenter).padding(top = 48.dp, start = 16.dp, end = 16.dp),
                shape = MaterialTheme.shapes.medium, color = Color.Black.copy(alpha = .8f)) {
                Text(stringResource(R.string.watch_audio_unavailable), Modifier.padding(10.dp), color = Color.White,
                    style = MaterialTheme.typography.bodySmall)
            }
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
                    Text(stringResource(error.messageResource()), style = MaterialTheme.typography.bodySmall)
                    if (error.restriction == null) TextButton(onClick = retry) { Text(stringResource(R.string.watch_retry)) }
                }
            }
        }
    }
}

@Composable
private fun PlayerIcon(icon: Int, label: Int, action: () -> Unit, modifier: Modifier = Modifier, size: Int = 24) {
    IconButton(onClick = action, modifier = modifier) {
        Box(Modifier.size(if (size > 24) 52.dp else 38.dp).background(Color.Black.copy(alpha = .56f), CircleShape),
            contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = stringResource(label), tint = Color.White,
                modifier = Modifier.size(size.dp))
        }
    }
}

@Composable
private fun SeekControl(forward: Boolean, seconds: Int, action: () -> Unit) {
    val label = stringResource(if (forward) R.string.watch_skip_forward else R.string.watch_skip_backward, seconds)
    IconButton(onClick = action, modifier = Modifier.size(48.dp)) {
        Box(Modifier.size(42.dp).background(Color.Black.copy(alpha = .56f), CircleShape),
            contentAlignment = Alignment.Center) {
            Text(if (forward) "+$seconds" else "−$seconds", color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clearAndSetSemantics { contentDescription = label })
        }
    }
}

internal fun formatWatchTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    val h = seconds / 3600
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, seconds / 60 % 60, seconds % 60)
        else String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
}
