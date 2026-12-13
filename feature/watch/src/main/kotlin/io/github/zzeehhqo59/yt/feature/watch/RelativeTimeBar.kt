package io.github.zzeehhqo59.yt.feature.watch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

@Composable
internal fun RelativeTimeBar(position: Long, duration: Long, preview: Long?,
                             onPreview: (Long?) -> Unit, onSeek: (Long) -> Unit) {
    val currentPosition by rememberUpdatedState(position)
    val previewAction by rememberUpdatedState(onPreview)
    val seekAction by rememberUpdatedState(onSeek)
    val fraction = ((preview ?: position).toDouble() / duration.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)
    val label = stringResource(R.string.watch_seek_bar)
    Canvas(Modifier.fillMaxWidth().height(32.dp)
        .semantics {
            contentDescription = label
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            setProgress { value -> seekAction((value.coerceIn(0f, 1f) * duration.toDouble()).toLong()); true }
        }
        .pointerInput(duration) {
            var anchor = 0L
            var distance = 0f
            var target = 0L
            try {
                detectHorizontalDragGestures(
                    onDragStart = {
                        anchor = currentPosition.coerceIn(0L, duration)
                        target = anchor
                        distance = 0f
                        previewAction(anchor)
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        distance += amount
                        target = GestureMath.scrub(anchor, duration, distance, size.width.toFloat())
                        previewAction(target)
                    },
                    onDragEnd = { seekAction(target); previewAction(null) },
                    onDragCancel = { previewAction(null) }
                )
            } finally { previewAction(null) }
        }) {
        val inset = 6.dp.toPx()
        val end = (size.width - inset).coerceAtLeast(inset)
        val x = inset + (end - inset) * fraction
        val center = size.height / 2
        drawLine(Color.White.copy(alpha = .35f), Offset(inset, center), Offset(end, center), 3.dp.toPx(), StrokeCap.Round)
        drawLine(Color(0xFFFF0033), Offset(inset, center), Offset(x, center), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(Color(0xFFFF0033), 6.dp.toPx(), Offset(x, center))
    }
}
