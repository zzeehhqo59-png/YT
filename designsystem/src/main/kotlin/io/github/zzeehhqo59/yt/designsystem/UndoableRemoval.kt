package io.github.zzeehhqo59.yt.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private data class PendingRemoval(val id: String, val remove: () -> Unit)

/**
 * A staged UI removal: hide one row and allow Undo before the existing durable
 * write. Leaving the screen cancels an uncommitted removal, retaining original
 * history/checkpoint/playlist ordering. No database restore or synthetic timestamp.
 */
@Composable
fun UndoableRemovalHost(
    modifier: Modifier = Modifier,
    content: @Composable (pendingId: String?, request: (String, () -> Unit) -> Unit) -> Unit
) {
    val host = remember { SnackbarHostState() }
    var pending by remember { mutableStateOf<PendingRemoval?>(null) }
    val message = stringResource(R.string.yt_removal_pending)
    val undo = stringResource(R.string.yt_removal_undo)
    LaunchedEffect(pending) {
        val item = pending ?: return@LaunchedEffect
        val result = host.showSnackbar(message, actionLabel = undo, withDismissAction = true,
            duration = SnackbarDuration.Long)
        if (result != SnackbarResult.ActionPerformed) item.remove()
        pending = null
    }
    Box(modifier.fillMaxSize()) {
        content(pending?.id) { id, remove ->
            if (pending == null) pending = PendingRemoval(id, remove)
        }
        SnackbarHost(hostState = host, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeRemovalRow(enabled: Boolean, request: () -> Unit, content: @Composable () -> Unit) {
    val latestRequest by rememberUpdatedState(request)
    val currentEnabled by rememberUpdatedState(enabled)
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart && currentEnabled) latestRequest()
        // The host controls removal; don't dismiss if Undo is still available.
        value == SwipeToDismissBoxValue.Settled
    })
    SwipeToDismissBox(state = state, enableDismissFromStartToEnd = false, enableDismissFromEndToStart = enabled,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd) {
                Text(stringResource(R.string.yt_swipe_remove), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }) {
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) { content() }
    }
}
