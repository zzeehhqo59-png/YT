package io.github.zzeehhqo59.yt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.os.Build
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.designsystem.PlaylistCover
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.NumberFormat

internal fun preferredOfflineChoice(choices: List<OfflineChoice>, preferred: Int): OfflineChoice? {
    if (preferred == 0) return choices.firstOrNull { it.audioOnly }
    return choices.filter { !it.audioOnly && (it.height ?: Int.MAX_VALUE) <= preferred }.maxByOrNull { it.height ?: 0 }
        ?: choices.filterNot { it.audioOnly }.minByOrNull { it.height ?: Int.MAX_VALUE }
}

@Composable
internal fun OfflineChoiceDialog(videos: List<VideoSummary>, store: OfflineStore, close: () -> Unit,
                                 queued: (Int) -> Unit) {
    val thai = LocalConfiguration.current.locales[0].language == "th"
    val wifi by store.wifiOnly.collectAsStateWithLifecycle()
    val folder by store.recoveryFolder.collectAsStateWithLifecycle()
    val protected = folder != null && store.hasRecoveryFolder()
    val scope = rememberCoroutineScope()
    val valid = remember(videos) { videos.distinctBy { it.id }.filterNot { it.membersOnly } }
    var choices by remember(videos) { mutableStateOf(emptyList<OfflineChoice>()) }
    var selected by remember(videos) { mutableStateOf<OfflineChoice?>(null) }
    var loading by remember(videos) { mutableStateOf(true) }
    var busy by remember(videos) { mutableStateOf(false) }
    var error by remember(videos) { mutableStateOf(false) }
    var folderError by remember { mutableStateOf(false) }
    var retry by remember(videos) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val permissionPrefs = remember(context) { context.getSharedPreferences("yt_download_notifications", android.content.Context.MODE_PRIVATE) }
    fun canNotify() = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    var notificationAllowed by remember { mutableStateOf(canNotify()) }
    var pendingChoice by remember { mutableStateOf<OfflineChoice?>(null) }
    fun submit(choice: OfflineChoice) {
        busy = true
        scope.launch {
            try { queued(store.enqueue(valid, choice, wifi)); close() }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { error = true }
            finally { busy = false }
        }
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationAllowed = granted
        val choice = pendingChoice
        pendingChoice = null
        if (choice != null) submit(choice) else busy = false
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            busy = true
            folderError = false
            scope.launch {
                try { store.selectRecoveryFolder(uri) }
                catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) { folderError = true }
                finally { busy = false }
            }
        }
    }
    LifecycleStartEffect(context) {
        notificationAllowed = canNotify()
        onStopOrDispose { }
    }
    LaunchedEffect(videos, retry, protected) {
        loading = true; error = false; selected = null
        if (!protected) { choices = emptyList(); loading = false; return@LaunchedEffect }
        try {
            choices = when {
                valid.isEmpty() -> emptyList()
                valid.size == 1 -> offlineChoices(AppGraph.extractor.playback(valid.first().id))
                else -> listOf(OfflineChoice(360), OfflineChoice(480), OfflineChoice(720), OfflineChoice(1080), OfflineChoice(null, true))
            }
            selected = preferredOfflineChoice(choices, store.defaultQuality.value)
        } catch (cancel: CancellationException) { throw cancel }
        catch (_: Exception) { error = true }
        finally { loading = false }
    }
    AlertDialog(onDismissRequest = { if (!busy) close() }, shape = MaterialTheme.shapes.extraLarge,
        title = { Text(if (thai) "ดาวน์โหลดออฟไลน์" else "Download offline") },
        text = {
            Column(Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (videos.size == 1) videos.first().title else if (thai) "${valid.size} วิดีโอ" else "${valid.size} videos",
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (videos.any { it.membersOnly }) Text(if (thai) "ข้ามเนื้อหาที่มีข้อจำกัดการเข้าถึง" else "Restricted content excluded",
                    color = MaterialTheme.colorScheme.error)
                if (!protected) {
                    Text(if (thai) "เลือกโฟลเดอร์เฉพาะ YT บนเครื่องหรือ SD card เพื่อเก็บไฟล์ไว้หลังถอนแอป หากเคยดาวน์โหลดไว้ ให้เลือกโฟลเดอร์เดิม"
                        else "Choose a dedicated YT folder on local storage or SD card. Select your existing folder to recover previous downloads.")
                    OutlinedButton(onClick = { folderPicker.launch(null) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth()) {
                        Text(if (thai) "เลือก / กู้คืนจากโฟลเดอร์" else "Choose / restore folder")
                    }
                }
                if (folderError) Text(if (thai) "เลือกโฟลเดอร์ไม่สำเร็จ ตรวจสอบสิทธิ์ พื้นที่ว่าง หรือพักงานดาวน์โหลดเดิม"
                    else "Could not authorize folder. Check permissions, storage, or pause active downloads.",
                    color = MaterialTheme.colorScheme.error)
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (error) {
                    Text(if (thai) "ตรวจสอบคุณภาพไม่สำเร็จ" else "Could not check available quality", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { retry++ }, enabled = !busy) { Text(if (thai) "ลองใหม่" else "Retry") }
                }
                if (protected && !loading && !error && choices.isEmpty()) Text(if (thai) "ไม่พบสตรีมที่รองรับการดาวน์โหลด" else "No supported downloadable streams")
                if (valid.size > 1) Text(if (thai) "เลือกความละเอียดสูงสุด แต่ละคลิปใช้คุณภาพที่มีจริงไม่เกินที่เลือก"
                    else "Maximum quality; each video uses an available resolution at or below the selection", style = MaterialTheme.typography.bodySmall)
                Column(Modifier.selectableGroup()) {
                    choices.forEach { choice ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = selected == choice, enabled = !busy, role = Role.RadioButton, onClick = { selected = choice })
                            .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RadioButton(selected = selected == choice, onClick = null, enabled = !busy)
                            Text(if (choice.audioOnly) if (thai) "เฉพาะเสียง" else "Audio only" else "${choice.height}p")
                        }
                    }
                }
                if (wifi) Text(if (thai) "ดาวน์โหลดผ่าน Wi-Fi ตามการตั้งค่า" else "Wi-Fi only, as configured in Settings.", style = MaterialTheme.typography.bodySmall)
                if (!notificationAllowed) {
                    Text(if (thai) "เปิดการแจ้งเตือนเพื่อดูความคืบหน้าแม้ปิดหน้าจอ ไม่อนุญาตก็ยังดาวน์โหลดได้"
                        else "Allow notifications to see download progress outside the app. Downloads still work without permission.", style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = !busy, onClick = {
                        if (Build.VERSION.SDK_INT >= 33) {
                            permissionPrefs.edit().putBoolean("requested", true).apply()
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }) { Text(if (thai) "ขอสิทธิ์แจ้งเตือน" else "Allow notifications") }
                    TextButton(enabled = !busy, onClick = {
                        runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                    }) { Text(if (thai) "ตั้งค่าการแจ้งเตือน" else "Notification settings") }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = protected && selected != null && !loading && !busy && !error, onClick = {
                val choice = selected ?: return@TextButton
                if (Build.VERSION.SDK_INT >= 33 && !canNotify() && !permissionPrefs.getBoolean("requested", false)) {
                    pendingChoice = choice
                    busy = true
                    permissionPrefs.edit().putBoolean("requested", true).apply()
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else submit(choice)
            }) { Text(if (thai) "ดาวน์โหลด" else "Download") }
        },
        dismissButton = { TextButton(onClick = close, enabled = !busy) { Text(if (thai) "ยกเลิก" else "Cancel") } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OfflineScreen(store: OfflineStore, close: () -> Unit, play: (OfflineEntry) -> Unit, activeId: String?, playAll: (List<OfflineEntry>) -> Unit) {
    val thai = LocalConfiguration.current.locales[0].language == "th"
    val rows by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var remove by remember { mutableStateOf<OfflineEntry?>(null) }
    var byTitle by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    LifecycleStartEffect(store) {
        val refresh = scope.launch {
            try { store.reconcile() }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { error = true }
        }
        onStopOrDispose { refresh.cancel() }
    }
    fun action(block: suspend () -> Unit) { scope.launch {
        try { error = false; block() } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { error = true }
    } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close) { Text(if (thai) "ย้อนกลับ" else "Back") }
            Text(if (thai) "ดาวน์โหลด" else "Downloads", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        }
        val complete = rows.filter { store.option(it) != null }
        val ordered = if (byTitle) complete.sortedBy { it.video.title } else complete
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PlaylistCover(complete.firstOrNull()?.video?.thumbnailUrl, Modifier.width(132.dp).aspectRatio(16f / 9f))
            Column(Modifier.weight(1f)) {
                Text(if (thai) "เพลย์ลิสต์ดาวน์โหลด" else "Downloads playlist", style = MaterialTheme.typography.titleMedium)
                Text(if (thai) "พร้อมเล่น ${complete.size} รายการ" else "${complete.size} completed", style = MaterialTheme.typography.bodySmall)
                Text(mb(rows.sumOf { it.bytes }), style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { playAll(ordered) }, enabled = ordered.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text(if (thai) "เล่นทั้งหมด" else "Play all")
            }
            OutlinedButton(onClick = { playAll(ordered.shuffled()) }, enabled = ordered.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text(if (thai) "สุ่มเล่น" else "Shuffle")
            }
        }
        TextButton(onClick = { byTitle = !byTitle }, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(if (byTitle) if (thai) "เรียงตามชื่อ" else "Title" else if (thai) "เรียงตามสถานะ" else "Status")
        }
        if (error) Text(if (thai) "ดำเนินการไม่สำเร็จ ลองอีกครั้ง" else "Could not complete action", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (rows.isEmpty()) item { Text(if (thai) "ยังไม่มีรายการดาวน์โหลด" else "No downloads yet", Modifier.padding(16.dp)) }
            items(if (byTitle) rows.sortedBy { it.video.title } else rows.sortedWith(compareBy<OfflineEntry> { it.status == OfflineStatus.COMPLETE }.thenBy { it.video.title }), key = { it.video.id }) { row ->
                val ready = row.status == OfflineStatus.COMPLETE && store.option(row) != null
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    PlaylistCover(row.video.thumbnailUrl, Modifier.width(112.dp).aspectRatio(16f / 9f).clickable(enabled = ready) { play(row) })
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(row.video.title, Modifier.clickable(enabled = ready) { play(row) }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(row.video.channelName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val status = when (row.status) {
                            OfflineStatus.QUEUED -> if (row.error == "wifi") {
                                if (thai) "รอ Wi-Fi ตามการตั้งค่า" else "Waiting for Wi-Fi"
                            } else if (thai) "รอเครือข่าย/คิว" else "Queued / waiting for network"
                            OfflineStatus.DOWNLOADING -> if (row.finalizing) { if (thai) "กำลังตรวจสอบและจัดเก็บไฟล์" else "Verifying and archiving" } else if (thai) "กำลังดาวน์โหลด" else "Downloading"
                            OfflineStatus.PAUSED -> if (thai) "หยุดชั่วคราว" else "Paused"
                            OfflineStatus.COMPLETE -> if (ready) if (row.shared != null) if (thai) "พร้อมเล่นออฟไลน์ · กู้คืนได้" else "Offline · recoverable" else if (thai) "เฉพาะในแอป · ย้ายไฟล์ในการตั้งค่า" else "App only · migrate in settings" else if (thai) "ไม่พบไฟล์หรือสิทธิ์" else "Files or permission missing"
                            OfflineStatus.FAILED -> when (row.error) {
                                "unsupported" -> if (thai) "ไม่รองรับสตรีมนี้" else "Unsupported stream"
                                "space" -> if (thai) "พื้นที่ไม่เพียงพอ" else "Insufficient space"
                                "missing" -> if (thai) "ไม่พบไฟล์เดิม · ตรวจโฟลเดอร์กู้คืน" else "Files missing · check recovery folder"
                                "unverified" -> if (thai) "ตรวจสอบไฟล์ไม่สำเร็จ · สแกนอีกครั้ง" else "Archive verification failed · rescan"
                                "foreground" -> if (thai) "เริ่มดาวน์โหลดเบื้องหลังไม่ได้ · ลองใหม่" else "Cannot start background download · retry"
                                else -> if (thai) "ดาวน์โหลดไม่สำเร็จ" else "Download failed"
                            }
                            OfflineStatus.DELETING -> if (thai) "กำลังลบ" else "Deleting"
                        }
                        Text(status, style = MaterialTheme.typography.bodySmall, color = if (row.status == OfflineStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                        Text((if (row.choice.audioOnly) if (thai) "เสียง" else "Audio" else "${row.actualHeight ?: row.choice.height}p") + " · " + mb(row.bytes) +
                            if (row.total > 0 && row.status != OfflineStatus.COMPLETE) " / " + mb(row.total) else "", style = MaterialTheme.typography.labelSmall)
                        if (row.status == OfflineStatus.DOWNLOADING) {
                            if (!row.finalizing && row.bytesPerSecond > 0L) {
                                val rate = mb(row.bytesPerSecond) + "/s"
                                val eta = remainingSeconds(row.bytes, row.total, row.bytesPerSecond)?.let { seconds ->
                                    val clock = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
                                    if (thai) " · เหลือประมาณ $clock" else " · ~$clock remaining"
                                }.orEmpty()
                                Text(rate + eta, style = MaterialTheme.typography.labelMedium)
                            }
                            if (!row.finalizing && row.total > 0) {
                                val fraction = (row.bytes.toDouble() / row.total).coerceIn(0.0, 1.0)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LinearProgressIndicator(progress = { fraction.toFloat() },
                                        modifier = Modifier.weight(1f).height(4.dp))
                                    Text(NumberFormat.getPercentInstance().format(fraction),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            } else LinearProgressIndicator(Modifier.fillMaxWidth())

                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            when (row.status) {
                                OfflineStatus.QUEUED, OfflineStatus.DOWNLOADING -> TextButton(onClick = { action { store.pause(row.video.id) } }) { Text(if (thai) "พัก" else "Pause") }
                                OfflineStatus.PAUSED, OfflineStatus.FAILED -> TextButton(enabled = row.shared == null, onClick = { action { store.resume(row.video.id) } }) { Text(if (row.status == OfflineStatus.FAILED) { if (thai) "ลองใหม่" else "Retry" } else { if (thai) "ดาวน์โหลดต่อ" else "Resume" }) }
                                OfflineStatus.COMPLETE -> TextButton(onClick = { play(row) }, enabled = ready) { Text(if (thai) "เล่น" else "Play") }
                                else -> Unit
                            }
                            TextButton(onClick = { remove = row }, enabled = row.video.id != activeId && row.status != OfflineStatus.DELETING) {
                                Text(if (thai) "ลบ" else "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
    remove?.let { row -> AlertDialog(onDismissRequest = { remove = null },
        title = { Text(if (thai) "ลบดาวน์โหลด?" else "Delete download?") },
        text = { Column {
            Text(row.video.title)
            if (row.shared != null) Text(if (thai) "หากโฟลเดอร์หายหรือไม่ได้รับสิทธิ์ สามารถยกเลิกการเชื่อมโยงโดยไม่ลบไฟล์จริง"
                else "If the folder is missing or inaccessible, detach the record without deleting the media.")
        } },
        confirmButton = { Column {
            TextButton(onClick = { remove = null; action { store.remove(row.video.id) } }) { Text(if (thai) "ลบไฟล์" else "Delete files") }
            if (row.shared != null) TextButton(onClick = { remove = null; action { store.detach(row.video.id) } }) {
                Text(if (thai) "ยกเลิกการเชื่อมโยงเท่านั้น" else "Detach record only")
            }
        } },
        dismissButton = { TextButton(onClick = { remove = null }) { Text(if (thai) "ยกเลิก" else "Cancel") } }) }
}

private fun mb(bytes: Long): String = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(bytes / 1_048_576.0) + " MB"
