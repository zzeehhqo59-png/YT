package io.github.zzeehhqo59.yt.feature.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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

@Composable
fun ProfileScreen(theme: ThemePreference, saving: Boolean, saveFailed: Boolean,
                  onThemeChange: (ThemePreference) -> Unit, onDiagnostics: () -> Unit, onBack: () -> Unit, libraryContent: @Composable () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.profile_back)) }
            Text(stringResource(R.string.profile_settings), style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedTextField(value = query, onValueChange = { query = it.take(120) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.profile_settings_search)) },
            trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text("×") } })
        CompositionLocalProvider(LocalSettingsQuery provides query.trim()) {
        SettingsGroup(stringResource(R.string.profile_theme),
            keywords = stringResource(R.string.profile_settings_theme_keywords)) {
        Column(Modifier.selectableGroup()) {
            ThemePreference.entries.forEach { option ->
                val label = when (option) {
                    ThemePreference.SYSTEM -> R.string.profile_system
                    ThemePreference.LIGHT -> R.string.profile_light
                    ThemePreference.DARK -> R.string.profile_dark
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected = theme == option, enabled = !saving, role = Role.RadioButton,
                        onClick = { onThemeChange(option) }),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = theme == option, onClick = null, enabled = !saving)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(label))
                }
            }
        }
        if (saveFailed) Text(stringResource(R.string.profile_settings_error), color = MaterialTheme.colorScheme.error)
        }
        libraryContent()
        SettingsGroup(stringResource(R.string.profile_diag), keywords = "diagnostics errors ระบบ ข้อผิดพลาด") {
            OutlinedButton(onClick = onDiagnostics, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.profile_diag))
            }
        }
        }
    }
}

/** A compact settings category with a stable, accessible expansion control. */
@Composable
fun SettingsGroup(title: String, keywords: String = "", content: @Composable () -> Unit) {
    val query = LocalSettingsQuery.current
    if (query.isNotEmpty() && query.split(Regex("\\s+")).any { !("$title $keywords").contains(it, ignoreCase = true) }) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val visible = expanded || query.isNotEmpty()
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().clickable(enabled = query.isEmpty()) { expanded = !expanded }
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(if (visible) "⌃" else "⌄", style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (visible) Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
        }
    }
}
