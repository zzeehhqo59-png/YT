package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Exposed video handles taps; parent handles vertical gestures even over the center play button. */
@Composable
internal fun PlayerGestureLayer(modifier: Modifier, tap: () -> Unit, doubleTap: (Boolean) -> Unit) {
    val onTap by rememberUpdatedState(tap)
    val onDouble by rememberUpdatedState(doubleTap)
    val label = stringResource(R.string.watch_controls)
    Box(modifier.semantics { onClick(label) { onTap(); true } }
        .pointerInput(Unit) {
            detectTapGestures(onTap = { onTap() }, onDoubleTap = {
                when {
                    it.x < size.width * .4f -> onDouble(false)
                    it.x > size.width * .6f -> onDouble(true)
                    else -> onTap()
                }
            })
        })
}

/** Stable parent coordinates, independent of the moving video layer. */
@Composable
internal fun Modifier.playerVerticalSwipe(controls: Boolean, swipe: (Boolean) -> Unit, drag: (Float) -> Unit): Modifier {
    val showing by rememberUpdatedState(controls)
    val onSwipe by rememberUpdatedState(swipe)
    val onDrag by rememberUpdatedState(drag)
    return pointerInput(Unit) {
        var delta = 0f
        var eligible = false
        try {
            detectVerticalDragGestures(
                onDragStart = { start ->
                    delta = 0f
                    // Keep the seek bar and the top toolbar out of presentation gestures.
                    eligible = !showing || (start.y > 40.dp.toPx() && start.y < size.height - 72.dp.toPx())
                },
                onVerticalDrag = { change, amount ->
                    if (eligible) {
                        change.consume()
                        delta += amount
                        onDrag(delta)
                    }
                },
                onDragCancel = { onDrag(0f) },
                onDragEnd = {
                    val commit = eligible && abs(delta) >= minOf(64.dp.toPx(), size.height * .35f)
                    onDrag(0f)
                    if (commit) onSwipe(delta > 0)
                }
            )
        } finally { onDrag(0f) }
    }
}
