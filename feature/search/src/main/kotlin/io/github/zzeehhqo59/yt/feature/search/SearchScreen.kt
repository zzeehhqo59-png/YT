package io.github.zzeehhqo59.yt.feature.search

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

@Composable
fun SearchScreen(state: SearchUiState, edit: (String) -> Unit, submit: () -> Unit,
                 loadMore: () -> Unit, retry: () -> Unit, onVideoOpen: (VideoSummary) -> Unit, onChannelOpen: (String) -> Unit,
                 recent: List<String> = emptyList(), removeRecent: (String) -> Unit = {}, clearRecent: () -> Unit = {}) {
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.input, onValueChange = edit, modifier = Modifier.weight(1f),
                label = { Text(stringResource(R.string.search_hint)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); submit() })
            )
            Button(enabled = state.input.isNotBlank(), onClick = { focus.clearFocus(); submit() }) {
                Text(stringResource(R.string.search_go))
            }
        }
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 12.dp)) {
                if (state.input.isBlank() && recent.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.recent_searches), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = clearRecent) { Text(stringResource(R.string.recent_clear)) }
                        }
                    }
                    items(recent, key = { "recent:" + it }) { query ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { edit(query); focus.clearFocus(); submit() }, modifier = Modifier.weight(1f)) {
                                Text(query, modifier = Modifier.fillMaxWidth(), maxLines = 2)
                            }
                            TextButton(onClick = { removeRecent(query) }) { Text(stringResource(R.string.recent_remove)) }
                        }
                    }
                }
                if (state.submitted.isEmpty() && (recent.isEmpty() || state.input.isNotBlank())) item {
                    Text(stringResource(R.string.search_idle), Modifier.padding(20.dp))
                } else if (state.submitted.isNotEmpty() && state.items.isEmpty() && state.error == null) item {
                    Text(stringResource(R.string.search_empty), Modifier.padding(20.dp))
                }
                items(state.items, key = { it.id }) { video -> VideoCard(video, onChannelOpen) { focus.clearFocus(); onVideoOpen(video) } }
                state.error?.let { error ->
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
                if (state.next != null && state.error == null) item {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        if (state.loadingMore) CircularProgressIndicator()
                        else OutlinedButton(onClick = loadMore) { Text(stringResource(R.string.search_more)) }
                    }
                }
            }
        }
    }
}
