package io.github.zzeehhqo59.yt.feature.search

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.VideoCard

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(state: SearchUiState, edit: (String) -> Unit, submit: () -> Unit,
                 loadMore: () -> Unit, retry: () -> Unit, onVideoOpen: (VideoSummary) -> Unit, onChannelOpen: (String) -> Unit,
                 recent: List<String> = emptyList(), removeRecent: (String) -> Unit = {}, clearRecent: () -> Unit = {}) {
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
    pendingDelete?.let { query ->
        AlertDialog(onDismissRequest = { pendingDelete = null }, shape = MaterialTheme.shapes.extraLarge,
            title = { Text(query) }, text = { Text(if (thai) "นำออกจากประวัติการค้นหาใช่ไหม" else "Remove from search history?") },
            confirmButton = { TextButton(onClick = { pendingDelete = null; removeRecent(query) }) { Text(if (thai) "ลบ" else "Remove") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(if (thai) "ยกเลิก" else "Cancel") } })
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    val list = rememberLazyListState()
    val editing = state.input.trim() != state.submitted || state.submitted.isEmpty()
    LaunchedEffect(Unit) { if (state.input.isBlank() && state.submitted.isEmpty()) { requester.requestFocus(); keyboard?.show() } }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.input, onValueChange = edit, modifier = Modifier.weight(1f).focusRequester(requester),
                shape = MaterialTheme.shapes.extraLarge,
                trailingIcon = if (state.input.isNotEmpty()) { { TextButton(onClick = { edit(""); requester.requestFocus(); keyboard?.show() }) { Text("×", Modifier.semantics { contentDescription = "Clear search" }, style = MaterialTheme.typography.titleLarge) } } } else null,
                label = { Text(stringResource(R.string.search_hint)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); submit() })
            )
            Button(enabled = state.input.isNotBlank(), onClick = { focus.clearFocus(); submit() }) {
                Text(stringResource(R.string.search_go))
            }
        }
        if (!editing && state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)) {
                if (editing && state.input.isBlank() && recent.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.recent_searches), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = clearRecent) { Text(stringResource(R.string.recent_clear)) }
                        }
                    }
                    items(recent, key = { "recent:" + it }) { query ->
                        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                            Text(query, Modifier.fillMaxWidth().combinedClickable(
                                onClick = { edit(query); focus.clearFocus(); keyboard?.hide(); submit() },
                                onLongClick = { pendingDelete = query },
                                onLongClickLabel = stringResource(R.string.recent_remove)
                            ).padding(horizontal = 12.dp, vertical = 16.dp), maxLines = 2)
                        }
                    }
                }
                if (editing && state.input.isNotBlank()) {
                    val query = state.input.trim()
                    val suggestions = (state.suggestions + recent.filter { it.contains(query, ignoreCase = true) })
                        .filter { it.isNotBlank() }.distinct().take(10)
                    items(suggestions, key = { "suggestion:" + it }) { suggestion ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(suggestion, Modifier.weight(1f).combinedClickable(
                                onClick = { edit(suggestion); focus.clearFocus(); keyboard?.hide(); submit() },
                                onLongClick = if (suggestion in recent) ({ pendingDelete = suggestion }) else null
                            ).padding(horizontal = 12.dp, vertical = 16.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { edit(suggestion); requester.requestFocus(); keyboard?.show() }) {
                                Text("↖")
                            }
                        }
                    }
                }
                if (editing && state.suggestions.isEmpty() && state.input.isNotBlank()) item {
                    Text(stringResource(R.string.search_idle), Modifier.padding(20.dp))
                }
                if (!editing && state.submitted.isEmpty() && (recent.isEmpty() || state.input.isNotBlank())) item {
                    Text(stringResource(R.string.search_idle), Modifier.padding(20.dp))
                } else if (!editing && state.submitted.isNotEmpty() && state.items.isEmpty() && state.error == null) item {
                    Text(stringResource(R.string.search_empty), Modifier.padding(20.dp))
                }
                if (!editing) items(state.items, key = { it.id }) { video -> VideoCard(video, onChannelOpen) { focus.clearFocus(); onVideoOpen(video) } }
                if (!editing) state.error?.let { error ->
                    item {
                        val message = when (error.kind) {
                            FailureKind.NETWORK -> R.string.search_network_error
                            FailureKind.RATE_LIMITED -> R.string.search_rate_error
                            FailureKind.EXPIRED_PAGE -> R.string.search_page_error
                            FailureKind.PROVIDER -> R.string.search_provider_error
                        }
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(message), color = MaterialTheme.colorScheme.error)
                            Text(error.code + " · " + error.traceId.take(8), style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = retry) { Text(stringResource(R.string.search_retry)) }
                        }
                    }
                }
                if (!editing && state.next != null && state.error == null) item {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        if (state.loadingMore) CircularProgressIndicator()
                        else OutlinedButton(onClick = loadMore) { Text(stringResource(R.string.search_more)) }
                    }
                }
            }
        }
    }
}
