package io.github.zzeehhqo59.yt

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.res.Configuration
import android.app.PictureInPictureParams
import android.os.Build
import android.os.IBinder
import android.util.Rational
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    private var connectedWatch by mutableStateOf<WatchViewModel?>(null)
    private var bound = false
    private var bindFailed by mutableStateOf(false)
    private var started by mutableStateOf(false)
    private var inPip by mutableStateOf(false)
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            connectedWatch = (binder as? YtPlaybackService.LocalBinder)?.playback
            bindFailed = connectedWatch == null
            connectedWatch?.setForeground(started)
            connectedWatch?.setPip(inPip)
        }
        override fun onServiceDisconnected(name: ComponentName) { connectedWatch = null }
        override fun onBindingDied(name: ComponentName) {
            connectedWatch = null
            if (bound) { unbindService(this); bound = false }
            bindPlayback()
        }
        override fun onNullBinding(name: ComponentName) {
            if (bound) { unbindService(this); bound = false }
            bindFailed = true
        }
    }
    private fun bindPlayback() {
        if (bound) return
        bindFailed = false
        bound = bindService(Intent(this, YtPlaybackService::class.java).setAction(YtPlaybackService.LOCAL_BIND),
            connection, Context.BIND_AUTO_CREATE)
        bindFailed = !bound
    }
    private var windowMode by mutableStateOf(PlaybackPresentation.MINI)
    private var lastPipKey: Pair<Rational, Boolean>? = null
    private var trimCaches: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val library = AppGraph.library(applicationContext)
        val recommendations = AppGraph.recommendations(applicationContext)
        inPip = isInPictureInPictureMode
        bindPlayback()
        setContent {
            val watch = connectedWatch
            if (watch == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (bindFailed) Button(onClick = ::bindPlayback) { Text("Retry / ลองใหม่") }
                    else CircularProgressIndicator()
                }
                return@setContent
            }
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
            val diagnosticStorage by vm.diagnostics.storage.collectAsStateWithLifecycle()
            val playback by watch.state.collectAsStateWithLifecycle()
            val advanced by watch.advanced.collectAsStateWithLifecycle()
            LaunchedEffect(playback.playing, playback.audioOnly, inPip, advanced.keepScreenOn, started) {
                if (started && advanced.keepScreenOn && playback.playing && !playback.audioOnly && !inPip) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            LaunchedEffect(watch, playback.activeId, playback.phase, playback.playRequested, playback.audioOnly,
                playback.actualHeight, advanced.autoPip, inPip, windowMode) { updatePipParams(watch, advanced.autoPip) }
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
                    library, watch, playback, { mode -> applyPlaybackWindow(mode); applyBarContrast(dark) }, recommendations, shorts, inPip = inPip,
                    pipSupported = supportsPip(), onPip = { enterPip(watch) }, diagnosticStorage = diagnosticStorage)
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
        if (inPip) return
        connectedWatch?.let { updatePipParams(it, it.advanced.value.autoPip) }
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
        CrashResearch.background = false
        started = true
        connectedWatch?.setForeground(true)
    }

    private fun supportsPip(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun canPip(watch: WatchViewModel): Boolean {
        val state = watch.state.value
        return supportsPip() && !watch.isShortSession && !state.audioOnly && state.activeId != null &&
            state.playRequested && state.phase == io.github.zzeehhqo59.yt.feature.watch.WatchPhase.READY
    }

    private fun pipParams(watch: WatchViewModel, automatic: Boolean): PictureInPictureParams {
        val size = watch.player.videoSize
        val ratio = if (size.width > 0 && size.height > 0)
            (size.width.toDouble() / size.height).coerceIn(1.0 / 2.39, 2.39) else 16.0 / 9
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
        if (Build.VERSION.SDK_INT >= 31) builder.setAutoEnterEnabled(automatic)
        return builder.build()
    }

    private fun updatePipParams(watch: WatchViewModel, auto: Boolean) {
        if (!supportsPip() || inPip || Build.VERSION.SDK_INT < 31) return
        // Auto-enter only from the expanded watch UI, never from browsing or Shorts.
        val size = watch.player.videoSize
        val aspect = if (size.width > 0 && size.height > 0)
            (size.width.toDouble() / size.height).coerceIn(1.0 / 2.39, 2.39) else 16.0 / 9
        val key = Rational((aspect * 1000).toInt(), 1000) to (auto && windowMode != PlaybackPresentation.MINI && canPip(watch))
        if (key == lastPipKey) return
        runCatching { setPictureInPictureParams(pipParams(watch, key.second)) }.onSuccess { lastPipKey = key }
    }

    private fun enterPip(watch: WatchViewModel) {
        if (!canPip(watch)) return
        val entered = runCatching { enterPictureInPictureMode(pipParams(watch, false)) }.getOrDefault(false)
        if (!entered) android.widget.Toast.makeText(this, if (resources.configuration.locales[0].language == "th")
            "เปิดหน้าต่างลอยไม่ได้ โปรดตรวจการอนุญาตในตั้งค่าเครื่อง" else "PiP is unavailable. Check device settings.",
            android.widget.Toast.LENGTH_SHORT).show()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < 31 && windowMode != PlaybackPresentation.MINI) {
            connectedWatch?.takeIf { it.advanced.value.autoPip }?.let(::enterPip)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        lastPipKey = null
        connectedWatch?.setPip(inPip)
        if (!inPip) applyPlaybackWindow(windowMode)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // UI_HIDDEN is normal when opening another app or the document picker, not a memory emergency.
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) trimCaches?.invoke()
    }

    override fun onDestroy() {
        trimCaches = null
        if (bound) { unbindService(connection); bound = false }
        connectedWatch = null
        super.onDestroy()
    }

    override fun onStop() {
        started = false
        connectedWatch?.setForeground(false, isChangingConfigurations)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        CrashResearch.background = true
        super.onStop()
    }
}
