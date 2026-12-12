package io.github.zzeehhqo59.yt.feature.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.zzeehhqo59.yt.designsystem.FeatureStatus

@Composable
fun SubscriptionsScreen() {
    FeatureStatus(stringResource(R.string.subscriptions_title), stringResource(R.string.subscriptions_status))
}
