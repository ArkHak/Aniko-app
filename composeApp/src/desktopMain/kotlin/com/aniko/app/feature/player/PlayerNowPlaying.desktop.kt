package com.aniko.app.feature.player

import androidx.compose.runtime.Composable
import com.aniko.player.EmbedVideoController

/** Desktop: «Сейчас играет» macOS не публикуется — см. KDoc expect-объявления. */
@Composable
actual fun PlayerNowPlaying(
    metadata: NowPlayingMetadata?,
    controller: EmbedVideoController,
    onNext: (() -> Unit)?,
    onPrevious: (() -> Unit)?,
) = Unit
