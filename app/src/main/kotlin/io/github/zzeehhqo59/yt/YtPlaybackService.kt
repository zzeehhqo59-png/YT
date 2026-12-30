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
import androidx.media3.common.ForwardingSimpleBasePlayer
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
    private val sessionScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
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
        val controls = QueueSessionPlayer(watch)
        sessionScope.launch {
            combine(watch.state, watch.queue, watch.advanced) { state, _, _ ->
                val active = !watch.isShortSession && state.video != null &&
                    state.phase == io.github.zzeehhqo59.yt.feature.watch.WatchPhase.READY
                Triple(active, active && watch.upcoming() != null, active && watch.hasPrevious)
            }.distinctUntilChanged().collect { (active, next, previous) ->
                controls.update(active, next, previous)
            }
        }
        session = MediaSession.Builder(this, controls).setSessionActivity(activity)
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
        sessionScope.cancel()
        removeSession(session)
        session.release()
        viewModelStore.clear()
        super.onDestroy()
    }

    companion object { const val LOCAL_BIND = "io.github.zzeehhqo59.yt.LOCAL_PLAYBACK" }
}

/** ExoPlayer holds just one resolved stream. Expose YT's logical queue to System UI and headsets. */
@androidx.annotation.OptIn(UnstableApi::class)
private class QueueSessionPlayer(private val watch: WatchViewModel) : ForwardingSimpleBasePlayer(watch.player) {
    private var active = false
    private var next = false
    private var previous = false

    fun update(active: Boolean, next: Boolean, previous: Boolean) {
        this.active = active
        this.next = next
        this.previous = previous
        invalidateState()
    }

    override fun getState(): State {
        val state = super.getState()
        val commands = state.availableCommands.buildUpon()
            .remove(Player.COMMAND_SEEK_TO_NEXT)
            .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
            .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        if (next) commands.add(Player.COMMAND_SEEK_TO_NEXT).add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        if (previous) commands.add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        if (previous || (active && state.availableCommands.contains(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))) {
            commands.add(Player.COMMAND_SEEK_TO_PREVIOUS)
        }
        return state.buildUpon().setAvailableCommands(commands.build()).build()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> if (next) watch.next()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> if (active) watch.previous()
            else -> return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
        }
        return Futures.immediateVoidFuture()
    }
}
