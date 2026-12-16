package io.github.zzeehhqo59.yt.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp

/** Bounded placeholders only while an initial request is pending; no image requests. */
@Composable
fun VideoFeedSkeleton(modifier: Modifier = Modifier, shortGrid: Boolean = false) {
    val pulse = rememberInfiniteTransition(label = "feed loading")
    val alpha by pulse.animateFloat(
        initialValue = .75f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "placeholder opacity"
    )
    val color = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier.fillMaxWidth().clearAndSetSemantics {
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }.graphicsLayer { this.alpha = alpha }, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (shortGrid) {
            repeat(2) {
                Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(3) {
                        Box(Modifier.weight(1f).aspectRatio(9f / 16f)
                            .background(color, MaterialTheme.shapes.medium))
                    }
                }
            }
        } else repeat(3) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(color))
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).background(color, CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        PlaceholderLine(color, .92f)
                        PlaceholderLine(color, .70f)
                        PlaceholderLine(color, .45f)
                    }
                }
            }
        }
    }
}

@Composable
fun CommentLoadingSkeleton(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier.fillMaxWidth().clearAndSetSemantics {
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        repeat(4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(36.dp).background(color, CircleShape))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaceholderLine(color, .38f)
                    PlaceholderLine(color, .95f)
                    PlaceholderLine(color, .68f)
                }
            }
        }
    }
}

@Composable
private fun PlaceholderLine(color: Color, fraction: Float) {
    Box(Modifier.fillMaxWidth(fraction).height(12.dp).background(color, MaterialTheme.shapes.small))
}
