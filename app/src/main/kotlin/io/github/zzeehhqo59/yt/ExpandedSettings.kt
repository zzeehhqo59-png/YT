package io.github.zzeehhqo59.yt

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.settings.AdvancedPlaybackPreferences
import io.github.zzeehhqo59.yt.core.settings.CaptionAppearance
import io.github.zzeehhqo59.yt.core.settings.CaptionDefaults
import io.github.zzeehhqo59.yt.core.settings.PlaybackPreferences
import io.github.zzeehhqo59.yt.feature.watch.WatchViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.NumberFormat

@Composable
internal fun SettingsToggle(title: String, description: String, value: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .toggleable(value = value, enabled = enabled, role = Role.Switch, onValueChange = change).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = value, enabled = enabled, onCheckedChange = null)
    }
}

@Composable
internal fun <T> SettingsChoice(title: String, description: String, value: T, choices: List<T>, label: (T) -> String,
                                enabled: Boolean = true, change: (T) -> Unit) {
    val thai = LocalConfiguration.current.locales[0].language == "th"
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button) { open = true }
        .heightIn(min = 64.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(label(value), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()).selectableGroup()) {
                choices.distinct().forEach { option ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                        selected = value == option, role = Role.RadioButton, enabled = enabled,
                        onClick = { open = false; change(option) }), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = value == option, onClick = null, enabled = enabled)
                        Spacer(Modifier.width(12.dp))
                        Text(label(option))
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text(if (thai) "ปิด" else "Close") } })
}

@Composable
internal fun PlaybackDefaultsControls(watch: WatchViewModel) {
    val prefs by watch.advanced.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    SettingsChoice(if (thai) "ความเร็วเริ่มต้น" else "Default speed",
        if (thai) "ใช้กับคลิปที่เปิดใหม่ ปรับเฉพาะคลิปได้ในตัวเล่น" else "Used for newly opened videos; the player can override it for one video.",
        prefs.defaultSpeed, PlaybackPreferences.PLAYBACK_SPEEDS, { "${it}×" }) {
        watch.setAdvanced(watch.advanced.value.copy(defaultSpeed = it))
    }
    SettingsToggle(if (thai) "เล่นต่อจากจุดเดิม" else "Resume playback",
        if (thai) "ใช้ตำแหน่งที่บันทึกไว้ในประวัติเมื่อเปิดคลิปเดิม" else "Resume from a saved history position when reopening a video.",
        prefs.resumePlayback) { watch.setAdvanced(watch.advanced.value.copy(resumePlayback = it)) }
    SettingsToggle(if (thai) "เปิดหน้าจอไว้ระหว่างเล่น" else "Keep screen awake",
        if (thai) "ป้องกันหน้าจอดับขณะรับชมวิดีโอ ไม่รวมโหมดเฉพาะเสียง" else "Keep the display awake during video playback, except audio-only.",
        prefs.keepScreenOn) { watch.setAdvanced(watch.advanced.value.copy(keepScreenOn = it)) }
}

