package io.github.zzeehhqo59.yt

import android.content.Context
import android.content.Intent
import android.os.Bundle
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
import io.github.zzeehhqo59.yt.feature.home.ChannelScreen
import io.github.zzeehhqo59.yt.feature.home.ChannelViewModel
import androidx.compose.runtime.LaunchedEffect

class ChannelActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(CHANNEL_URL)
        if (url.isNullOrBlank() || !valid(url)) { finish(); return }
        enableEdgeToEdge()
        val preferences = ThemePreferences(applicationContext, AppGraph.diagnostics)
        setContent {
            val vm = viewModel<ChannelViewModel> { ChannelViewModel(AppGraph.extractor, AppGraph.diagnostics) }
            LaunchedEffect(url) { vm.open(url) }
            val header by vm.header.collectAsStateWithLifecycle()
            val feed by vm.feed.collectAsStateWithLifecycle()
            val theme by preferences.theme.collectAsStateWithLifecycle(initialValue = ThemePreference.SYSTEM)
            YtTheme(when (theme) {
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
                ThemePreference.LIGHT -> false
                ThemePreference.DARK -> true
            }) {
                ChannelScreen(header, feed, { finish() }, vm::reload, vm::refresh, vm::more, vm::retry,
                    { video -> startActivity(WatchActivity.intent(this@ChannelActivity, video.id)) },
                    { other -> if (other != url && valid(other)) startActivity(intent(this@ChannelActivity, other)) })
            }
        }
    }
    companion object {
        private const val CHANNEL_URL = "channel_url"
        private fun valid(url: String): Boolean = runCatching {
            val uri = java.net.URI(url)
            uri.scheme == "https" && uri.userInfo == null && uri.host in setOf("www.youtube.com", "youtube.com", "m.youtube.com")
        }.getOrDefault(false)
        fun intent(context: Context, url: String): Intent = Intent(context, ChannelActivity::class.java).putExtra(CHANNEL_URL, url)
    }
}
