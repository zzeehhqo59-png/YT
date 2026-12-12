package io.github.zzeehhqo59.yt

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.zzeehhqo59.yt.core.settings.ThemePreference
import io.github.zzeehhqo59.yt.core.settings.ThemePreferences
import io.github.zzeehhqo59.yt.designsystem.YtTheme
import io.github.zzeehhqo59.yt.feature.watch.WatchScreen
import io.github.zzeehhqo59.yt.feature.watch.WatchViewModel

class WatchActivity : ComponentActivity() {
    private lateinit var watch: WatchViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(VIDEO_ID)
        if (id == null || !id.matches(Regex("[A-Za-z0-9_-]{11}"))) { finish(); return }
        enableEdgeToEdge()
        watch = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass == WatchViewModel::class.java)
                return WatchViewModel(applicationContext, AppGraph.extractor, AppGraph.diagnostics) as T
            }
        })[WatchViewModel::class.java]
        watch.open(id)
        val preferences = ThemePreferences(applicationContext, AppGraph.diagnostics)
        setContent {
            val state by watch.state.collectAsStateWithLifecycle()
            val theme by preferences.theme.collectAsStateWithLifecycle(initialValue = ThemePreference.SYSTEM)
            var fullscreen by rememberSaveable { mutableStateOf(false) }
            val close: () -> Unit = { if (fullscreen) fullscreen = false else finish() }
            BackHandler(fullscreen) { fullscreen = false }
            SideEffect { applyFullscreen(fullscreen) }
            LaunchedEffect(state.playing) {
                if (state.playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            YtTheme(when (theme) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }) {
                WatchScreen(state, watch.player, fullscreen, close, { fullscreen = !fullscreen },
                    watch::selectQuality, watch::selectSpeed, watch::retry,
                    { video ->
                        // Replace the current watch session instead of stacking decoders.
                        intent.putExtra(VIDEO_ID, video.id)
                        watch.open(video.id)
                    },
                    { url ->
                        startActivity(ChannelActivity.intent(this@WatchActivity, url))
                        finish()
                    })
            }
        }
    }

    private fun applyFullscreen(enabled: Boolean) {
        // Lock only the watch activity. The ViewModel and rememberSaveable retain playback
        // and fullscreen state if Android recreates this activity for the orientation change.
        val orientation = if (enabled) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (requestedOrientation != orientation) requestedOrientation = orientation

        val insets = WindowCompat.getInsetsController(window, window.decorView)
        insets.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) insets.hide(WindowInsetsCompat.Type.systemBars())
        else insets.show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onStart() {
        super.onStart()
        if (::watch.isInitialized) watch.setForeground(true)
    }

    override fun onStop() {
        if (::watch.isInitialized) watch.setForeground(false, isChangingConfigurations)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onStop()
    }

    companion object {
        private const val VIDEO_ID = "video_id"
        fun intent(context: Context, id: String): Intent = Intent(context, WatchActivity::class.java).putExtra(VIDEO_ID, id)
    }
}
