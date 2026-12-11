package io.github.zzeehhqo59.yt

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zzeehhqo59.yt.core.diagnostics.DiagnosticEvent
import io.github.zzeehhqo59.yt.core.settings.ThemePreference
import io.github.zzeehhqo59.yt.feature.home.HomeScreen
import io.github.zzeehhqo59.yt.feature.shorts.ShortsScreen
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionsScreen
import io.github.zzeehhqo59.yt.feature.profile.ProfileScreen
import io.github.zzeehhqo59.yt.feature.profile.DiagnosticsScreen

@Composable
fun AppShell(state: SettingsUiState, events: List<DiagnosticEvent>,
             onThemeChange: (ThemePreference) -> Unit, onClearDiagnostics: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    val destination = Destination.valueOf(selected)
    BackHandler(diagnosticsOpen) { diagnosticsOpen = false }
    Scaffold(
        topBar = {
            Surface {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_yt), contentDescription = null, tint = androidx.compose.ui.graphics.Color.Unspecified)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.foundation), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        bottomBar = {
            YtBottomBar(destination) {
                selected = it.name
                diagnosticsOpen = false
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (destination) {
                Destination.HOME -> HomeScreen()
                Destination.SHORTS -> ShortsScreen()
                Destination.SUBSCRIPTIONS -> SubscriptionsScreen()
                Destination.PROFILE -> if (diagnosticsOpen) {
                    DiagnosticsScreen(events, "YT ${BuildConfig.VERSION_NAME}", { diagnosticsOpen = false }, onClearDiagnostics)
                } else ProfileScreen(state.theme, state.saving, state.saveFailed, onThemeChange) { diagnosticsOpen = true }
            }
        }
    }
}
