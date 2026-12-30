package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import kotlin.math.roundToInt

/** Slot coordinates are local to the edge-to-edge player host (insets already applied by the slots). */
internal data class VideoSlot(val bounds: IntRect, val mini: Boolean, val full: Boolean)

@Stable
class VideoDock {
    internal var target by mutableStateOf<VideoSlot?>(null)
    internal fun anchor(mini: Boolean, full: Boolean = false) = Modifier.onGloballyPositioned { coordinates ->
        if (coordinates.isAttached && coordinates.size.width > 0 && coordinates.size.height > 0) {
            val p = coordinates.positionInRoot()
            target = VideoSlot(IntRect(IntOffset(p.x.roundToInt(), p.y.roundToInt()), coordinates.size), mini, full)
        }
    }
}

/** One AndroidView stays attached as the UI switches between the watch route and the bottom bar. */
@Composable
fun VideoStage(dock: VideoDock, state: WatchState, player: Player, mini: Boolean, fullscreen: Boolean,
               minimize: () -> Unit, expand: () -> Unit, full: () -> Unit,
               quality: (Int?) -> Unit, speed: (Float) -> Unit, retry: () -> Unit,
               audio: (String?) -> Unit, caption: (String?) -> Unit, seekSeconds: Int,
               pip: (() -> Unit)?, timeout: Int) {
    val target = dock.target ?: return
    val fraction = remember { Animatable(1f) }
    var from by remember { mutableStateOf(target.bounds) }
    var to by remember { mutableStateOf(target) }
    var settingsPage by rememberSaveable(state.activeId, mini) { mutableIntStateOf(-1) }
    LaunchedEffect(target) {
        if (target == to) return@LaunchedEffect
        val animate = !target.full && !to.full && target.mini != to.mini
        from = if (animate) lerp(from, to.bounds, fraction.value) else target.bounds
        to = target
        if (animate) {
            fraction.snapTo(0f)
            fraction.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        } else fraction.snapTo(1f)
    }
    // Resize the video surface only at the endpoints. Animate a compositor layer in between.
    val stage = Modifier.zIndex(2f).layout { measurable, constraints ->
        val base = if (fraction.value < 1f && to.mini) from else to.bounds
        val child = measurable.measure(Constraints.fixed(base.width, base.height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val box = lerp(from, to.bounds, fraction.value)
            child.placeWithLayer(box.left, box.top) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = box.width.toFloat() / base.width
                scaleY = box.height.toFloat() / base.height
            }
        }
    }
    WatchPlayer(state, player, fullscreen, minimize, full, { settingsPage = 0 }, retry, seekSeconds,
        stage, pip, timeout, mini, expand, { settingsPage = 4 })
    if (!mini && settingsPage >= 0) {
        WatchSettingsDialog(state, player, { settingsPage = -1 }, quality, speed, audio, caption, settingsPage)
    }
}

private fun lerp(start: IntRect, end: IntRect, progress: Float): IntRect {
    fun value(a: Int, b: Int) = (a + (b - a) * progress).roundToInt()
    return IntRect(value(start.left, end.left), value(start.top, end.top),
        value(start.right, end.right), value(start.bottom, end.bottom))
}
