package io.github.zzeehhqo59.yt.feature.home

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import io.github.zzeehhqo59.yt.core.model.ChannelPlaylist
import io.github.zzeehhqo59.yt.designsystem.VideoCard
import io.github.zzeehhqo59.yt.designsystem.PlaylistDetail
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(header: ChannelHeaderState, feed: FeedState, close: () -> Unit, reload: () -> Unit,
                  refresh: () -> Unit, more: () -> Unit, retry: () -> Unit, open: (VideoSummary) -> Unit,
                  channel: (String) -> Unit, onSearch: (() -> Unit)? = null,
                  selectTab: (String) -> Unit = {}, onShortOpen: (VideoSummary) -> Unit = open,
                  onPlaylist: (ChannelPlaylist) -> Unit = {}, closePlaylist: () -> Unit = {},
                  playPlaylist: (ChannelPlaylist) -> Unit = {}, downloadPlaylist: (ChannelPlaylist) -> Unit = {},
                  playlistProgress: (String) -> Float? = { null }, subscriptionAction: @Composable (ChannelSummary) -> Unit = {}) {
    val holder = rememberSaveableStateHolder()
    val info = header.channel
    var details by rememberSaveable(info?.id) { mutableStateOf(false) }
    val shareUrl = info?.let { safeChannelLink(it.canonicalUrl) ?: safeChannelLink(header.url) }
    BackHandler(enabled = details || header.selectedPlaylist != null) { if (details) details = false else closePlaylist() }
    Column(Modifier.fillMaxSize()) {
        ChannelToolbar(name = header.selectedPlaylist?.title ?: info?.name, details = details || header.selectedPlaylist != null,
            close = { if (details) details = false else if (header.selectedPlaylist != null) closePlaylist() else close() },
            onSearch = if (details) null else onSearch, shareUrl = shareUrl)
        if (details && info != null) {
            ChannelDetails(info, shareUrl)
            return@Column
        }
        when {
            header.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            header.error != null -> Column(Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.channel_failed), style = MaterialTheme.typography.titleMedium)
                Text(header.error, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = reload) { Text(stringResource(R.string.feed_retry)) }
            }
            info != null -> holder.SaveableStateProvider(header.tab + (header.selectedPlaylist?.id ?: "")) {
                val list = rememberLazyListState()
                if (header.selectedPlaylist != null) {
                    val playlist = header.selectedPlaylist
                    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
                    val subtitle = listOfNotNull(info.name, playlist.videoCount?.let { "$it " + if (thai) "วิดีโอ" else "videos" }).joinToString(" · ")
                    PlaylistDetail(playlist.title, subtitle, playlist.thumbnailUrl ?: feed.items.firstOrNull()?.thumbnailUrl,
                        feed.items, open, channel, playAll = { playPlaylist(playlist) }, downloadAll = { downloadPlaylist(playlist) },
                        modifier = Modifier.weight(1f), progress = playlistProgress, loading = feed.loading || feed.loadingMore,
                        hasMore = feed.next != null, onMore = more, error = feed.error?.code, retry = retry)
                } else if (header.tab == "home" || (header.tab == "playlists" && header.selectedPlaylist == null)) {
                    PullToRefreshBox(isRefreshing = header.homeLoading || header.playlistLoading, onRefresh = refresh,
                        modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(state = list, modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                            item(key = "channel-profile") { ChannelProfile(info, { details = true }, subscriptionAction) }
                            item(key = "channel-tabs") { ChannelTabs(info, header.tab, selectTab) }
                            if (header.tab == "home") {
                                for (tab in listOf("videos", "shorts", "livestreams")) {
                                    val videos = header.shelves[tab].orEmpty()
                                    if (videos.isNotEmpty()) item(key = "shelf:" + tab) {
                                        ChannelVideoShelf(tab, videos, open, onShortOpen, channel) { selectTab(tab) }
                                    }
                                }
                                if (header.playlists.isNotEmpty()) item(key = "playlist-shelf") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ShelfHeading(channelTabTitle("playlists"), { selectTab("playlists") })
                                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            items(header.playlists.take(8), key = { it.id }) { playlist ->
                                                Box(Modifier.width(220.dp)) { ChannelPlaylistCard(playlist) { onPlaylist(playlist) } }
                                            }
                                        }
                                    }
                                }
                                if (!header.homeLoading && !header.playlistLoading && header.shelves.values.all { it.isEmpty() } &&
                                    header.playlists.isEmpty() && !header.homeFailed && !header.playlistError) item {
                                    Text(stringResource(R.string.channel_no_videos), Modifier.padding(16.dp))
                                }
                            } else {
                                items(header.playlists, key = { "playlist:" + it.id }) { playlist ->
                                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                        ChannelPlaylistCard(playlist) { onPlaylist(playlist) }
                                    }
                                }
                                if (header.playlistLoaded && header.playlists.isEmpty()) item {
                                    Text(stringResource(R.string.feed_empty), Modifier.padding(16.dp))
                                }
                                if (header.playlistNext != null && !header.playlistLoading) item {
                                    OutlinedButton(onClick = more, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                                        Text(stringResource(R.string.feed_more))
                                    }
                                }
                            }
                            if (header.homeLoading || header.playlistLoading) item {
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                            }
                            if ((header.tab == "home" && header.homeFailed) || header.playlistError) item {
                                TextButton(onClick = retry) { Text(stringResource(R.string.feed_retry)) }
                            }
                        }
                    }
                } else FeedList(feed, list, refresh, more, retry, if (header.tab == "shorts") onShortOpen else open,
                    channel, Modifier.weight(1f), shortGrid = header.tab == "shorts") {
                    if (header.selectedPlaylist == null) {
                        item(key = "channel-profile") { ChannelProfile(info, { details = true }, subscriptionAction) }
                        item(key = "channel-tabs") { ChannelTabs(info, header.tab, selectTab) }
                    } else item(key = "playlist-title") {
                        Text(header.selectedPlaylist.title, Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

private val supportedTabs = listOf("videos", "shorts", "livestreams", "playlists")

@Composable
private fun ChannelToolbar(name: String?, details: Boolean, close: () -> Unit, onSearch: (() -> Unit)?, shareUrl: String?) {
    val context = LocalContext.current
    val shareLabel = stringResource(R.string.channel_v2_share)
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        ChannelIconButton("back", stringResource(R.string.channel_v2_back), close)
        if (details) Text(name ?: stringResource(R.string.channel_title), Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else Spacer(Modifier.weight(1f))
        if (onSearch != null) ChannelIconButton("search", stringResource(R.string.channel_v2_search), onSearch)
        if (shareUrl != null) Box {
            ChannelIconButton("more", stringResource(R.string.channel_v2_menu)) { expanded = true }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text(shareLabel) }, onClick = {
                    expanded = false
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareUrl)
                    }
                    context.startActivity(Intent.createChooser(intent, shareLabel))
                })
            }
        }
    }
}

