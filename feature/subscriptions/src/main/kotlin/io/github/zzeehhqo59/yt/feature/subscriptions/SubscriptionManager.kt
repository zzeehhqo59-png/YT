package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.*
import io.github.zzeehhqo59.yt.designsystem.ChannelAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SubscriptionManager(snapshot: LibrarySnapshot, library: LocalLibrary,
                                 open: (String) -> Unit, close: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    val pending = snapshot.subscriptions.firstOrNull { it.id == pendingId }
    val filtered = snapshot.subscriptions.filter { it.name.contains(query.trim(), ignoreCase = true) }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.sub_manage_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text(stringResource(R.string.sub_done)) }
            }
            OutlinedTextField(query, { query = it.take(200) }, Modifier.fillMaxWidth(),
                singleLine = true, label = { Text(stringResource(R.string.sub_search_channels)) })
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                if (filtered.isEmpty()) item {
                    Text(stringResource(if (snapshot.subscriptions.isEmpty()) R.string.sub_empty else R.string.sub_no_matching_channels),
                        Modifier.padding(vertical = 20.dp))
                }
                items(filtered, key = { it.id }) { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ChannelAvatar(row.avatarUrl, row.name) { close(); open(row.url) }
                        Text(row.name, Modifier.weight(1f).clickable { close(); open(row.url) },
                            style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { pendingId = row.id }) { Text(stringResource(R.string.sub_unsubscribe)) }
                    }
                }
            }
        }
    }
    if (pending != null) AlertDialog(onDismissRequest = { pendingId = null },
        title = { Text(stringResource(R.string.sub_unsubscribe)) },
        text = { Text(pending.name) },
        confirmButton = { TextButton(onClick = { library.unsubscribe(pending.id); pendingId = null }) {
            Text(stringResource(R.string.sub_unsubscribe))
        } }, dismissButton = { TextButton(onClick = { pendingId = null }) { Text(stringResource(R.string.sub_cancel)) } })
}
