package io.github.zzeehhqo59.yt.feature.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.settings.ThemePreference

@Composable
fun ProfileScreen(theme: ThemePreference, saving: Boolean, saveFailed: Boolean,
                  onThemeChange: (ThemePreference) -> Unit, onDiagnostics: () -> Unit, onBack: () -> Unit, libraryContent: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.profile_back)) }
            Text(stringResource(R.string.profile_settings), style = MaterialTheme.typography.headlineSmall)
        }
        Text(stringResource(R.string.profile_theme), style = MaterialTheme.typography.titleMedium)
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
        HorizontalDivider()
        libraryContent()
        HorizontalDivider()
        OutlinedButton(onClick = onDiagnostics, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.profile_diag))
        }
    }
}
