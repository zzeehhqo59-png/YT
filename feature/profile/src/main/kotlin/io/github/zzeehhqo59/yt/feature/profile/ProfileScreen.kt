package io.github.zzeehhqo59.yt.feature.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.settings.ThemePreference

/** A single settings category, with one source of truth for navigation and search. */
class SettingsEntry(
    val id: String, val title: String, val keywords: String = "", val summary: String = "",
    val section: String? = null, val content: @Composable () -> Unit
)

internal fun matchesSettingsQuery(query: String, title: String, summary: String, keywords: String): Boolean {
    val searchable = "$title $summary $keywords"
    return query.trim().split(Regex("\\s+")).all { searchable.contains(it, ignoreCase = true) }
}

@Composable
fun ProfileScreen(theme: ThemePreference, saving: Boolean, saveFailed: Boolean,
                  onThemeChange: (ThemePreference) -> Unit, onBack: () -> Unit,
                  page: String? = null, onPageChange: (String) -> Unit = {},
                  generalContent: @Composable () -> Unit = {},
                  entries: List<SettingsEntry> = emptyList()) {
    var query by rememberSaveable { mutableStateOf("") }
    var previousQuery by rememberSaveable { mutableStateOf("") }
    val rootScroll = rememberScrollState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
    val allEntries = listOf(
        SettingsEntry("general", stringResource(R.string.profile_general),
            keywords = stringResource(R.string.profile_settings_theme_keywords) + " language Thai English members membership content ภาษา ไทย อังกฤษ สมาชิก เนื้อหา",
            summary = if (thai) "ธีม ภาษา และการแสดงเนื้อหา" else "Theme, language and content") {
            ThemeSetting(theme, saving, saveFailed, onThemeChange)
            generalContent()
        }
    ) + entries + SettingsEntry("diagnostics", stringResource(R.string.profile_diag),
        keywords = "diagnostics errors report research copy ระบบ ข้อผิดพลาด รายงาน ปัญหา วิจัย คัดลอก",
        summary = if (thai) "ดูและคัดลอกรายงานปัญหา" else "View and copy problem reports",
        section = if (thai) "ความช่วยเหลือและข้อมูล" else "Help and information") { }
    val selected = allEntries.firstOrNull { it.id == page }
    val results = allEntries.filter { matchesSettingsQuery(query, it.title, it.summary, it.keywords) }
    LaunchedEffect(query, page) {
        if (page == null && previousQuery != query) {
            rootScroll.scrollTo(0)
            previousQuery = query
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.profile_back))
            }
            Text(selected?.title ?: stringResource(R.string.profile_settings), Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge)
        }
        if (selected == null) OutlinedTextField(value = query, onValueChange = { query = it.take(120) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true,
            label = { Text(stringResource(R.string.profile_settings_search)) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.settings_clear_search))
            } })
        if (selected == null) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rootScroll).padding(bottom = 16.dp)) {
                if (results.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.settings_no_results), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.settings_try_search), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { query = "" }) { Text(stringResource(R.string.settings_clear_search)) }
                    }
                } else {
                    var lastSection: String? = null
                    results.forEach { entry ->
                        if (query.isBlank() && entry.section != null && entry.section != lastSection) {
                            SettingsSection(entry.section)
                            lastSection = entry.section
                        }
                        SettingsRow(entry) {
                            focus.clearFocus()
                            keyboard?.hide()
                            onPageChange(entry.id)
                        }
                    }
                }
            }
        } else key(selected.id) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) { selected.content() }
        }
    }
}

@Composable
private fun SettingsRow(entry: SettingsEntry, navigate: () -> Unit) {
    val icon = when (entry.id) {
        "general" -> Icons.Default.Settings
        "playback" -> Icons.Default.PlayArrow
        "shorts_settings" -> Icons.Default.Phone
        "downloads" -> Icons.Default.List
        "captions" -> Icons.Default.List
        "recommendations" -> Icons.Default.Favorite
        "data" -> Icons.Default.Refresh
        else -> Icons.Default.Info
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = navigate)
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, contentDescription = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(entry.title, style = MaterialTheme.typography.bodyLarge)
            if (entry.summary.isNotBlank()) Text(entry.summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SettingsSection(title: String) {
    HorizontalDivider(Modifier.padding(top = 6.dp))
    Text(title, Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun themeLabel(option: ThemePreference) = when (option) {
    ThemePreference.SYSTEM -> R.string.profile_system
    ThemePreference.LIGHT -> R.string.profile_light
    ThemePreference.DARK -> R.string.profile_dark
}

@Composable
private fun ThemeSetting(theme: ThemePreference, saving: Boolean, saveFailed: Boolean, change: (ThemePreference) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled = !saving, role = Role.Button) { choosing = true }
        .heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.profile_theme), style = MaterialTheme.typography.bodyLarge)
            AnimatedContent(targetState = theme, transitionSpec = {
                fadeIn(tween(160)) togetherWith fadeOut(tween(100))
            }, label = "theme preference") { option ->
                Text(stringResource(themeLabel(option)), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null)
    }
    if (saveFailed) Text(stringResource(R.string.profile_settings_error), color = MaterialTheme.colorScheme.error)
    if (choosing) AlertDialog(onDismissRequest = { choosing = false },
        title = { Text(stringResource(R.string.profile_theme)) },
        text = {
            Column(Modifier.selectableGroup()) {
                ThemePreference.entries.forEach { option ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .selectable(selected = theme == option, enabled = !saving, role = Role.RadioButton,
                            onClick = { change(option); choosing = false }),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = theme == option, onClick = null, enabled = !saving)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(themeLabel(option)))
                    }
                }
            }
        }, confirmButton = {})
}
