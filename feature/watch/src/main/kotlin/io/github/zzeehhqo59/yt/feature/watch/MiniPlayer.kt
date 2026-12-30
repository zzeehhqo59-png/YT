package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.delay

/** A second presentation of the same session, never a second player. */
@Composable
fun MiniPlayer(state: WatchState, player: Player, dock: VideoDock, expand: () -> Unit, toggle: () -> Unit, close: () -> Unit) {
    if (state.activeId == null) return
    val latestExpand by rememberUpdatedState(expand)
    val expandLabel = stringResource(R.string.watch_expand)
    val controlLabel = stringResource(when {
        state.error != null -> R.string.watch_retry
        state.playRequested -> R.string.watch_pause
        else -> R.string.watch_play
    })
    val controlIcon = when {
        state.error != null -> R.drawable.mini_retry
        state.playRequested -> R.drawable.mini_pause
        else -> R.drawable.mini_play
    }
    var progress by remember(state.activeId) { mutableFloatStateOf(0f) }
    LaunchedEffect(player, state.activeId, state.phase, state.playing) {
        while (true) {
            val duration = player.duration
            progress = if (duration > 0 && player.isCurrentMediaItemSeekable)
                (player.currentPosition.toDouble() / duration).toFloat().coerceIn(0f, 1f) else 0f
            delay(if (player.isPlaying) 500L else 1_000L)
        }
    }
    Surface(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().pointerInput(Unit) {
                var dy = 0f
                detectVerticalDragGestures(onDragStart = { dy = 0f },
                    onVerticalDrag = { change, amount -> change.consume(); dy += amount },
                    onDragEnd = { if (dy <= -40.dp.toPx()) latestExpand() })
            }.heightIn(min = 60.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(92.dp).aspectRatio(16f / 9f).background(Color.Black).then(dock.anchor(mini = true)))
                Column(Modifier.weight(1f).clickable(onClickLabel = expandLabel, onClick = expand)
                    .padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(state.video?.title ?: stringResource(R.string.watch_resolving),
                        style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (state.error != null) stringResource(R.string.watch_play_error)
                        else state.video?.channelName.orEmpty(), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = toggle, enabled = state.phase != WatchPhase.RESOLVING) {
                    Icon(painterResource(controlIcon), contentDescription = controlLabel)
                }
                IconButton(onClick = close) {
                    Icon(painterResource(R.drawable.mini_close), contentDescription = stringResource(R.string.watch_close))
                }
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.dp),
                color = WatchAccent, trackColor = MaterialTheme.colorScheme.surfaceVariant)
        }
    }
}
