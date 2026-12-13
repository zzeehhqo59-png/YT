package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.database.*

@Composable
internal fun GroupManager(snapshot: LibrarySnapshot, library: LocalLibrary, close: () -> Unit) {
    var editing by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<SubscriptionGroup?>(null) }
    var deleting by remember { mutableStateOf<SubscriptionGroup?>(null) }
    if (editing) {
        GroupEditor(target, snapshot.subscriptions, { editing = false }) { name, ids ->
            library.saveGroup(target?.group?.id, name, ids); editing = false
        }
    } else if (deleting == null) AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.sub_groups)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Button(onClick = { target = null; editing = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.sub_create))
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(snapshot.groups, key = { it.group.id }) { item ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(item.group.name, style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.sub_member_count, item.members.size), style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = { target = item; editing = true }) { Text(stringResource(R.string.sub_edit)) }
                                TextButton(onClick = { deleting = item }) { Text(stringResource(R.string.sub_delete)) }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.sub_done)) } })
    deleting?.let { item ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.sub_delete)) },
            text = { Text(stringResource(R.string.sub_delete_confirm, item.group.name)) },
            confirmButton = { TextButton(onClick = { library.deleteGroup(item.group.id); deleting = null }) { Text(stringResource(R.string.sub_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.sub_cancel)) } })
    }
}

@Composable
private fun GroupEditor(group: SubscriptionGroup?, subscriptions: List<SubscriptionRow>, close: () -> Unit,
                        save: (String, Set<String>) -> Unit) {
    var name by remember { mutableStateOf(group?.group?.name.orEmpty()) }
    var selected by remember { mutableStateOf(group?.channelIds.orEmpty()) }
    AlertDialog(onDismissRequest = close,
        title = { Text(stringResource(if (group == null) R.string.sub_create else R.string.sub_edit)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(100) }, singleLine = true,
                    label = { Text(stringResource(R.string.sub_name)) })
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(subscriptions, key = { it.id }) { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = item.id in selected, onCheckedChange = {
                                selected = if (it) selected + item.id else selected - item.id
                            })
                            Text(item.name, Modifier.weight(1f))
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { save(name, selected) }) { Text(stringResource(R.string.sub_save)) } },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.sub_cancel)) } })
}
