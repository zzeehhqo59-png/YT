package io.github.zzeehhqo59.yt.feature.watch

import io.github.zzeehhqo59.yt.designsystem.LoadingCommentPlaceholders
import android.text.Html
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.model.VideoComment
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(videoId: String, vm: CommentsViewModel, close: () -> Unit) {
    val state by vm.state.collectAsState()
    LaunchedEffect(videoId) { vm.open(videoId) }
    DisposableEffect(videoId) { onDispose { vm.close() } }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.82f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.parent != null) TextButton(onClick = vm::back) { Text(stringResource(R.string.comments_back)) }
                Text(stringResource(if (state.parent == null) R.string.comments_title else R.string.comments_replies),
                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text(stringResource(R.string.watch_done)) }
            }
            HorizontalDivider()
            key(state.parent?.id) {
                val list = rememberLazyListState()
                val nearEnd by remember(list) {
                    derivedStateOf {
                        val info = list.layoutInfo
                        info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 2
                    }
                }
                LaunchedEffect(nearEnd, state.next, state.loading, state.error) {
                    if (nearEnd && state.next != null && !state.loading && state.error == null) vm.more()
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list,
                    contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    state.parent?.let { parent -> item(key = "parent") {
                        CommentRow(parent, false, vm::replies)
                        HorizontalDivider(Modifier.padding(top = 12.dp))
                    } }
                    items(state.items, key = { "comment:" + it.id }) { comment ->
                        CommentRow(comment, state.parent == null, vm::replies)
                    }
                    if (state.loading || state.videoId != videoId) item {
                        if (state.items.isEmpty() || state.videoId != videoId) LoadingCommentPlaceholders()
                        else Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else if (state.error != null) item {
                        Text(stringResource(R.string.comments_failed), color = MaterialTheme.colorScheme.error)
                        Text(state.error.orEmpty(), style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = vm::retry) { Text(stringResource(R.string.comments_retry)) }
                    } else if (state.items.isEmpty()) item {
                        Text(stringResource(if (state.disabled) R.string.comments_disabled else R.string.comments_empty))
                    } else if (state.next != null) item {
                        OutlinedButton(onClick = vm::more, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.comments_more))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: VideoComment, showReplies: Boolean, replies: (VideoComment) -> Unit) {
    val message = remember(comment.text, comment.html) {
        if (comment.html) Html.fromHtml(comment.text, Html.FROM_HTML_MODE_LEGACY).toString() else comment.text
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ChannelAvatar(comment.avatarUrl, comment.author, size = 36.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            if (comment.pinned) Text(stringResource(R.string.comments_pinned), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(comment.author.ifBlank { stringResource(R.string.comments_unknown_author) },
                    Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                comment.posted?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            SelectionContainer { Text(message, style = MaterialTheme.typography.bodyMedium) }
            comment.likes?.let { Text(stringResource(R.string.comments_likes, NumberFormat.getIntegerInstance().format(it)),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (showReplies && comment.replies != null) TextButton(onClick = { replies(comment) }, contentPadding = PaddingValues(0.dp)) {
                Text(comment.replyCount?.let { stringResource(R.string.comments_reply_count, it) }
                    ?: stringResource(R.string.comments_replies))
            }
        }
    }
}
