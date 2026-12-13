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

/** The controls and timebar are separate hit targets; this only handles exposed video. */
@Composable
internal fun PlayerGestureLayer(modifier: Modifier, tap: () -> Unit, doubleTap: (Boolean) -> Unit,
                                swipe: (Boolean) -> Unit, drag: (Float) -> Unit) {
    val onTap by rememberUpdatedState(tap)
    val onDouble by rememberUpdatedState(doubleTap)
    val onSwipe by rememberUpdatedState(swipe)
    val onDrag by rememberUpdatedState(drag)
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
        }.pointerInput(Unit) {
            var delta = 0f
            try {
                detectVerticalDragGestures(
                    onDragStart = { delta = 0f },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        delta += amount
                        onDrag(delta)
                    },
                    onDragCancel = { onDrag(0f) },
                    onDragEnd = {
                        val commit = abs(delta) >= minOf(64.dp.toPx(), size.height * .35f)
                        onDrag(0f)
                        if (commit) onSwipe(delta > 0)
                    }
                )
            } finally { onDrag(0f) }
        })
}
