package io.github.zzeehhqo59.yt.feature.home

import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
                  channel: (String) -> Unit, subscriptionAction: @Composable (ChannelSummary) -> Unit = {}) {
    val list = rememberLazyListState()
    val info = header.channel
    Column(Modifier.fillMaxSize()) {
        Surface(tonalElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = close) { Text(stringResource(R.string.channel_back)) }
                Text(info?.name ?: stringResource(R.string.channel_title), Modifier.weight(1f).padding(end = 12.dp),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        when {
            header.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            header.error != null -> Column(Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.channel_failed), style = MaterialTheme.typography.titleMedium)
                Text(header.error, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = reload) { Text(stringResource(R.string.feed_retry)) }
            }
            info != null -> FeedList(feed, list, { if (info.hasVideos) refresh() else reload() },
                more, retry, open, channel, Modifier.weight(1f)) {
                item(key = "channel-header") {
                    ChannelProfile(info, subscriptionAction)
                }
                item(key = "channel-uploads-heading") {
                    Column(Modifier.fillMaxWidth()) {
                        HorizontalDivider()
                        Text(stringResource(R.string.channel_videos), Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.titleLarge)
                        if (!info.hasVideos) Text(stringResource(R.string.channel_no_videos),
                            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelProfile(info: ChannelSummary, subscriptionAction: @Composable (ChannelSummary) -> Unit) {
    val description = info.description?.trim()?.takeIf { it.isNotEmpty() }
    val count = info.subscriberCount?.takeIf { it >= 0 }
    var aboutOpen by rememberSaveable(info.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val shareLabel = stringResource(R.string.channel_share)
    val shareUrl = info.id.takeIf { it.matches(Regex("UC[A-Za-z0-9_-]{22}")) }
        ?.let { "https://www.youtube.com/channel/" + it }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!info.bannerUrl.isNullOrBlank()) {
            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().aspectRatio(3f)
                .clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceVariant)) {
                AsyncImage(info.bannerUrl, contentDescription = null,
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ChannelAvatar(info.avatarUrl, info.name, size = 80.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(info.name, style = MaterialTheme.typography.headlineSmall, maxLines = 3,
                    overflow = TextOverflow.Ellipsis)
                count?.let {
                    Text(stringResource(R.string.channel_subscribers, NumberFormat.getIntegerInstance().format(it)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        subscriptionAction(info)
        if (description != null) {
            Surface(Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.channel_about_full), style = MaterialTheme.typography.titleSmall)
                    Text(description, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { aboutOpen = true }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text(stringResource(R.string.channel_read_more))
                    }
                }
            }
        }
        if (shareUrl != null) {
            OutlinedButton(onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareUrl)
                }
                context.startActivity(Intent.createChooser(intent, shareLabel))
            }, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Text(shareLabel)
            }
        }
    }
    if (aboutOpen && description != null) {
        AlertDialog(onDismissRequest = { aboutOpen = false },
            title = { Text(stringResource(R.string.channel_about_full)) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(info.name, style = MaterialTheme.typography.titleMedium)
                    count?.let {
                        Text(stringResource(R.string.channel_subscribers, NumberFormat.getIntegerInstance().format(it)),
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SelectionContainer { Text(description, style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = {
                TextButton(onClick = { aboutOpen = false }) { Text(stringResource(R.string.channel_about_close)) }
            })
    }
}
