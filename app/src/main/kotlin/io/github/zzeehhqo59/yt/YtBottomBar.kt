package io.github.zzeehhqo59.yt

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

@Composable
fun YtBottomBar(selected: Destination, onSelect: (Destination) -> Unit) {
    Surface {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding()) {
                val cellWidth = maxWidth / Destination.entries.size
                val markerWidth = minOf(56.dp, cellWidth - 8.dp).coerceAtLeast(0.dp)
                val markerX = animateDpAsState(
                    cellWidth * Destination.entries.indexOf(selected) + (cellWidth - markerWidth) / 2,
                    tween(200), label = "navigation marker")
                Box(Modifier.offset { IntOffset(markerX.value.roundToPx(), 5.dp.roundToPx()) }
                    .width(markerWidth).height(32.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = .12f), RoundedCornerShape(16.dp)))
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    Destination.entries.forEach { destination ->
                        val active = destination == selected
                        val color = animateColorAsState(
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            tween(160), label = "navigation tint")
                        val scale = animateFloatAsState(if (active) 1.06f else 1f, tween(180), label = "navigation icon")
                        Column(Modifier.weight(1f).heightIn(min = 60.dp)
                            .selectable(active, role = Role.Tab, onClick = { onSelect(destination) })
                            .padding(vertical = 5.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) {
                                Icon(painterResource(destination.icon), contentDescription = null, tint = color.value,
                                    modifier = Modifier.size(24.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value })
                            }
                            Text(stringResource(destination.label), style = MaterialTheme.typography.labelSmall,
                                color = color.value, textAlign = TextAlign.Center,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}
