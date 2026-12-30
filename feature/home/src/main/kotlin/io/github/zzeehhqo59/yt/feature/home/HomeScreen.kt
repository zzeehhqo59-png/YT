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
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.zzeehhqo59.yt.core.model.VideoSummary

@Composable
fun HomeScreen(state: FeedState, select: (BrowseTopic, Boolean) -> Unit, refresh: () -> Unit,
               more: () -> Unit, retry: () -> Unit, open: (VideoSummary) -> Unit, channel: (String) -> Unit,
               personalized: Boolean = false, scrollRequest: Int = 0,
               hiddenTopics: Set<String> = emptySet(), onLeave: () -> Unit = {}) {
    var topic by rememberSaveable { mutableStateOf(BrowseTopic.HOME.name) }
    val effectiveTopic = if (topic in hiddenTopics) BrowseTopic.HOME.name else topic
    val latestOnLeave by rememberUpdatedState(onLeave)
    val thai = LocalConfiguration.current.locales[0].language == "th"
    LaunchedEffect(effectiveTopic) { topic = effectiveTopic }
    LifecycleStartEffect(effectiveTopic, thai) {
        select(BrowseTopic.valueOf(effectiveTopic), thai)
        onStopOrDispose { latestOnLeave() }
    }
    val expectedKey = effectiveTopic + if (thai) ":th" else ":en"
    val visibleState = if (state.feedKey == expectedKey) state else FeedState(loading = true)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrowseTopic.entries.filter { it == BrowseTopic.HOME || it.name !in hiddenTopics }.forEach { value ->
                val label = when(value) {
                    BrowseTopic.HOME -> R.string.home_title
                    BrowseTopic.DISCOVER -> R.string.topic_discover
                    BrowseTopic.MUSIC -> R.string.topic_music
                    BrowseTopic.TECH -> R.string.topic_tech
                    BrowseTopic.FOOD -> R.string.topic_food
                    BrowseTopic.TRAVEL -> R.string.topic_travel
                    BrowseTopic.GAMING -> R.string.topic_gaming
                }
                FilterChip(selected = effectiveTopic == value.name, onClick = { topic = value.name }, label = { Text(stringResource(label)) })
            }
        }
        key(effectiveTopic) {
            val topicList = rememberLazyListState()
            var handled by rememberSaveable { mutableIntStateOf(scrollRequest) }
            LaunchedEffect(scrollRequest) {
                if (handled != scrollRequest) {
                    handled = scrollRequest
                    topicList.animateScrollToItem(0)
                }
            }
            val emptyMessage = if (effectiveTopic != BrowseTopic.HOME.name) null else if (personalized) {
                if (thai) "ยังไม่มีคลิปแนะนำจากความสนใจ ลองค้นหา ดูวิดีโอ หรือติดตามช่อง"
                else "No interest-based recommendations yet. Search, watch, or subscribe to channels."
            } else {
                if (thai) "เปิดการเรียนรู้ในตั้งค่าการแนะนำวิดีโอ หรือเลือกหมวดหมู่อื่นเพื่อดูคลิป"
                else "Enable learning in recommendation settings, or choose another topic to browse."
            }
            FeedList(visibleState, topicList, refresh, more, retry, open, channel, Modifier.weight(1f), emptyMessage = emptyMessage) {
                item {
                    Text(if (effectiveTopic == BrowseTopic.HOME.name) {
                        if (personalized) stringResource(R.string.feed_personalized)
                        else if (thai) "เปิดการเรียนรู้เพื่อรับคำแนะนำ" else "Enable learning for recommendations"
                    } else stringResource(R.string.feed_discovery), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
