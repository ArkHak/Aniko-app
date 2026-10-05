package com.aniko.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.DefaultAlpha
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope.Companion.DefaultFilterQuality
import androidx.compose.ui.layout.ContentScale
import coil3.compose.LocalPlatformContext
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import coil3.memory.MemoryCache
import coil3.request.ImageRequest

/**
 * Обёртка над Coil `SubcomposeAsyncImage` с аниме-заглушкой [AnimeImagePlaceholder].
 *
 * Пока картинка грузится и при ошибке показывает статичную PNG-иллюстрацию (при загрузке — с
 * лёгкой пульсацией альфы, при ошибке — полностью статично); после успеха рендерит изображение
 * так же, как обычный `AsyncImage` (crossfade берётся из синглтон-конфигурации
 * [coil3.SingletonImageLoader], см. `App.kt`).
 *
 * Заменяет «голый» `AsyncImage` там, где важно не оставлять пустую/однотонную плашку во
 * время загрузки: постеры ([AnixPoster]), баннеры Home, hero-обложки, скриншоты, бейджи
 * достижений и т.п. Декоративные места (contentDescription = null) не меняют семантику —
 * заглушка не добавляет accessibility-узлов.
 *
 * @param placeholderMemoryCacheKey ключ уже загруженной картинки в памяти Coil (обычно та же
 * картинка меньшего размера, см. [onMemoryCacheKey] у источника): пока грузится [model], вместо
 * аниме-заглушки синхронно рисуется она. Нужно для перелёта постера (P17.T4) — обложка-цель
 * крупнее постера в списке, у Coil это другой размер запроса и промах мимо кэша, и без ключа
 * первые кадры перелёта показывали заглушку (найдено записью экрана Android-эмулятора).
 * @param onMemoryCacheKey получает ключ кэша после успешной загрузки (`null`, если картинка
 * в память не попала).
 */
@Suppress("LongParameterList") // Сигнатура намеренно повторяет Coil AsyncImage — это drop-in замена.
@Composable
fun AnixAsyncImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    alpha: Float = DefaultAlpha,
    colorFilter: ColorFilter? = null,
    filterQuality: FilterQuality = DefaultFilterQuality,
    placeholderMemoryCacheKey: MemoryCache.Key? = null,
    onMemoryCacheKey: ((MemoryCache.Key?) -> Unit)? = null,
) {
    val context = LocalPlatformContext.current
    val request =
        remember(context, model, placeholderMemoryCacheKey) {
            if (placeholderMemoryCacheKey == null) {
                model
            } else {
                ImageRequest
                    .Builder(context)
                    .data(model)
                    .placeholderMemoryCacheKey(placeholderMemoryCacheKey)
                    .build()
            }
        }
    SubcomposeAsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
        alpha = alpha,
        colorFilter = colorFilter,
        filterQuality = filterQuality,
        loading = { state ->
            // `state.painter` — синхронная заглушка из памяти по placeholderMemoryCacheKey.
            if (state.painter != null) {
                SubcomposeAsyncImageContent()
            } else {
                AnimeImagePlaceholder(modifier = Modifier.matchParentSize())
            }
        },
        error = { AnimeImagePlaceholder(modifier = Modifier.matchParentSize(), loading = false) },
        onSuccess = onMemoryCacheKey?.let { callback -> { state -> callback(state.result.memoryCacheKey) } },
    )
}
