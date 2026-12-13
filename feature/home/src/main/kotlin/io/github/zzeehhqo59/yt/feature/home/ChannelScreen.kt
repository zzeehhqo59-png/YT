package io.github.zzeehhqo59.yt.feature.home

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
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

@Composable
fun ChannelScreen(header: ChannelHeaderState, feed: FeedState, close: () -> Unit, reload: () -> Unit,
                  refresh: () -> Unit, more: () -> Unit, retry: () -> Unit, open: (VideoSummary) -> Unit,
                  channel: (String) -> Unit, onSearch: (() -> Unit)? = null,
                  selectTab: (String) -> Unit = {}, subscriptionAction: @Composable (ChannelSummary) -> Unit = {}) {
    val list = rememberLazyListState()
    val info = header.channel
    var details by rememberSaveable(info?.id) { mutableStateOf(false) }
    val shareUrl = info?.let { safeChannelLink(it.canonicalUrl) ?: safeChannelLink(header.url) }
    BackHandler(enabled = details) { details = false }
    Column(Modifier.fillMaxSize()) {
        ChannelToolbar(name = info?.name, details = details, close = { if (details) details = false else close() },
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
            info != null -> FeedList(feed, list, { if (info.availableTabs.any { it in supportedTabs }) refresh() else reload() },
                more, retry, open, channel, Modifier.weight(1f)) {
                item(key = "channel-profile") {
                    ChannelProfile(info, { details = true }, subscriptionAction)
                }
                item(key = "channel-tabs") {
                    ChannelTabs(info, header.tab, selectTab)
                }
                if (header.tab == "home" && info.availableTabs.any { it in supportedTabs }) item(key = "channel-featured") {
                    Text(stringResource(R.string.channel_v2_featured), Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.titleMedium)
                }
                if (info.availableTabs.none { it in supportedTabs }) item(key = "channel-no-content") {
                    Text(stringResource(R.string.channel_no_videos), Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private val supportedTabs = listOf("videos", "shorts", "livestreams")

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
