package io.github.zzeehhqo59.yt

import androidx.activity.compose.BackHandler
import io.github.zzeehhqo59.yt.core.model.VideoSummary
import io.github.zzeehhqo59.yt.core.database.LocalLibrary
import io.github.zzeehhqo59.yt.core.database.LibrarySection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.feature.search.SearchScreen
import io.github.zzeehhqo59.yt.feature.search.SearchViewModel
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
import io.github.zzeehhqo59.yt.feature.home.HomeViewModel
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import io.github.zzeehhqo59.yt.feature.shorts.ShortsScreen
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionsScreen
import io.github.zzeehhqo59.yt.feature.profile.ProfileScreen
import io.github.zzeehhqo59.yt.feature.profile.DiagnosticsScreen

@Composable
fun AppShell(state: SettingsUiState, events: List<DiagnosticEvent>,
             onThemeChange: (ThemePreference) -> Unit, onClearDiagnostics: () -> Unit, search: SearchViewModel, home: HomeViewModel, library: LocalLibrary, onVideoOpen: (VideoSummary) -> Unit, onChannelOpen: (String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(Destination.HOME.name) }
    var diagnosticsOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val searchState by search.state.collectAsStateWithLifecycle()
    var libraryOpen by rememberSaveable { mutableStateOf<String?>(null) }
    var playlistsOpen by rememberSaveable { mutableStateOf(false) }
    val local by library.state.collectAsStateWithLifecycle()
    val homeState by home.state.collectAsStateWithLifecycle()
    val holder = rememberSaveableStateHolder()
    val destination = Destination.valueOf(selected)
    BackHandler(diagnosticsOpen || searchOpen || libraryOpen != null || playlistsOpen) {
        if (searchOpen) searchOpen = false else if (libraryOpen != null) libraryOpen = null else if (playlistsOpen) playlistsOpen = false else diagnosticsOpen = false
    }
    Scaffold(
        topBar = {
            Surface {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_yt), contentDescription = null, tint = androidx.compose.ui.graphics.Color.Unspecified)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { searchOpen = !searchOpen }) {
                        Icon(painterResource(if (searchOpen) R.drawable.nav_back else R.drawable.nav_search),
                            contentDescription = stringResource(if (searchOpen) R.string.close_search else R.string.open_search))
                    }
                }
            }
        },
        bottomBar = {
            YtBottomBar(destination) {
                selected = it.name
                diagnosticsOpen = false
                libraryOpen = null
                playlistsOpen = false
                searchOpen = false
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (searchOpen) holder.SaveableStateProvider("search") { SearchScreen(searchState, search::editQuery, search::submit, search::loadMore, search::retry, onVideoOpen, onChannelOpen, local.searches.map { it.query }, library::removeSearch, library::clearSearches) }
            else when (destination) {
                Destination.HOME -> holder.SaveableStateProvider("home") {
                    HomeScreen(homeState, home::select, home::refresh, home::more, home::retry, onVideoOpen, onChannelOpen)
                }
                Destination.SHORTS -> ShortsScreen()
                Destination.SUBSCRIPTIONS -> SubscriptionLibrary(local, library, onChannelOpen)
                Destination.PROFILE -> if (playlistsOpen) {
                    PlaylistScreen(local, library, { playlistsOpen = false }, onVideoOpen, onChannelOpen)
                } else if (libraryOpen != null) {
                    LibraryScreen(LibrarySection.valueOf(requireNotNull(libraryOpen)), local, library, { libraryOpen = null }, onVideoOpen, onChannelOpen)
                } else if (diagnosticsOpen) {
                    DiagnosticsScreen(events, "YT ${BuildConfig.VERSION_NAME} · NewPipe ${BuildConfig.EXTRACTOR_VERSION}", { diagnosticsOpen = false }, onClearDiagnostics)
                } else ProfileScreen(state.theme, state.saving, state.saveFailed, onThemeChange, { diagnosticsOpen = true }) {
                    LibraryMenu(local) { libraryOpen = it.name }
                    PlaylistMenu(local) { playlistsOpen = true }
                    BackupControls(local.loaded)
                }
            }
        }
    }
}