@Composable
private fun ChannelIconButton(kind: String, label: String, action: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface
    IconButton(onClick = action, modifier = Modifier.semantics { contentDescription = label }) {
        Canvas(Modifier.size(24.dp)) {
            val x = size.width
            val y = size.height
            val stroke = 2.dp.toPx()
            when (kind) {
                "back" -> {
                    drawLine(color, Offset(x*.2f,y*.5f), Offset(x*.8f,y*.5f), stroke, StrokeCap.Round)
                    drawLine(color, Offset(x*.2f,y*.5f), Offset(x*.46f,y*.24f), stroke, StrokeCap.Round)
                    drawLine(color, Offset(x*.2f,y*.5f), Offset(x*.46f,y*.76f), stroke, StrokeCap.Round)
                }
                "search" -> {
                    drawCircle(color, radius = x*.27f, center = Offset(x*.42f,y*.42f), style = Stroke(stroke))
                    drawLine(color, Offset(x*.62f,y*.62f), Offset(x*.84f,y*.84f), stroke, StrokeCap.Round)
                }
                else -> listOf(.25f,.5f,.75f).forEach { drawCircle(color, x*.075f, Offset(x*.5f,y*it)) }
            }
        }
    }
}

@Composable
private fun ChannelProfile(info: ChannelSummary, openDetails: () -> Unit, subscriptionAction: @Composable (ChannelSummary) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!info.bannerUrl.isNullOrBlank()) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().aspectRatio(4f)
            .clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(info.bannerUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            ChannelAvatar(info.avatarUrl, info.name, size = 80.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(info.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (info.verified == true) {
                        val label = stringResource(R.string.channel_v2_verified)
                        Text("✓", Modifier.semantics { contentDescription = label }, style = MaterialTheme.typography.labelLarge)
                    }
                }
                info.handle?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                info.subscriberCount?.takeIf { it >= 0 }?.let {
                    Text(stringResource(R.string.channel_subscribers, NumberFormat.getIntegerInstance().format(it)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Row(Modifier.fillMaxWidth().clickable(onClick = openDetails).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            info.description?.takeIf { it.isNotBlank() }?.let {
                Text(it.trim(), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.channel_v2_more), fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium)
        }
        subscriptionAction(info)
    }
}

@Composable
private fun ChannelTabs(info: ChannelSummary, selected: String, onSelect: (String) -> Unit) {
    val tabs = listOf("home") + supportedTabs.filter { it in info.availableTabs }
    Column {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            tabs.forEach { tab ->
                val label = when (tab) {
                    "videos" -> R.string.channel_videos
                    "shorts" -> R.string.channel_v2_shorts
                    "livestreams" -> R.string.channel_v2_live
                    "playlists" -> R.string.channel_v2_playlists
                    else -> R.string.channel_v2_home
                }
                Column(Modifier.clickable { onSelect(tab) }.padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(label), Modifier.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected == tab) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected == tab) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.width(36.dp).height(3.dp).background(
                        if (selected == tab) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.Transparent))
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun ChannelDetails(info: ChannelSummary, shareUrl: String?) {
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.channel_v2_about), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        SelectionContainer { Text(info.description?.takeIf { it.isNotBlank() } ?: "—", style = MaterialTheme.typography.bodyMedium) }
        if (shareUrl != null) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.channel_v2_details), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(shareUrl.removePrefix("https://"), Modifier.fillMaxWidth().clickable { uri.openUri(shareUrl) }.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun safeChannelLink(value: String?): String? = runCatching {
    val u = java.net.URI(requireNotNull(value))
    value.takeIf { u.scheme == "https" && u.userInfo == null && u.port in listOf(-1,443) &&
        u.host in setOf("youtube.com","www.youtube.com","m.youtube.com") }
}.getOrNull()

@Composable
private fun channelTabTitle(tab: String): String = stringResource(when (tab) {
    "shorts" -> R.string.channel_v2_shorts
    "livestreams" -> R.string.channel_v2_live
    "playlists" -> R.string.channel_v2_playlists
    else -> R.string.channel_v2_featured
})

@Composable
private fun ShelfHeading(title: String, more: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = more).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text("›", style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun ChannelVideoShelf(tab: String, videos: List<VideoSummary>, open: (VideoSummary) -> Unit,
                              shortOpen: (VideoSummary) -> Unit, channel: (String) -> Unit, more: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ShelfHeading(channelTabTitle(tab), more)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(videos.take(8), key = { it.id }) { video ->
                if (tab == "shorts") Box(Modifier.width(116.dp)) { ChannelShortTile(video) { shortOpen(video) } }
                else Box(Modifier.width(232.dp)) { VideoCard(video, channel, compact = true) { open(video) } }
            }
        }
    }
}

@Composable
internal fun ChannelShortTile(video: VideoSummary, open: () -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(MaterialTheme.shapes.medium)
        .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = open)) {
        AsyncImage(video.thumbnailUrl, contentDescription = video.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.45f)
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .88f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(video.title, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            video.viewCount?.takeIf { it >= 0 }?.let {
                val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
                Text(NumberFormat.getIntegerInstance().format(it) + if (thai) " ครั้ง" else " views",
                    style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
    }
}

@Composable
private fun ChannelPlaylistCard(playlist: ChannelPlaylist, open: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = open), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(playlist.thumbnailUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            playlist.videoCount?.let { count ->
                Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp), color = Color.Black.copy(alpha = .8f),
                    shape = MaterialTheme.shapes.small) {
                    Text(NumberFormat.getIntegerInstance().format(count) + " ▷", Modifier.padding(6.dp),
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Text(playlist.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
