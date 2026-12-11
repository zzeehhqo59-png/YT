package io.github.zzeehhqo59.yt.feature.shorts

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.zzeehhqo59.yt.designsystem.FeatureStatus

@Composable
fun ShortsScreen() {
    FeatureStatus(stringResource(R.string.shorts_title), stringResource(R.string.shorts_status))
}
