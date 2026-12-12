package io.github.zzeehhqo59.yt.feature.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.model.ChannelSummary
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar

@Composable
fun ChannelScreen(header: ChannelHeaderState, feed: FeedState, close: () -> Unit, reload: () -> Unit,
                  refresh: () -> Unit, more: () -> Unit, retry: () -> Unit, open: (VideoSummary) -> Unit,
                  channel: (String) -> Unit, subscriptionAction: @Composable (ChannelSummary) -> Unit = {}) {
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close) { Text(stringResource(R.string.channel_back)) }
            Text(header.channel?.name ?: stringResource(R.string.channel_title), style = MaterialTheme.typography.titleMedium)
        }
        val info = header.channel
        when {
            header.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            header.error != null -> Column(Modifier.padding(20.dp)) {
                Text(stringResource(R.string.channel_failed))
                Text(header.error)
                TextButton(onClick = reload) { Text(stringResource(R.string.feed_retry)) }
            }
            info != null -> FeedList(feed, list, { if (info.hasVideos) refresh() else reload() }, more, retry, open, channel) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!info.bannerUrl.isNullOrBlank()) AsyncImage(info.bannerUrl, contentDescription = null,
                            modifier = Modifier.fillMaxWidth().height(116.dp), contentScale = ContentScale.Crop)
                        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            ChannelAvatar(info.avatarUrl, info.name)
                            Column(Modifier.weight(1f)) {
                                Text(info.name, style = MaterialTheme.typography.headlineSmall)
                                info.subscriberCount?.let { Text(stringResource(R.string.channel_subscribers, java.text.NumberFormat.getIntegerInstance().format(it))) }
                            }
                        }
                        subscriptionAction(info)
                        info.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, Modifier.padding(horizontal = 16.dp), maxLines = 4, style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider()
                        Text(stringResource(R.string.channel_videos), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
                        if (!info.hasVideos) Text(stringResource(R.string.channel_no_videos), Modifier.padding(16.dp))
                    }
                }
            }
        }
    }
}
