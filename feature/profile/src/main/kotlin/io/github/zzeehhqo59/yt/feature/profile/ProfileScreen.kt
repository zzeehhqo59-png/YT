package io.github.zzeehhqo59.yt.feature.profile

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

private val LocalSettingsQuery = compositionLocalOf { "" }
private val LocalSettingsPage = compositionLocalOf<String?> { null }
private val LocalSettingsNavigate = compositionLocalOf<(String) -> Unit> { {} }

@Composable
fun ProfileScreen(theme: ThemePreference, saving: Boolean, saveFailed: Boolean,
                  onThemeChange: (ThemePreference) -> Unit, onBack: () -> Unit,
                  page: String? = null, pageTitle: String? = null, onPageChange: (String) -> Unit = {},
                  generalContent: @Composable () -> Unit = {},
                  libraryContent: @Composable () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    val rootScroll = rememberScrollState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.profile_back))
            }
            Text(pageTitle ?: stringResource(R.string.profile_settings), style = MaterialTheme.typography.titleLarge)
        }
        if (page == null) OutlinedTextField(value = query, onValueChange = { query = it.take(120) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true,
            label = { Text(stringResource(R.string.profile_settings_search)) },
            trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("×") } })
        CompositionLocalProvider(LocalSettingsQuery provides query.trim(), LocalSettingsPage provides page,
            LocalSettingsNavigate provides { id: String -> focus.clearFocus(); onPageChange(id) }) {
            key(page) {
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(if (page == null) rootScroll else rememberScrollState()).padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (page == null) 0.dp else 12.dp)) {
                    val thai = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th"
                    SettingsGroup("general", stringResource(R.string.profile_general),
                        keywords = stringResource(R.string.profile_settings_theme_keywords) + " language Thai English members membership content ภาษา ไทย อังกฤษ สมาชิก เนื้อหา",
                        summary = if (thai) "ธีม ภาษา และการแสดงเนื้อหา" else "Theme, language and content") {
                        ThemeSetting(theme, saving, saveFailed, onThemeChange)
                        generalContent()
                    }
                    libraryContent()
                    SettingsSection(if (androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "th") "ความช่วยเหลือและข้อมูล" else "Help and information")
                    SettingsGroup("diagnostics", stringResource(R.string.profile_diag),
                        keywords = "diagnostics errors report research copy ระบบ ข้อผิดพลาด รายงาน ปัญหา วิจัย คัดลอก",
                        summary = if (thai) "ดูและคัดลอกรายงานปัญหา" else "View and copy problem reports") { }
                }
            }
        }
    }
}

/** A root navigation row or the selected page's actual controls; no hidden accordion state. */
@Composable
fun SettingsGroup(id: String, title: String, keywords: String = "", rootVisible: Boolean = true, summary: String = "", content: @Composable () -> Unit) {
    val page = LocalSettingsPage.current
    val query = LocalSettingsQuery.current
    val navigate = LocalSettingsNavigate.current
    if (page != null && page != id) return
    if (page == null && !rootVisible) return
    if (page == null && query.isNotEmpty() && query.split(Regex("\\s+")).any {
            !("$title $summary $keywords").contains(it, ignoreCase = true)
        }) return
    if (page == id) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        return
    }
    val icon = when (id) {
        "general" -> Icons.Default.Settings
        "playback", "quality" -> Icons.Default.PlayArrow
        "gestures", "language", "content", "privacy" -> Icons.Default.Settings
        "downloads" -> Icons.Default.List
        "captions" -> Icons.Default.List
        "recommendations" -> Icons.Default.Favorite
        "data" -> Icons.Default.Refresh
        "storage" -> Icons.Default.Delete
        else -> Icons.Default.Info
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { navigate(id) }
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, contentDescription = null)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary.isNotBlank()) Text(summary, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SettingsSection(title: String) {
    if (LocalSettingsPage.current == null && LocalSettingsQuery.current.isEmpty()) {
        HorizontalDivider(Modifier.padding(top = 6.dp))
        Text(title, Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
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
            Text(stringResource(themeLabel(theme)), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
