package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.zzeehhqo59.yt.core.settings.PlaybackPreferences

@Composable
internal fun PlaybackGestureSettings(seconds: Int, failed: Boolean, select: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Text(stringResource(R.string.gesture_settings), style = MaterialTheme.typography.titleMedium)
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.gesture_double_tap), Modifier.weight(1f))
        Text(stringResource(R.string.gesture_seconds, seconds))
    }
    if (failed) Text(stringResource(R.string.gesture_save_failed), color = MaterialTheme.colorScheme.error)
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.gesture_double_tap)) },
        text = {
            Column {
                PlaybackPreferences.SEEK_INTERVALS.forEach { value ->
                    TextButton(onClick = { select(value); open = false }, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(selected = seconds == value, onClick = null)
                        Text(stringResource(R.string.gesture_seconds, value), Modifier.weight(1f))
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.local_cancel)) } })
    HorizontalDivider()
}
