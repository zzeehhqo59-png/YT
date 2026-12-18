package io.github.zzeehhqo59.yt.feature.shorts

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import io.github.zzeehhqo59.yt.feature.watch.R as WatchR
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import io.github.zzeehhqo59.yt.feature.watch.WatchPhase
import io.github.zzeehhqo59.yt.feature.watch.WatchState
import io.github.zzeehhqo59.yt.feature.watch.applyCaptionAppearance
import io.github.zzeehhqo59.yt.feature.watch.messageResource
import kotlinx.coroutines.delay

/** Only the settled clip owns the video surface. Neighboring pages are images, not players. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ShortsScreen(feed: ShortsFeedState, playback: WatchState, player: Player,
                 open: (VideoSummary, Boolean) -> Unit, prefetch: (List<String>) -> Unit,
                 toggle: () -> Unit, more: () -> Unit, refresh: () -> Unit,
                 onNoClip: () -> Unit,
                 onChannel: (String) -> Unit, onSettings: () -> Unit = {}, onDescription: () -> Unit = {}, onComments: () -> Unit = {}, initialVideoId: String? = null,
                 actions: @Composable ColumnScope.(VideoSummary) -> Unit) {
    val items = feed.items
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onNoClip() }
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(24.dp)) {
                if (feed.loading) CircularProgressIndicator(color = Color.White)
                else {
                    Text(stringResource(if (feed.limited) R.string.shorts_limited else R.string.shorts_empty), color = Color.White)
                    feed.error?.let { Text(it, color = Color.LightGray, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = if (feed.exhausted) refresh else more) { Text(stringResource(if (feed.exhausted) R.string.shorts_refresh else R.string.shorts_retry)) }
                }
            }
        }
        return
    }
    val pager = rememberPagerState(initialPage = items.indexOfFirst { it.id == initialVideoId }.coerceAtLeast(0)) { items.size }
    val index = pager.settledPage
    val current = items.getOrNull(index)
    var previousPage by remember { mutableIntStateOf(-1) }
    var previousId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(index, current?.id) {
        if (current != null) open(current, previousPage >= 0 && previousPage != index &&
            items.any { it.id == previousId })
        previousPage = index
        previousId = current?.id
    }
    LaunchedEffect(current?.id, items.size, feed.loading, feed.exhausted, feed.limited, feed.error) {
        if (current != null && index >= items.lastIndex - 5 && !feed.exhausted && !feed.limited && feed.error == null && !feed.loading) {
            delay(250)
            more()
        }
    }
    val next = items.drop(index + 1).take(3).map { it.id }
    LaunchedEffect(current?.id, next, playback.activeId, playback.phase, playback.playing) {
        if (current?.id == playback.activeId && playback.phase == WatchPhase.READY && playback.playing)
            prefetch(next)
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { i -> items[i].id }) { page ->
            val video = items[page]
            val active = page == index && playback.activeId == video.id
            ShortPage(video, active, playback, player, toggle, onChannel, onDescription, onComments, initialVideoId != null, actions)
        }
        IconButton(onClick = onSettings, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)) {
            Icon(painterResource(WatchR.drawable.watch_gear), contentDescription = stringResource(WatchR.string.watch_settings), tint = Color.White)
        }
        if (index >= items.lastIndex - 1) {
            if (feed.loading) CircularProgressIndicator(Modifier.align(Alignment.TopEnd).padding(top = 56.dp, end = 16.dp).size(24.dp),
                color = Color.White, strokeWidth = 2.dp)
            else if (index == items.lastIndex || feed.error != null) {
                Column(Modifier.align(Alignment.TopEnd).padding(top = 56.dp, end = 8.dp),
                    horizontalAlignment = Alignment.End) {
                    FilledTonalButton(onClick = if (feed.exhausted) refresh else more) {
                        Text(stringResource(when {
                            feed.exhausted -> R.string.shorts_refresh
                            feed.error != null -> R.string.shorts_retry
                            else -> R.string.shorts_more
                        }))
                    }
                    if (feed.limited) Text(stringResource(R.string.shorts_limited),
                        color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ShortPage(video: VideoSummary, active: Boolean, playback: WatchState, player: Player,
                      toggle: () -> Unit, onChannel: (String) -> Unit, onDescription: () -> Unit, onComments: () -> Unit, channelEntry: Boolean, actions: @Composable ColumnScope.(VideoSummary) -> Unit) {
    val ready = active && playback.phase == WatchPhase.READY
    val toggleLabel = stringResource(if (playback.playRequested) WatchR.string.watch_pause else WatchR.string.watch_play)
    var progress by remember(video.id) { mutableFloatStateOf(0f) }
    LaunchedEffect(active, ready) {
        if (!ready) return@LaunchedEffect
        while (true) {
            progress = if (player.duration > 0) (player.currentPosition.toDouble() / player.duration).toFloat().coerceIn(0f, 1f) else 0f
            delay(250)
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(model = video.thumbnailUrl, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        if (active && playback.phase != WatchPhase.RESOLVING && playback.phase != WatchPhase.FAILED) {
            AndroidView(factory = { context ->
                PlayerView(context).apply {
                    useController = false
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    subtitleView?.setBottomPaddingFraction(.22f)
                    this.player = player
                }
            }, update = { it.player = player; applyCaptionAppearance(it, playback) }, onReset = null, onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize())
            Box(Modifier.matchParentSize().clickable(onClickLabel = toggleLabel, onClick = toggle))
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(176.dp)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .82f)))))
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(88.dp)
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .72f), Color.Transparent))))
        Text(stringResource(R.string.shorts_title), color = Color.White, style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.align(Alignment.TopStart).padding(start = if (channelEntry) 56.dp else 16.dp, top = 16.dp))
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 16.dp, end = 64.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChannelAvatar(video.channelAvatarUrl, video.channelName, size = 32.dp, onClick = video.channelUrl?.let { url -> { onChannel(url) } })
                Text(video.channelName, color = Color.White, style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).then(video.channelUrl?.let { url -> Modifier.clickable { onChannel(url) } } ?: Modifier))
            }
            Text(video.title, color = Color.White, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = if (active && playback.description != null) Modifier.clickable(onClick = onDescription) else Modifier)
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            actions(video)
            if (active) IconButton(onClick = onComments, modifier = Modifier.size(48.dp)) {
                Box(Modifier.size(42.dp).background(Color.Black.copy(alpha = .46f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(painterResource(WatchR.drawable.watch_comments), contentDescription = stringResource(WatchR.string.comments_title), tint = Color.White,
                        modifier = Modifier.size(25.dp))
                }
            }
        }
        if (active && playback.phase == WatchPhase.RESOLVING)
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        if (ready && !playback.playRequested) FilledTonalButton(onClick = toggle, modifier = Modifier.align(Alignment.Center)) {
            Text(stringResource(R.string.shorts_play))
        }
        if (active && playback.error != null) {
            Surface(Modifier.align(Alignment.Center).padding(24.dp), shape = MaterialTheme.shapes.medium) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    playback.error?.let { error ->
                        Text(stringResource(error.messageResource()))
                        if (error.restriction == null) Button(onClick = toggle) { Text(stringResource(R.string.shorts_retry)) }
                    }
                }
            }
        }
        if (ready) LinearProgressIndicator(progress = { progress }, modifier = Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth().height(2.dp), color = Color(0xFFFF0033), trackColor = Color.White.copy(alpha = .25f))
    }
}
