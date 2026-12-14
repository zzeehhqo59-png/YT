package io.github.zzeehhqo59.yt

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.engine.recommendation.RecommendationStore
import kotlin.math.roundToInt

@Composable
internal fun DiscoverySettings(store: RecommendationStore) {
    val prefs by store.state.collectAsStateWithLifecycle()
    val failed by store.failed.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    val p = prefs ?: return
    var slider by remember(p.exploration) { mutableFloatStateOf(p.exploration.toFloat()) }
    var confirm by remember { mutableStateOf(false) }
    HorizontalDivider()
    Text(if (thai) "ความหลากหลายของ Shorts" else "Shorts recommendation diversity", style = MaterialTheme.typography.titleMedium)
    Text(if (thai) "สำรวจเนื้อหาใหม่ ${slider.roundToInt()}% (น้ำหนักการจัดอันดับ)" else "Exploration weight: ${slider.roundToInt()}%")
    Slider(value = slider, onValueChange = { slider = it }, onValueChangeFinished = { store.setExploration(slider.roundToInt()) },
        valueRange = 0f..100f, steps = 19, enabled = p.enabled)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(if (thai) "ตรงความสนใจ" else "Relevance", style = MaterialTheme.typography.labelSmall)
        Text(if (thai) "ค้นพบสิ่งใหม่" else "Discovery", style = MaterialTheme.typography.labelSmall)
    }
    OutlinedButton(onClick = store::refreshRecommendations, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "เปลี่ยนชุดคำแนะนำ" else "Refresh recommendations")
    }
    OutlinedButton(onClick = { confirm = true }, enabled = p.enabled, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "ลดอิทธิพลความสนใจระยะสั้น" else "Reset recent influence")
    }
    Text(if (thai) "เปลี่ยนฟีดโดยไม่ลบประวัติหรือความสนใจระยะยาว ผลลัพธ์ขึ้นกับเนื้อหาที่ค้นหาได้"
        else "Refresh without deleting history or long-term interests. Results depend on available candidates.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(if (thai) "ลดอิทธิพลความสนใจ 14 วันล่าสุด?" else "Reduce the last 14 days of influence?") },
        text = { Text(if (thai) "ลดน้ำหนักพฤติกรรมดูและค้นหาก่อนหน้านี้ แต่เก็บการกดถูกใจ การติดตาม และข้อมูลเก่าไว้"
            else "Downweight prior recent viewing and search behavior, retaining likes, subscriptions and older evidence.") },
        confirmButton = { TextButton(onClick = { store.resetShortTerm(); confirm = false }) { Text(if (thai) "ยืนยัน" else "Confirm") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(if (thai) "ยกเลิก" else "Cancel") } })
    if (failed) Text(if (thai) "บันทึกไม่สำเร็จ" else "Could not save", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun ShortsRepeatSettings(store: RecommendationStore) {
    val prefs by store.state.collectAsStateWithLifecycle()
    val failed by store.failed.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    val p = prefs ?: return
    var clear by remember { mutableStateOf(false) }
    HorizontalDivider()
    Text(if (thai) "ป้องกันคลิปซ้ำ" else "Prevent repeats", style = MaterialTheme.typography.titleMedium)
    SettingsToggle(if (thai) "ไม่แนะนำ Shorts ที่เคยเปิด" else "Avoid previously opened Shorts",
        if (thai) "เก็บรหัสคลิปและเวลาในเครื่องแยกจากประวัติและการเรียนรู้ ปิดเพื่อหยุดจดจำและกรอง"
        else "Store clip IDs and timestamps locally, separately from history and learning. Turn off to stop tracking and filtering.",
        p.avoidRepeat) { store.setAvoidRepeat(it) }
    SettingsChoice(if (thai) "ระยะเวลาป้องกันคลิปซ้ำ" else "Repeat exclusion duration",
        if (thai) "ใช้กับฟีด Shorts อัตโนมัติ ไม่ขัดขวางการเปิดคลิปเอง" else "Automatic Shorts feed only; direct viewing remains available.",
        p.repeatDays, listOf(7, 30, 90, 365, 0),
        { if (it == 0) if (thai) "ไม่หมดอายุ" else "No expiry" else if (thai) "$it วัน" else "$it days" }, enabled = p.avoidRepeat) { store.setRepeatDays(it) }
    OutlinedButton(onClick = { clear = true }, modifier = Modifier.fillMaxWidth()) {
        Text(if (thai) "ล้างข้อมูลป้องกันคลิปซ้ำ" else "Clear repeat memory")
    }
    if (clear) AlertDialog(onDismissRequest = { clear = false },
        title = { Text(if (thai) "ล้างรหัส Shorts ที่จดจำไว้?" else "Clear remembered Shorts IDs?") },
        text = { Text(if (thai) "คลิปเดิมอาจกลับมาแนะนำได้ ไม่ลบประวัติหรือระบบเรียนรู้"
            else "Previously opened Shorts may appear again. History and learning are unchanged.") },
        confirmButton = { TextButton(onClick = { store.clearShortExposure(); clear = false }) { Text(if (thai) "ล้าง" else "Clear") } },
        dismissButton = { TextButton(onClick = { clear = false }) { Text(if (thai) "ยกเลิก" else "Cancel") } })
    if (failed) Text(if (thai) "บันทึกไม่สำเร็จ" else "Could not save", color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun FeedCategorySettings(store: RecommendationStore) {
    val settings by store.state.collectAsStateWithLifecycle()
    val failed by store.failed.collectAsStateWithLifecycle()
    val thai = LocalConfiguration.current.locales[0].language == "th"
    val prefs = settings ?: return
    Text(if (thai) "หมวดหมู่ฟีด" else "Feed categories", style = MaterialTheme.typography.titleMedium)
    Text(if (thai) "ซ่อนเฉพาะแท็บ ไม่ได้บล็อกวิดีโอในระบบแนะนำ" else "Hide tabs without blocking related videos.",
        style = MaterialTheme.typography.bodySmall)
    SettingsToggle(if (thai) "หน้าแรก" else "Home",
        if (thai) "เปิดเสมอ" else "Always enabled", true, false) {}
    val labels = listOf(
        Triple("DISCOVER", "สำรวจ", "Explore"),
        Triple("MUSIC", "เพลง", "Music"),
        Triple("TECH", "เทคโนโลยี", "Technology"),
        Triple("FOOD", "อาหาร", "Food"),
        Triple("TRAVEL", "ท่องเที่ยว", "Travel"),
        Triple("GAMING", "เกม", "Gaming")
    )
    labels.forEach { (key, th, en) ->
        SettingsToggle(if (thai) th else en, if (thai) "แสดงในแถบหมวดหมู่" else "Show category tab",
            key !in prefs.hiddenFeedTopics, true) { store.setFeedTopicVisible(key, it) }
    }
    if (failed) Text(if (thai) "บันทึกไม่สำเร็จ" else "Could not save", color = MaterialTheme.colorScheme.error)
}
