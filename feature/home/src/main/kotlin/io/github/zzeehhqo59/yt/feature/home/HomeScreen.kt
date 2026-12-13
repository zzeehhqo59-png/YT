package io.github.zzeehhqo59.yt.feature.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@Composable
fun HomeScreen(state: FeedState, select: (BrowseTopic, Boolean) -> Unit, refresh: () -> Unit,
               more: () -> Unit, retry: () -> Unit, open: (VideoSummary) -> Unit, channel: (String) -> Unit,
               personalized: Boolean = false, scrollRequest: Int = 0) {
    var topic by rememberSaveable { mutableStateOf(BrowseTopic.DISCOVER.name) }
    val thai = LocalConfiguration.current.locales[0].language == "th"
    LaunchedEffect(topic, thai) { select(BrowseTopic.valueOf(topic), thai) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrowseTopic.entries.forEach { value ->
                val label = when(value) {
                    BrowseTopic.DISCOVER -> R.string.topic_discover
                    BrowseTopic.MUSIC -> R.string.topic_music
                    BrowseTopic.TECH -> R.string.topic_tech
                    BrowseTopic.FOOD -> R.string.topic_food
                    BrowseTopic.TRAVEL -> R.string.topic_travel
                    BrowseTopic.GAMING -> R.string.topic_gaming
                }
                FilterChip(selected = topic == value.name, onClick = { topic = value.name }, label = { Text(stringResource(label)) })
            }
        }
        key(topic) {
            val topicList = rememberLazyListState()
            var handled by rememberSaveable { mutableIntStateOf(scrollRequest) }
            LaunchedEffect(scrollRequest) {
                if (handled != scrollRequest) {
                    handled = scrollRequest
                    topicList.animateScrollToItem(0)
                }
            }
            FeedList(state, topicList, refresh, more, retry, open, channel, Modifier.weight(1f)) {
                item {
                    Text(stringResource(if (personalized && topic == BrowseTopic.DISCOVER.name) R.string.feed_personalized else R.string.feed_discovery), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
