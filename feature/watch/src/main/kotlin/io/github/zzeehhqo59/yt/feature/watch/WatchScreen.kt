package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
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
                dock: VideoDock, onVideoOpen: (VideoSummary) -> Unit, onChannelOpen: (String) -> Unit,
                onHashtag: (String) -> Unit, onComments: () -> Unit, comments: CommentsViewModel,
                allowPreview: () -> Boolean, libraryStatus: @Composable () -> Unit = {},
                onQueueAdd: ((VideoSummary, Boolean) -> Unit)? = null,
                videoActions: @Composable (VideoSummary) -> Unit = {}) {
    var descriptionOpen by rememberSaveable(state.activeId) { mutableStateOf(false) }
    val list = key(state.activeId) { rememberLazyListState() }
    val inset = if (fullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
    Surface(Modifier.fillMaxSize(), color = if (fullscreen) androidx.compose.ui.graphics.Color.Black else MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().then(inset)) {
            val area = if (fullscreen) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            Box(area.then(dock.anchor(mini = false, full = fullscreen)))
            if (!fullscreen) {
                LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list,
                    contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.video?.let { video ->
                        item(key = "metadata") {
                            Column {
                                WatchMetadata(video, onChannelOpen, state.description != null, { descriptionOpen = true }) { videoActions(video) }
                                libraryStatus()
                            }
                        }
                    }
                    state.video?.let { current ->
                        item(key = "comments") {
                            CommentPreview(current.id, state.playing, comments, allowPreview, onComments)
                        }
                    }
                    if (state.related.isNotEmpty()) item(key = "related") {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            Text(stringResource(R.string.watch_related), Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    items(state.related, key = { "related:" + it.id }) { video ->
                        RelatedVideo(video, { onVideoOpen(video) }, onQueueAdd?.let { add -> { next -> add(video, next) } })
                    }
                }
            }
        }
    }
    if (descriptionOpen) state.description?.let { description ->
        VideoDescriptionDialog(description, player, { descriptionOpen = false }, onHashtag)
    }
}

@Composable
private fun WatchMetadata(video: VideoSummary, channel: (String) -> Unit, hasDescription: Boolean,
                          onDescription: () -> Unit, actions: @Composable () -> Unit) {
    var expanded by rememberSaveable(video.id) { mutableStateOf(false) }
    val openInfo = { if (hasDescription) onDescription() else expanded = !expanded }
    Column(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(video.title, Modifier.fillMaxWidth().clickable(onClick = openInfo),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
            fontWeight = FontWeight.Bold, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
        val detail = videoDetails(video)
        if (detail.isNotBlank() || hasDescription) {
            Row(Modifier.fillMaxWidth().heightIn(min = 30.dp).clickable(onClick = openInfo), verticalAlignment = Alignment.CenterVertically) {
                if (detail.isNotBlank()) Text(detail, Modifier.weight(1f, fill = false).padding(end = 12.dp),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (hasDescription) Text(stringResource(R.string.watch_description_more),
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(enabled = video.channelUrl != null) {
                video.channelUrl?.let(channel)
            }.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                ChannelAvatar(video.channelAvatarUrl, video.channelName, 38.dp)
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(video.channelName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (video.channelUrl != null) Text(stringResource(R.string.watch_open_channel),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            actions()
        }
    }
}

@Composable
private fun videoDetails(video: VideoSummary): String {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val count = video.viewCount?.takeIf { it >= 0 }?.let {
        val value = when {
            it >= 1_000_000_000 -> 1_000_000_000 to "B"
            it >= 1_000_000 -> 1_000_000 to "M"
            it >= 1_000 -> 1_000 to "K"
            else -> 1 to ""
        }
        val rendered = remember(it, locale) {
            java.text.NumberFormat.getNumberInstance(locale).apply {
                maximumFractionDigits = if (value.first == 1) 0 else 1
            }.format(it.toDouble() / value.first) + value.second
        }
        stringResource(R.string.watch_views_compact, rendered)
    }
    return listOfNotNull(count, video.publishedLabel?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

@Composable
private fun CommentPreview(videoId: String, playing: Boolean, vm: CommentsViewModel,
                           allowed: () -> Boolean, open: () -> Unit) {
    val page by vm.preview.collectAsState()
    val current = page?.takeIf { it.videoId == videoId }
    val mayLoad by rememberUpdatedState(allowed)
    LaunchedEffect(videoId, playing) {
        if (playing && current == null) {
            repeat(6) {
                delay(2_000)
                if (mayLoad()) {
                    vm.previewIfIdle(videoId)
                    return@LaunchedEffect
                }
            }
        }
    }
    DisposableEffect(videoId, playing) { onDispose { vm.cancelPreview() } }
    val first = current?.items?.firstOrNull()
    val stroke = MaterialTheme.colorScheme.outlineVariant
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(onClick = open, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, stroke.copy(alpha = .45f))) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.comments_title), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Canvas(Modifier.size(16.dp)) {
                    val mid = Offset(size.width * .65f, center.y)
                    drawLine(secondary, Offset(size.width * .35f, size.height * .2f), mid, 1.5.dp.toPx(), StrokeCap.Round)
                    drawLine(secondary, mid, Offset(size.width * .35f, size.height * .8f), 1.5.dp.toPx(), StrokeCap.Round)
                }
            }
            if (first != null) Row(verticalAlignment = Alignment.CenterVertically) {
                ChannelAvatar(first.avatarUrl, first.author, 28.dp)
                val body = remember(first) {
                    if (first.html) android.text.Html.fromHtml(first.text.take(1500), android.text.Html.FROM_HTML_MODE_COMPACT).toString().trim()
                    else first.text
                }
                Text(body, Modifier.padding(start = 9.dp), style = MaterialTheme.typography.bodySmall,
                    color = secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else {
                Text(stringResource(when {
                    current?.disabled == true -> R.string.watch_preview_disabled
                    current != null -> R.string.watch_preview_empty
                    else -> R.string.watch_preview_open
                }), style = MaterialTheme.typography.bodySmall, color = secondary)
            }
        }
    }
}

@Composable
private fun RelatedVideo(video: VideoSummary, open: () -> Unit, add: ((Boolean) -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(start = 16.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.widthIn(max = 460.dp).fillMaxWidth(.42f).aspectRatio(16f / 9f).clip(RoundedCornerShape(9.dp))) {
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
            Text(video.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = videoDetails(video)
            if (info.isNotBlank()) Text(info, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (add != null && !video.membersOnly) {
            var menu by remember(video.id) { mutableStateOf(false) }
            val queueLabel = stringResource(R.string.watch_add_queue)
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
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
