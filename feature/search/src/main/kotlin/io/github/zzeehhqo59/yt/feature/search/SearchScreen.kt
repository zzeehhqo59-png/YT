package io.github.zzeehhqo59.yt.feature.search

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.engine.extractor_api.FailureKind

@Composable
fun SearchScreen(state: SearchUiState, edit: (String) -> Unit, submit: () -> Unit,
                 loadMore: () -> Unit, retry: () -> Unit) {
    val focus = LocalFocusManager.current
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = state.items.firstOrNull { it.id == selectedId }
    if (selected != null) {
        AlertDialog(
            onDismissRequest = { selectedId = null },
            title = { Text(selected.title) },
            text = { Text(selected.channelName + "\n" + stringResource(R.string.search_playback_pending)) },
            confirmButton = { TextButton(onClick = { selectedId = null }) { Text(stringResource(R.string.search_close)) } }
        )
    }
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
                if (state.submitted.isEmpty()) item {
                    Text(stringResource(R.string.search_idle), Modifier.padding(20.dp))
                } else if (state.items.isEmpty() && state.error == null) item {
                    Text(stringResource(R.string.search_empty), Modifier.padding(20.dp))
                }
                items(state.items, key = { it.id }) { video -> VideoResultCard(video) { selectedId = video.id } }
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
