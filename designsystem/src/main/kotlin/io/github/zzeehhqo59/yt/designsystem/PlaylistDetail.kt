package io.github.zzeehhqo59.yt.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import java.text.NumberFormat

@Composable
fun PlaylistDetail(title: String, subtitle: String, cover: String?, videos: List<VideoSummary>,
                   open: (VideoSummary) -> Unit, channel: (String) -> Unit,
                   playAll: () -> Unit, downloadAll: () -> Unit,
                   modifier: Modifier = Modifier,
                   progress: (String) -> Float? = { null },
                   rowActions: (VideoSummary) -> List<VideoCardAction> = { emptyList() },
                   loading: Boolean = false, hasMore: Boolean = false, onMore: () -> Unit = {},
                   error: String? = null, retry: () -> Unit = {},
                   swipeRemove: ((VideoSummary) -> Unit)? = null) {
    val thai = LocalConfiguration.current.locales[0].language == "th"
    var filter by rememberSaveable(title) { mutableIntStateOf(0) }
    val visible = when (filter) { 1 -> videos.filterNot { it.isShort }; 2 -> videos.filter { it.isShort }; else -> videos }
    val list = rememberLazyListState()
    UndoableRemovalHost(modifier) { pendingId, requestRemoval ->
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "playlist-detail-header") {
            Box(Modifier.fillMaxWidth()) {
                val base = MaterialTheme.colorScheme.surface
                AsyncImage(cover, contentDescription = null, modifier = Modifier.matchParentSize().blur(36.dp),
                    contentScale = ContentScale.Crop, alpha = .45f)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(base.copy(alpha = .42f), base))))
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PlaylistCover(cover, Modifier.widthIn(max = 640.dp).fillMaxWidth().aspectRatio(16f / 9f))
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineSmall)
                        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = playAll, enabled = videos.isNotEmpty(), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text(if (thai) "▶  เล่นทั้งหมด" else "▶  Play all")
                        }
                        val label = if (thai) "ดาวน์โหลดเพลย์ลิสต์" else "Download playlist"
                        FilledTonalIconButton(onClick = downloadAll, enabled = videos.isNotEmpty(),
                            modifier = Modifier.size(48.dp).semantics { contentDescription = label }) {
                            Text("↓", style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
        }
        item(key = "playlist-detail-filters") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(if (thai) "ทั้งหมด" else "All", if (thai) "วิดีโอ" else "Videos", "Shorts").forEachIndexed { i, label ->
                    FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(label) })
                }
            }
        }
        items(visible.distinctBy { it.id }.filterNot { it.id == pendingId }, key = { it.id }) { video ->
            if (swipeRemove == null) CompactPlaylistRow(video, { open(video) }, channel, progress(video.id), rowActions(video))
            else SwipeRemovalRow(enabled = pendingId == null, request = {
                requestRemoval(video.id) { swipeRemove(video) }
            }) { CompactPlaylistRow(video, { open(video) }, channel, progress(video.id), rowActions(video)) }
        }
        if (visible.isEmpty() && !loading) item {
            Text(if (thai) "ไม่พบวิดีโอ" else "No videos", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (loading) item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        error?.let { message -> item {
            Column(Modifier.padding(16.dp)) {
                Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = retry) { Text(if (thai) "ลองอีกครั้ง" else "Retry") }
            }
        } }
        if (hasMore && !loading && error == null) item {
            OutlinedButton(onClick = onMore, Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(if (thai) "โหลดเพิ่มเติม" else "Load more")
            }
        }
    }
    }
}

@Composable
fun CompactPlaylistRow(video: VideoSummary, open: () -> Unit, channel: (String) -> Unit,
                       progress: Float? = null, extra: List<VideoCardAction> = emptyList()) {
    val thai = LocalConfiguration.current.locales[0].language == "th"
    var menu by remember(video.id) { mutableStateOf(false) }
    val actions = LocalVideoCardActions.current(video) + extra
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top) {
        Box(Modifier.widthIn(max = 180.dp).weight(.42f).aspectRatio(16f / 9f)
            .clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = open)) {
            AsyncImage(video.thumbnailUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            video.durationSeconds?.takeIf { it > 0 }?.let { duration ->
                val h = duration / 3600
                val m = duration % 3600 / 60
                val sec = duration % 60
                val label = if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
                Surface(Modifier.align(Alignment.BottomEnd).padding(4.dp), color = Color.Black.copy(alpha = .82f),
                    shape = MaterialTheme.shapes.extraSmall) {
                    Text(label, Modifier.padding(horizontal = 4.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmall)
                }
            }
            progress?.takeIf { it > 0 }?.let { p ->
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = .35f))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        Column(Modifier.weight(.58f).clickable(onClick = open), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(video.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val views = video.viewCount?.takeIf { it >= 0 }?.let { NumberFormat.getIntegerInstance().format(it) + if (thai) " ครั้ง" else " views" }
            val details = listOfNotNull(views, video.publishedLabel).joinToString(" · ")
            if (details.isNotBlank()) Text(details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
                Text("⋮", Modifier.semantics { contentDescription = if (thai) "ตัวเลือกเพิ่มเติม" else "More options" },
                    style = MaterialTheme.typography.titleLarge)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text(if (thai) "เล่น" else "Play") }, onClick = { menu = false; open() })
                video.channelUrl?.let { url ->
                    DropdownMenuItem(text = { Text(if (thai) "ไปที่ช่อง" else "Open channel") }, onClick = { menu = false; channel(url) })
                }
                actions.forEach { action ->
                    DropdownMenuItem(text = { Text(action.label) }, enabled = action.enabled, onClick = { menu = false; action.run() })
                }
            }
        }
    }
}
