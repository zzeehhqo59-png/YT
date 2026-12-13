package io.github.zzeehhqo59.yt

import android.app.PendingIntent
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import io.github.zzeehhqo59.yt.feature.watch.WatchViewModel

/** One in-process playback owner survives Activity recreation. MediaSession handles foreground notification. */
@androidx.annotation.OptIn(UnstableApi::class)
class YtPlaybackService : MediaSessionService(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    private lateinit var watch: WatchViewModel
    private lateinit var session: MediaSession
    inner class LocalBinder : Binder() {
        val playback: WatchViewModel get() = watch
    }
    private val local = LocalBinder()

    override fun onCreate() {
        super.onCreate()
        watch = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass == WatchViewModel::class.java)
                return WatchViewModel(applicationContext, AppGraph.extractor, AppGraph.diagnostics,
                    AppGraph.library(applicationContext), AppGraph.recommendations(applicationContext)) as T
            }
        })[WatchViewModel::class.java]
        val activity = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        session = MediaSession.Builder(this, watch.player).setSessionActivity(activity)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    // External controllers may control the current item, never inject arbitrary media/URLs.
                    val commands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .remove(Player.COMMAND_SET_MEDIA_ITEM)
                        .remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                        .remove(Player.COMMAND_STOP)
                        .remove(Player.COMMAND_SET_REPEAT_MODE)
                        .remove(Player.COMMAND_SET_SHUFFLE_MODE)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailablePlayerCommands(commands).build()
                }
            }).build()
        addSession(session)
    }

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == LOCAL_BIND) local else super.onBind(intent)

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Explicitly removing the task ends this session; backgrounding alone does not.
        watch.close()
        stopSelf()
    }

    override fun onDestroy() {
        removeSession(session)
        session.release()
        viewModelStore.clear()
        super.onDestroy()
    }

    companion object { const val LOCAL_BIND = "io.github.zzeehhqo59.yt.LOCAL_PLAYBACK" }
}
