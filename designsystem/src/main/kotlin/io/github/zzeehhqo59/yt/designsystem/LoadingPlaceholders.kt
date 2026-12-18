package io.github.zzeehhqo59.yt.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp

/** Bounded, non-interactive placeholders. Existing content and retry/pagination states are untouched. */
@Composable
fun LoadingVideoPlaceholders(modifier: Modifier = Modifier, shortsGrid: Boolean = false) {
    val label = stringResource(R.string.yt_loading_content)
    Column(modifier.fillMaxWidth().clearAndSetSemantics {
        contentDescription = label
        liveRegion = LiveRegionMode.Polite
    }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (shortsGrid) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { PlaceholderBlock(Modifier.weight(1f).aspectRatio(9f / 16f), rounded = true) }
            }
        } else repeat(2) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                PlaceholderBlock(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        PlaceholderBlock(Modifier.fillMaxWidth(.9f).height(12.dp), true)
                        PlaceholderBlock(Modifier.fillMaxWidth(.72f).height(12.dp), true)
                        PlaceholderBlock(Modifier.fillMaxWidth(.5f).height(9.dp), true)
                    }
                }
            }
        }
    }
}

@Composable
fun LoadingCommentPlaceholders(modifier: Modifier = Modifier) {
    val label = stringResource(R.string.yt_loading_content)
    Column(modifier.fillMaxWidth().clearAndSetSemantics {
        contentDescription = label
        liveRegion = LiveRegionMode.Polite
    }, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    PlaceholderBlock(Modifier.fillMaxWidth(.40f).height(9.dp), true)
                    PlaceholderBlock(Modifier.fillMaxWidth(.95f).height(11.dp), true)
                    PlaceholderBlock(Modifier.fillMaxWidth(.74f).height(11.dp), true)
                }
            }
        }
    }
}

@Composable
private fun PlaceholderBlock(modifier: Modifier, rounded: Boolean = false) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant,
        RoundedCornerShape(if (rounded) 6.dp else 0.dp)))
}
