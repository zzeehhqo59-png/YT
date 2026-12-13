package io.github.zzeehhqo59.yt.feature.watch

import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView

@androidx.annotation.OptIn(UnstableApi::class)
fun applyCaptionAppearance(view: PlayerView, state: WatchState) {
    val value = state.captionAppearance
    view.subtitleView?.apply {
        setApplyEmbeddedStyles(false)
        setApplyEmbeddedFontSizes(false)
        setFractionalTextSize(0.0533f * value.size / 100f)
        val alpha = (value.background * 255 / 100).coerceIn(0, 255)
        val foreground = (value.color and 0x00FFFFFF) or ((value.opacity * 255 / 100).coerceIn(0, 255) shl 24)
        setStyle(CaptionStyleCompat(foreground, alpha shl 24, 0,
            CaptionStyleCompat.EDGE_TYPE_OUTLINE, android.graphics.Color.BLACK, null))
    }
}