@Composable
internal fun QualityAndDataControls(watch: WatchViewModel) {
    val prefs by watch.advanced.collectAsStateWithLifecycle()
    val failed by watch.advancedError.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    val modes = listOf(0, -1, -2) + PlaybackPreferences.DEFAULT_QUALITIES
    val label: (Int) -> String = { when (it) {
        0 -> if (thai) "อัตโนมัติ" else "Auto"
        -1 -> if (thai) "คุณภาพสูง" else "Higher quality"
        -2 -> if (thai) "ประหยัดข้อมูล" else "Data saver"
        else -> "${it}p"
    } }
    Text(if (thai) "วิดีโอทั่วไป" else "Videos", style = MaterialTheme.typography.titleMedium)
    SettingsChoice(if (thai) "เมื่อใช้ Wi-Fi" else "On Wi-Fi", if (thai) "คุณภาพสำหรับวิดีโอทั่วไป" else "Normal video quality",
        prefs.videoWifi, modes + prefs.videoWifi, label) { watch.setAdvanced(watch.advanced.value.copy(videoWifi = it)) }
    SettingsChoice(if (thai) "เมื่อใช้เน็ตมือถือ" else "On mobile data", if (thai) "รวมเครือข่ายที่ไม่ใช่ Wi-Fi" else "Includes non-Wi-Fi networks",
        prefs.videoMobile, modes + prefs.videoMobile, label) { watch.setAdvanced(watch.advanced.value.copy(videoMobile = it)) }
    HorizontalDivider()
    Text("Shorts", style = MaterialTheme.typography.titleMedium)
    SettingsChoice(if (thai) "เมื่อใช้ Wi-Fi" else "On Wi-Fi", if (thai) "Auto เริ่มต้นไม่เกิน 720p เมื่อมีสตรีมที่รองรับ" else "Auto targets up to 720p where available",
        prefs.shortsWifi, modes + prefs.shortsWifi, label) { watch.setAdvanced(watch.advanced.value.copy(shortsWifi = it)) }
    SettingsChoice(if (thai) "เมื่อใช้เน็ตมือถือ" else "On mobile data", if (thai) "Auto เริ่มต้นไม่เกิน 480p เมื่อมีสตรีมที่รองรับ" else "Auto targets up to 480p where available",
        prefs.shortsMobile, modes + prefs.shortsMobile, label) { watch.setAdvanced(watch.advanced.value.copy(shortsMobile = it)) }
    Text(if (thai) "ใช้คุณภาพที่สตรีมรองรับจริง การเลือกในตัวเล่นมีผลเฉพาะคลิปนั้น เมื่อเปลี่ยนเครือข่าย สตรีมแบบปรับคุณภาพจะปรับเพดานอัตโนมัติ ส่วนสตรีมแบบคงที่จะใช้ค่าใหม่ในคลิปถัดไป"
        else "Actual quality depends on available streams. Player overrides are per video. Adaptive streams update their cap on network changes; fixed streams use the new policy on the next video.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (failed) Text(if (thai) "บันทึกการตั้งค่าไม่สำเร็จ" else "Could not save settings", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun ShortsPerformanceControls(watch: WatchViewModel) {
    val prefs by watch.advanced.collectAsStateWithLifecycle()
    val failed by watch.advancedError.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    SettingsToggle(if (thai) "เตรียมคลิปล่วงหน้า" else "Prefetch",
        if (thai) "ปิดเพื่อหยุดคำขอล่วงหน้าใน Shorts และคิววิดีโอ" else "Disable speculative requests in Shorts and the video queue.",
        prefs.prefetch) { watch.setAdvanced(watch.advanced.value.copy(prefetch = it)) }
    val modes = listOf(0, 1, 2)
    val label: (Int) -> String = { when (it) {
        0 -> if (thai) "ประหยัดเน็ต" else "Data saver"
        1 -> if (thai) "สมดุล" else "Balanced"
        else -> if (thai) "เน้นความเร็ว" else "Fast"
    } }
    SettingsChoice(if (thai) "การโหลดล่วงหน้าบน Wi-Fi" else "Wi-Fi preload",
        if (thai) "เลือกจำนวนคลิปและข้อมูลเริ่มต้นที่เตรียมไว้" else "Control plan count and startup byte warmup.",
        prefs.shortsWifiPreload, modes, label, enabled = prefs.prefetch) { watch.setAdvanced(watch.advanced.value.copy(shortsWifiPreload = it)) }
    SettingsChoice(if (thai) "การโหลดล่วงหน้าบนเน็ตมือถือ" else "Mobile preload",
        if (thai) "จำกัดข้อมูลเมื่อใช้แพ็กเกจมือถือ" else "Limit extra transfer on mobile networks.",
        prefs.shortsMobilePreload, modes, label, enabled = prefs.prefetch) { watch.setAdvanced(watch.advanced.value.copy(shortsMobilePreload = it)) }
    Text(if (thai) "ประหยัด: ข้อมูล 1 คลิป • สมดุล: ข้อมูล 2 คลิปและไบต์เริ่มต้น 1 คลิป • เร็ว: ข้อมูล 3 คลิปและไบต์เริ่มต้น 2 คลิป (เฉพาะสตรีมที่รองรับ)"
        else "Saver: 1 plan. Balanced: 2 plans and 1 startup range. Fast: 3 plans and 2 startup ranges (supported streams only).",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (failed) Text(if (thai) "บันทึกการตั้งค่าไม่สำเร็จ" else "Could not save settings", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun PlayerControlSettings(watch: WatchViewModel) {
    val prefs by watch.advanced.collectAsStateWithLifecycle()
    val failed by watch.advancedError.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    SettingsChoice(if (thai) "ซ่อนปุ่มควบคุมอัตโนมัติ" else "Auto-hide player controls",
        if (thai) "ระยะเวลาที่จะแสดงปุ่มหลังการแตะ ขณะเล่นวิดีโอปกติ" else "How long controls stay visible during normal video playback.",
        prefs.controlsTimeoutSeconds, PlaybackPreferences.CONTROL_TIMEOUTS,
        { if (it == 0) if (thai) "ไม่ซ่อน" else "Never" else if (thai) "$it วินาที" else "$it sec" }) {
        watch.setAdvanced(watch.advanced.value.copy(controlsTimeoutSeconds = it))
    }
    if (failed) Text(if (thai) "บันทึกการตั้งค่าไม่สำเร็จ" else "Could not save settings", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun PlaybackResetControls(watch: WatchViewModel) {
    val thai = LocalConfiguration.current.locales[0].language == "th"
    var confirm by remember { mutableStateOf(false) }
    HorizontalDivider()
    OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "คืนค่าการตั้งค่าการเล่น" else "Restore playback defaults")
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(if (thai) "คืนค่าการตั้งค่าการเล่น?" else "Restore playback defaults?") },
        text = { Text(if (thai) "คืนค่าคุณภาพ ความเร็ว การเล่นเบื้องหลัง ท่าทาง และคำบรรยาย ไม่ลบประวัติ ระบบเรียนรู้ เพลย์ลิสต์ หรือดาวน์โหลด"
            else "Reset quality, speed, background playback, gestures and captions. History, learning, playlists and downloads are unchanged.") },
        confirmButton = { TextButton(onClick = {
            watch.setAdvanced(AdvancedPlaybackPreferences())
            watch.setDefaultQuality(null)
            watch.selectSeekSeconds(10)
            watch.selectCaptionDefaults(CaptionDefaults())
            watch.selectCaptionAppearance(CaptionAppearance())
            confirm = false
        }) { Text(if (thai) "คืนค่า" else "Restore") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(if (thai) "ยกเลิก" else "Cancel") } })
}

@Composable
internal fun HistoryPrivacyControls(library: LocalLibrary) {
    val recording by library.recording.collectAsStateWithLifecycle()
    val snapshot by library.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf<String?>(null) }
    fun change(watch: Boolean? = null, search: Boolean? = null) {
        busy = true; failed = false
        scope.launch {
            try {
                val old = library.recording.value
                library.setHistoryRecording(old.copy(watch = watch ?: old.watch, search = search ?: old.search))
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }
    Text(if (thai) "ประวัติและข้อมูลการเรียนรู้เป็นคนละส่วน การหยุดบันทึกหรือลบประวัติไม่ปิดระบบเรียนรู้"
        else "History and learning are separate. Pausing or deleting history does not turn learning off.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SettingsToggle(if (thai) "บันทึกประวัติการรับชม" else "Save watch history",
        if (thai) "รวมตำแหน่งที่ดูค้างไว้ การปิดจะไม่เพิ่มรายการใหม่" else "Includes resume checkpoints. Turning it off stops new history writes.",
        recording.watch, !busy) { change(watch = it) }
    SettingsToggle(if (thai) "บันทึกประวัติการค้นหา" else "Save search history",
        if (thai) "แสดงคำค้นล่าสุดเมื่อเปิดหน้าค้นหา" else "Show recent queries when opening search.",
        recording.search, !busy) { change(search = it) }
    HorizontalDivider()
    OutlinedButton(onClick = { clear = "watch" }, enabled = snapshot.loaded && snapshot.history.isNotEmpty() && !busy,
        modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "ล้างประวัติการรับชม (${snapshot.history.size})" else "Clear watch history (${snapshot.history.size})")
    }
    OutlinedButton(onClick = { clear = "search" }, enabled = snapshot.loaded && snapshot.searches.isNotEmpty() && !busy,
        modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "ล้างประวัติการค้นหา (${snapshot.searches.size})" else "Clear search history (${snapshot.searches.size})")
    }
    LibraryStatus(snapshot, library)
    if (failed) Text(if (thai) "บันทึกการตั้งค่าไม่สำเร็จ" else "Could not save settings", color = MaterialTheme.colorScheme.error)
    clear?.let { kind ->
        AlertDialog(onDismissRequest = { clear = null },
            title = { Text(if (thai) "ล้างประวัติ?" else "Clear history?") },
            text = { Text(if (thai) "ลบประวัติที่เลือกโดยไม่ลบข้อมูลเรียนรู้ หากยังเปิดบันทึกประวัติ คลิปหรือคำค้นใหม่อาจถูกบันทึกอีก"
                else "Delete the selected history without deleting learning data. New activity can be recorded again if history is enabled.") },
            confirmButton = { TextButton(onClick = {
                if (kind == "watch") library.clearHistory() else library.clearSearches()
                clear = null
            }) { Text(if (thai) "ล้าง" else "Clear") } },
            dismissButton = { TextButton(onClick = { clear = null }) { Text(if (thai) "ยกเลิก" else "Cancel") } })
    }
}

@Composable
internal fun DownloadSettingsControls(store: OfflineStore) {
    val quality by store.defaultQuality.collectAsStateWithLifecycle()
    val wifi by store.wifiOnly.collectAsStateWithLifecycle()
    val rows by store.state.collectAsStateWithLifecycle()
    val folder by store.recoveryFolder.collectAsStateWithLifecycle()
    val recoveryIssues by store.recoveryIssues.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun save(action: suspend () -> Unit) {
        busy = true; failed = false
        scope.launch {
            try { action() }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) save { store.selectRecoveryFolder(uri); Unit }
    }
    Text(if (thai) "ดาวน์โหลดเฉพาะเนื้อหาที่คุณมีสิทธิ์บันทึกหรือได้รับอนุญาต" else "Download only content you have permission to save.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SettingsChoice(if (thai) "คุณภาพดาวน์โหลดเริ่มต้น" else "Default download quality",
        if (thai) "เลือกไว้ในหน้าดาวน์โหลดตามสตรีมที่มีจริง" else "Preselect quality in the download dialog using available streams.",
        quality, OfflineStore.DOWNLOAD_QUALITIES,
        { if (it == 0) if (thai) "เฉพาะเสียง" else "Audio only" else "${it}p" }, !busy) {
        save { store.setDefaultQuality(it) }
    }
    SettingsToggle(if (thai) "ดาวน์โหลดผ่าน Wi-Fi เท่านั้น" else "Download on Wi-Fi only",
        if (thai) "ใช้กับงานใหม่หรืองานที่เริ่มดาวน์โหลดต่อ ผ่าน Wi-Fi ที่ไม่คิดค่าบริการ" else "New and resumed jobs use unmetered Wi-Fi.",
        wifi, !busy) { save { store.setWifi(it) } }
    HorizontalDivider()
    Text(if (thai) "โฟลเดอร์ดาวน์โหลดและกู้คืน" else "Download and recovery folder", style = MaterialTheme.typography.titleMedium)
    Text(if (thai) "เลือกโฟลเดอร์เฉพาะ YT บนเครื่องหรือ SD card ห้ามลบโฟลเดอร์นี้ หากติดตั้งแอปใหม่ให้เลือกโฟลเดอร์เดิมเพื่อกู้คืน"
        else "Choose a dedicated YT folder on local storage or SD card. Keep it when uninstalling; select the same folder after reinstall.",
        style = MaterialTheme.typography.bodySmall)
    val available = folder != null && store.hasRecoveryFolder()
    Text(if (available) if (thai) "อนุญาตโฟลเดอร์แล้ว" else "Folder authorized"
        else if (thai) "ยังไม่ได้อนุญาตโฟลเดอร์" else "Folder not authorized")
    OutlinedButton(onClick = { picker.launch(null) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "เลือก / กู้คืนจากโฟลเดอร์" else "Choose / restore folder")
    }
    OutlinedButton(onClick = { save { store.recoverDownloads(); Unit } }, enabled = available && !busy, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "สแกนและย้ายไฟล์เดิม" else "Scan and migrate existing downloads")
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    val archived = rows.count { it.status == OfflineStatus.COMPLETE && it.shared != null && store.option(it) != null }
    val unavailable = rows.count { it.shared != null && store.option(it) == null }
    val localOnly = rows.count { it.status == OfflineStatus.COMPLETE && it.shared == null }
    Text(if (thai) "กู้คืนได้ $archived รายการ · ยังอยู่เฉพาะในแอป $localOnly รายการ"
        else "$archived recoverable · $localOnly app-only", style = MaterialTheme.typography.bodySmall)
    if (unavailable > 0 || recoveryIssues > 0) Text(if (thai) "มีไฟล์ที่เข้าถึงหรือตรวจสอบไม่ได้ ($unavailable รายการ · ปัญหาการสแกน $recoveryIssues) ให้คืนสิทธิ์หรือสแกนอีกครั้งก่อนถอนแอป"
        else "Some archives could not be accessed or verified ($unavailable entries; $recoveryIssues scan issues). Restore permission or rescan before uninstalling.", color = MaterialTheme.colorScheme.error)
    if (localOnly > 0 || unavailable > 0 || recoveryIssues > 0) Text(if (thai) "อย่าถอนการติดตั้งจนกว่าจะย้ายและตรวจไฟล์เดิมครบ" else "Do not uninstall until migration and verification are complete.",
        color = MaterialTheme.colorScheme.error)
    val complete = rows.count { it.status == OfflineStatus.COMPLETE }
    val bytes = rows.sumOf { it.bytes.coerceAtLeast(0) }
    val size = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(bytes / 1_048_576.0)
    Text(if (thai) "ดาวน์โหลดสำเร็จ $complete รายการ · ประมาณ $size MB" else "$complete completed · About $size MB",
        style = MaterialTheme.typography.bodyMedium)
    if (failed) Text(if (thai) "ดำเนินการไม่สำเร็จ ตรวจสอบสิทธิ์ พื้นที่ว่าง หรือพักงานที่กำลังดาวน์โหลด" else "Operation failed. Check folder permission, space, or pause active downloads.", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun AppLanguageControls() {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val thai = configuration.locales[0].language == "th"
    if (Build.VERSION.SDK_INT >= 33) {
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager == null) {
            Text(if (thai) "อุปกรณ์นี้ไม่รองรับการเปลี่ยนภาษาแอป" else "App language is unavailable on this device.")
            return
        }
        val current = manager.applicationLocales.toLanguageTags().substringBefore(',')
        val choices = listOf("", "th", "en")
        var failed by remember { mutableStateOf(false) }
        SettingsChoice(if (thai) "ภาษาแอป" else "App language",
            if (thai) "เปลี่ยนเฉพาะภาษาเมนู ไม่เปลี่ยนภาษาคลิปหรือเสียง" else "Changes menus only, not video titles or audio.",
            current, choices, { when (it) { "" -> if (thai) "ตามระบบ" else "System"; "th" -> "ไทย"; "en" -> "English"; else -> it } }) {
            failed = runCatching { manager.applicationLocales = LocaleList.forLanguageTags(it) }.isFailure
        }
        if (failed) Text(if (thai) "เปลี่ยนภาษาไม่สำเร็จ" else "Could not change language", color = MaterialTheme.colorScheme.error)
    } else {
        Text(if (thai) "Android รุ่นนี้ใช้ภาษาตามระบบ เปลี่ยนภาษาแอปแยกได้ตั้งแต่ Android 13"
            else "This Android version follows the system language. Per-app language selection requires Android 13 or newer.",
            style = MaterialTheme.typography.bodyMedium)
    }
}
