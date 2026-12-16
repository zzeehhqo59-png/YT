package io.github.zzeehhqo59.yt

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun YtBottomBar(selected: Destination, onSelect: (Destination) -> Unit) {
    Surface {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().navigationBarsPadding().selectableGroup()) {
                Destination.entries.forEach { destination ->
                    val active = destination == selected
                    val scale by animateFloatAsState(if (active) 1.08f else 1f,
                        animationSpec = spring(dampingRatio = .8f), label = "tab selection")
                    val color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(Modifier.weight(1f).heightIn(min = 56.dp).selectable(active, role = Role.Tab,
                        onClick = { onSelect(destination) }).padding(vertical = 7.dp, horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(painterResource(destination.icon), contentDescription = null, tint = color,
                            modifier = Modifier.size(24.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                        Text(stringResource(destination.label), style = MaterialTheme.typography.labelSmall,
                            color = color, textAlign = TextAlign.Center,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
