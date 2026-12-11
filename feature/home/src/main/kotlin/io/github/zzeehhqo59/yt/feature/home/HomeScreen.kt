package io.github.zzeehhqo59.yt.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.zzeehhqo59.yt.designsystem.FeatureStatus

@Composable
fun HomeScreen() {
    FeatureStatus(stringResource(R.string.home_title), stringResource(R.string.home_status))
}
