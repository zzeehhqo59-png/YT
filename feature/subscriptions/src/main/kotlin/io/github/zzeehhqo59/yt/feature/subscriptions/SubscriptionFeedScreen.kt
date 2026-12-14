package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import io.github.zzeehhqo59.yt.designsystem.VideoCard
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationSettings
import io.github.zzeehhqo59.yt.engine.recommendation.rankSubscriptionShelf
import io.github.zzeehhqo59.yt.engine.recommendation.prioritizeSubscribedChannels

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionFeedScreen(snapshot: LibrarySnapshot, library: LocalLibrary, vm: SubscriptionFeedViewModel,
                           open: (VideoSummary) -> Unit, channel: (String) -> Unit, showMembers: Boolean = true, scrollRequest: Int = 0, recommendations: RecommendationSettings? = null) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var manage by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    var collapsedPx by rememberSaveable { mutableFloatStateOf(0f) }
    var headerHeight by remember { mutableFloatStateOf(0f) }
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (headerHeight <= 0f || available.y == 0f) return Offset.Zero
                val old = collapsedPx.coerceIn(0f, headerHeight)
                val next = (old - available.y).coerceIn(0f, headerHeight)
                collapsedPx = next
                return Offset(0f, old - next)
            }
        }
    }
    var handled by rememberSaveable { mutableIntStateOf(scrollRequest) }
    LaunchedEffect(scrollRequest) {
        if (handled != scrollRequest) {
            handled = scrollRequest
            collapsedPx = 0f
            list.animateScrollToItem(0)
        }
    }
    val channels = snapshot.subscriptions
    val selected = selectedId?.takeIf { id -> channels.any { it.id == id } }
    val ids = channels.filter { selected == null || it.id == selected }.map { it.id }.sorted()
    val rawFeed by vm.state.collectAsStateWithLifecycle()
    val matchingFeed = if (rawFeed.channelIds == ids) rawFeed else SubscriptionFeedState(total = ids.size, loading = ids.isNotEmpty())
    val feed = if (showMembers) matchingFeed else matchingFeed.copy(items = matchingFeed.items.filterNot { it.membersOnly })
    LifecycleStartEffect(snapshot.loaded, ids) {
        if (snapshot.loaded) vm.open(ids, prioritizeSubscribedChannels(snapshot, recommendations))
        onStopOrDispose { vm.deactivate() }
    }
    LaunchedEffect(snapshot.loaded, selected) { if (snapshot.loaded && selected == null) selectedId = null }
    LaunchedEffect(snapshot.loaded, channels.map { it.id }, feed.generation) {
        if (snapshot.loaded) vm.repairAvatars(channels, library)
    }
    fun enrich(video: VideoSummary): VideoSummary {
        val owner = channels.firstOrNull { row ->
            video.channelUrl?.trimEnd('/')?.let { url ->
                url.substringAfterLast('/') == row.id || url == row.url.trimEnd('/')
            } == true
        }
        return if (video.channelAvatarUrl.isNullOrBlank() && owner != null)
            video.copy(channelAvatarUrl = owner.avatarUrl) else video
    }
    var shelfIds by remember(ids, feed.generation) { mutableStateOf(arrayListOf<String>()) }
    var shelfGeneration by remember(ids, feed.generation) { mutableIntStateOf(-1) }
    val policy = recommendations?.let { it.enabled to it.resetAt }
    var shelfPolicy by remember { mutableStateOf(policy) }
    LaunchedEffect(feed.generation, feed.loading, feed.items.map { it.id }, policy, showMembers) {
        if (selected == null && !feed.loading && feed.items.isNotEmpty() &&
            (shelfGeneration != feed.generation || shelfIds.isEmpty() || shelfPolicy != policy ||
                shelfIds.none { id -> feed.items.any { it.id == id } })) {
            shelfIds = ArrayList(rankSubscriptionShelf(feed.items, snapshot, recommendations).map { it.id })
            shelfGeneration = feed.generation
            shelfPolicy = policy
        }
    }
    val shelf = if (selected == null) shelfIds.mapNotNull { id ->
        feed.items.firstOrNull { it.id == id }?.let(::enrich)
    } else emptyList()
    Column(Modifier.fillMaxSize().nestedScroll(connection)) {
        Layout(content = {
            Column(Modifier.fillMaxWidth().onSizeChanged { size ->
                headerHeight = size.height.toFloat()
                collapsedPx = collapsedPx.coerceIn(0f, headerHeight)
            }) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.sub_feed_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { manage = true }, enabled = snapshot.loaded) { Text(stringResource(R.string.sub_manage)) }
        }
        if (channels.isNotEmpty()) LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(channels, key = { it.id }) { row ->
                val active = selected == row.id
                Column(Modifier.width(66.dp).semantics { this.selected = active }
                    .clickable { selectedId = if (active) null else row.id },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(60.dp).then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                        contentAlignment = Alignment.Center) {
                        ChannelAvatar(row.avatarUrl, row.name, size = 54.dp)
                    }
                    Text(row.name, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (!snapshot.loaded && snapshot.error == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        snapshot.error?.let {
            Text(it, Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = library::retry) { Text(stringResource(R.string.sub_retry)) }
        }
            }
        }, modifier = Modifier.fillMaxWidth().clipToBounds()) { measurables, constraints ->
            val child = measurables.single().measure(constraints.copy(minHeight = 0))
            val offset = collapsedPx.roundToInt().coerceIn(0, child.height)
            layout(child.width, child.height - offset) { child.placeRelative(0, -offset) }
        }
        PullToRefreshBox(isRefreshing = feed.loading && feed.items.isNotEmpty(), onRefresh = { vm.refresh(prioritizeSubscribedChannels(snapshot, recommendations)) },
            modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 16.dp)) {
                if (feed.loading || feed.cached || feed.failed > 0 || (feed.scanned < ids.size && feed.scanned > 0)) item {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Text(stringResource(R.string.sub_progress, feed.scanned, ids.size), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (feed.cached) Text(stringResource(R.string.sub_cached), style = MaterialTheme.typography.bodySmall)
                        if (feed.failed > 0) {
                            Text(stringResource(R.string.sub_failed, feed.failed), color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = vm::retry, enabled = !feed.loading) { Text(stringResource(R.string.sub_retry)) }
                        }
                    }
                }
                if (feed.items.isEmpty()) item {
                    if (feed.loading) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else Text(stringResource(if (ids.isEmpty()) R.string.sub_empty else R.string.sub_no_videos), Modifier.padding(16.dp))
                }
                if (shelf.isNotEmpty()) item(key = "most-relevant-shelf") {
                    RelevantShelf(shelf, snapshot, open, channel)
                }
                items(feed.items, key = { it.id }) { video ->
                    val enriched = enrich(video)
                    VideoCard(enriched, channel) { open(enriched) }
                }
                if (feed.hasMore) item {
                    OutlinedButton(onClick = vm::more, enabled = !feed.loading,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) { Text(stringResource(R.string.sub_more)) }
                }
            }
        }
    }
    if (manage) SubscriptionManager(snapshot, library, channel) { manage = false }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun RelevantShelf(items: List<VideoSummary>, snapshot: LibrarySnapshot,
                          open: (VideoSummary) -> Unit, channel: (String) -> Unit) {
    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
    val row = rememberLazyListState()
    BoxWithConstraints(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        val cardWidth = (maxWidth * .68f).coerceAtMost(320.dp)
        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (thai) "เกี่ยวข้องที่สุด" else "Most relevant",
                Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium)
            LazyRow(state = row, contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                flingBehavior = rememberSnapFlingBehavior(row, snapPosition = SnapPosition.Start)) {
                items(items, key = { it.id }) { video ->
                    val watched = snapshot.history.firstOrNull { it.video.id == video.id }
                    val progress = watched?.takeIf { it.durationMs > 0 }?.let { it.positionMs.toFloat() / it.durationMs }
                    Box(Modifier.width(cardWidth)) {
                        VideoCard(video, channel, compact = true, progress = progress) { open(video) }
                    }
                }
            }
        }
    }
}
