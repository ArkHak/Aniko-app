package com.aniko.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import coil3.memory.MemoryCache
import com.aniko.ui.theme.AnixThemeTokens
import com.aniko.ui.transition.sharedPosterSource

/**
 * Постер релиза со скруглением и фиксированным соотношением сторон.
 *
 * @param width Фиксированная ширина постера. `null` означает, что ширину диктует
 * родительский `Modifier` (нужно для ячеек grid-раскладок вроде `EpisodeGrid`/
 * `HorizontalPosterRail`, Фаза 6) — в этом случае `.width(...)` не применяется вовсе.
 * @param aspectRatio Соотношение сторон постера, по умолчанию — токен
 * [com.aniko.ui.theme.AnixDimens.posterAspectRatio].
 * @param transitionReleaseId id тайтла для перелёта постера в экран тайтла (P17.T4,
 * [sharedPosterSource]); `null` — постер в переходе не участвует.
 */
@Suppress("LongParameterList") // transitionReleaseId (P17.T4) — опциональный, с дефолтом; остальные — прежние.
@Composable
fun AnixPoster(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    width: Dp? = AnixThemeTokens.dimens.posterWidth,
    aspectRatio: Float = AnixThemeTokens.dimens.posterAspectRatio,
    transitionReleaseId: Int? = null,
) {
    val dimens = AnixThemeTokens.dimens
    val shape = RoundedCornerShape(dimens.cornerM)
    val posterDescription = contentDescription
    // Ключ загруженной картинки — обложке экрана тайтла для первых кадров перелёта (P17.T4).
    var memoryCacheKey by remember(url) { mutableStateOf<MemoryCache.Key?>(null) }

    AnixAsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
            modifier
                .let { base -> if (width != null) base.width(width) else base }
                .aspectRatio(aspectRatio)
                // До clip: в оверлее перехода рисуется уже скруглённый постер.
                .let { base ->
                    if (transitionReleaseId != null) {
                        base.sharedPosterSource(transitionReleaseId, url, memoryCacheKey)
                    } else {
                        base
                    }
                }.clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant, shape)
                // На устройстве (Фаза 11, T9) подтверждено дампом accessibility-дерева: Coil
                // `AsyncImage` рисует картинку внутренним дочерним узлом, чей `contentDescription`
                // не сливается автоматически с узлом [modifier] (на котором висит
                // `combinedClickable` вызывающей стороны — `TitleCard`/`ReleaseCard`) — TalkBack
                // фокусировал кликабельный узел БЕЗ имени. Обычный `semantics(mergeDescendants =
                // true)` здесь не сработал (проверено на эмуляторе), `clearAndSetSemantics`
                // задаёт имя напрямую на узле, где реально висит клик.
                .let { base ->
                    if (posterDescription != null) {
                        base.clearAndSetSemantics { this.contentDescription = posterDescription }
                    } else {
                        base
                    }
                },
        onMemoryCacheKey = if (transitionReleaseId != null) ({ memoryCacheKey = it }) else null,
    )
}
