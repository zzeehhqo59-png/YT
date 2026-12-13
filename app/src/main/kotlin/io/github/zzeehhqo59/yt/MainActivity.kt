package io.github.zzeehhqo59.yt

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.zzeehhqo59.yt.core.settings.ThemePreference
import io.github.zzeehhqo59.yt.core.settings.ThemePreferences
import io.github.zzeehhqo59.yt.designsystem.YtTheme
import io.github.zzeehhqo59.yt.feature.home.ChannelViewModel
import io.github.zzeehhqo59.yt.feature.home.HomeViewModel
import io.github.zzeehhqo59.yt.feature.subscriptions.SubscriptionFeedViewModel
import io.github.zzeehhqo59.yt.feature.search.SearchRepository
import io.github.zzeehhqo59.yt.feature.search.SearchViewModel
import io.github.zzeehhqo59.yt.feature.watch.WatchViewModel
import io.github.zzeehhqo59.yt.feature.shorts.ShortsFeedViewModel

class MainActivity : ComponentActivity() {
    private lateinit var watch: WatchViewModel
    private var windowMode = PlaybackPresentation.MINI
    private var trimCaches: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val library = AppGraph.library(applicationContext)
        val recommendations = AppGraph.recommendations(applicationContext)
        watch = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass == WatchViewModel::class.java)
                return WatchViewModel(applicationContext, AppGraph.extractor, AppGraph.diagnostics, library, recommendations) as T
            }
        })[WatchViewModel::class.java]
        setContent {
            val vm = viewModel<SettingsViewModel> {
                val diagnostics = AppGraph.diagnostics
                SettingsViewModel(ThemePreferences(applicationContext, diagnostics), diagnostics)
            }
            val search = viewModel<SearchViewModel> {
                SearchViewModel(SearchRepository(AppGraph.extractor), vm.diagnostics) { query ->
                    recommendations.recordSearch(query); library.recordSearch(query)
                }
            }
            val home = viewModel<HomeViewModel> { HomeViewModel(AppGraph.extractor, vm.diagnostics,
                AppGraph.cache(applicationContext).home, library, recommendations) }
            val channel = viewModel<ChannelViewModel> { ChannelViewModel(AppGraph.extractor, vm.diagnostics) }
            val subscriptions = viewModel<SubscriptionFeedViewModel> {
                SubscriptionFeedViewModel(AppGraph.extractor, AppGraph.cache(applicationContext).subscriptions, vm.diagnostics)
            }
            val shorts = viewModel<ShortsFeedViewModel> {
                ShortsFeedViewModel(AppGraph.extractor, AppGraph.extractor, library, recommendations, vm.diagnostics)
            }
            SideEffect { trimCaches = { home.trimMemory(); channel.trimMemory(); search.trimMemory(); subscriptions.trimMemory(); shorts.trimMemory(); watch.clearPrefetch() } }
            val state by vm.state.collectAsStateWithLifecycle()
            val events by vm.diagnostics.events.collectAsStateWithLifecycle()
            val playback by watch.state.collectAsStateWithLifecycle()
            LaunchedEffect(playback.playing) {
                if (playback.playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val dark = when (state.theme) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }
            SideEffect { applyBarContrast(dark) }
            val local by library.state.collectAsStateWithLifecycle()
            val learning by recommendations.state.collectAsStateWithLifecycle()
            var migrationFailed by remember { mutableStateOf(false) }
            var migrationRetry by remember { mutableIntStateOf(0) }
            LaunchedEffect(local.loaded, learning?.learningReady, migrationRetry) {
                if (local.loaded && learning?.learningReady == false) {
                    try { recommendations.initializeLearning(local); migrationFailed = false }
                    catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                    catch (_: Exception) { migrationFailed = true }
                }
            }
            YtTheme(dark) {
                if (learning?.learningReady != true) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.Text(if (migrationFailed) "Learning migration failed" else "Preparing learning data…")
                        if (migrationFailed || local.error != null) androidx.compose.material3.Button(onClick = { library.retry(); migrationRetry++ }) { androidx.compose.material3.Text("Retry") }
                    }
                } else AppShell(state, events, vm::changeTheme, vm.diagnostics::clear, search, home, channel, subscriptions,
                    library, watch, playback, { mode -> applyPlaybackWindow(mode); applyBarContrast(dark) }, recommendations, shorts)
            }
        }
    }

    private fun applyBarContrast(dark: Boolean) {
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        val lightBackground = !dark && windowMode != PlaybackPresentation.FULLSCREEN
        insets.isAppearanceLightStatusBars = lightBackground
        insets.isAppearanceLightNavigationBars = lightBackground
    }

    private fun applyPlaybackWindow(mode: PlaybackPresentation) {
        windowMode = mode
        val orientation = when (mode) {
            PlaybackPresentation.FULLSCREEN -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            PlaybackPresentation.WATCH -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            PlaybackPresentation.MINI -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (requestedOrientation != orientation) requestedOrientation = orientation
        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (mode == PlaybackPresentation.FULLSCREEN) insets.hide(WindowInsetsCompat.Type.systemBars())
        else insets.show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onStart() {
        super.onStart()
        if (::watch.isInitialized) watch.setForeground(true)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // UI_HIDDEN is normal when opening another app or the document picker, not a memory emergency.
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) trimCaches?.invoke()
    }

    override fun onDestroy() {
        trimCaches = null
        super.onDestroy()
    }

    override fun onStop() {
        if (::watch.isInitialized) watch.setForeground(false, isChangingConfigurations)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onStop()
    }
}
