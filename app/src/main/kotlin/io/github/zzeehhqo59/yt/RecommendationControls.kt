package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationStore

@Composable
internal fun RecommendationControls(store: RecommendationStore) {
    val settings by store.state.collectAsStateWithLifecycle()
    val failed by store.failed.collectAsStateWithLifecycle()
    var reset by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf<String?>(null) }
    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
    HorizontalDivider()
    Text(stringResource(R.string.rec_title), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.rec_enabled), Modifier.weight(1f))
        Switch(checked = settings?.enabled == true, enabled = settings != null, onCheckedChange = store::setEnabled)
    }
    Text(if (thai) "ข้อมูลเรียนรู้อยู่ในเครื่องและแยกจากประวัติ ปิดเพื่อหยุดเรียนรู้และใช้คำแนะนำทั่วไป โดยไม่ล้างข้อมูลที่เรียนรู้ไว้" else "Learning stays on this device, separately from history. Turn it off to stop learning and use general recommendations without erasing existing learned data.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedButton(onClick = { reset = true }, enabled = settings != null, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.rec_reset))
    }
    HorizontalDivider()
    Text(if (thai) "การจัดการเนื้อหาที่ไม่สนใจ" else "Content exclusions", style = MaterialTheme.typography.titleMedium)
    val hidden = settings?.hidden?.size ?: 0
    val blocked = settings?.blocked?.size ?: 0
    OutlinedButton(onClick = { restore = "hidden" }, enabled = hidden > 0, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "คืนคลิปที่ซ่อน ($hidden)" else "Restore hidden videos ($hidden)")
    }
    OutlinedButton(onClick = { restore = "blocked" }, enabled = blocked > 0, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "ล้างช่องที่บล็อก" else "Clear blocked channels")
    }
    Text(if (thai) "คืนการแสดงผลโดยไม่ล้างคะแนนความสนใจหรือประวัติ" else "Restore visibility without erasing learned interests or history.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    restore?.let { kind ->
        AlertDialog(onDismissRequest = { restore = null },
            title = { Text(if (thai) "คืนการแสดงผล?" else "Restore visibility?") },
            text = { Text(if (thai) "ยกเลิกการซ่อนหรือบล็อกทั้งหมดในหมวดที่เลือก" else "Remove all exclusions of the selected type.") },
            confirmButton = { TextButton(onClick = {
                if (kind == "hidden") store.clearHiddenVideos() else store.clearBlockedChannels()
                restore = null
            }) { Text(if (thai) "คืนค่า" else "Restore") } },
            dismissButton = { TextButton(onClick = { restore = null }) { Text(stringResource(R.string.local_cancel)) } })
    }
    if (failed) Text(stringResource(R.string.rec_failed), color = MaterialTheme.colorScheme.error)
    if (reset) AlertDialog(onDismissRequest = { reset = false },
        title = { Text(stringResource(R.string.rec_reset)) },
        text = { Text(stringResource(R.string.rec_reset_confirm)) },
        confirmButton = { TextButton(onClick = { store.resetLearning(); reset = false }) { Text(stringResource(R.string.rec_reset)) } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text(stringResource(R.string.local_cancel)) } })
}
