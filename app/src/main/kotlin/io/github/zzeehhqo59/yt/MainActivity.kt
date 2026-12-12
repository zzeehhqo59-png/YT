package io.github.zzeehhqo59.yt

import android.os.Bundle
import io.github.zzeehhqo59.yt.feature.home.HomeViewModel
import io.github.zzeehhqo59.yt.feature.search.SearchRepository
import io.github.zzeehhqo59.yt.feature.search.SearchViewModel
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.zzeehhqo59.yt.core.settings.ThemePreference
import io.github.zzeehhqo59.yt.core.settings.ThemePreferences
import io.github.zzeehhqo59.yt.designsystem.YtTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val library = AppGraph.library(applicationContext)
        setContent {
            val vm = viewModel<SettingsViewModel> {
                val diagnostics = AppGraph.diagnostics
                SettingsViewModel(ThemePreferences(applicationContext, diagnostics), diagnostics)
            }
            val search = viewModel<SearchViewModel> {
                SearchViewModel(SearchRepository(AppGraph.extractor), vm.diagnostics, library::recordSearch)
            }
            val home = viewModel<HomeViewModel> { HomeViewModel(AppGraph.extractor, vm.diagnostics) }
            val state by vm.state.collectAsStateWithLifecycle()
            val events by vm.diagnostics.events.collectAsStateWithLifecycle()
            val dark = when (state.theme) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }
            YtTheme(dark) {
                AppShell(state, events, vm::changeTheme, vm.diagnostics::clear, search, home, library,
                    { video -> startActivity(WatchActivity.intent(this@MainActivity, video.id)) },
                    { url -> startActivity(ChannelActivity.intent(this@MainActivity, url)) })
            }
        }
    }
}
