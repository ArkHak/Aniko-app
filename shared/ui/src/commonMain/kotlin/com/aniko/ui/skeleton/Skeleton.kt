package com.aniko.ui.skeleton

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.theme.AnixThemeTokens

/**
 * Прогресс бегущего блика (0..1) общего [SkeletonContainer]; `null` вне контейнера — статичная
 * заливка. `State`, а не значение: блоки читают его в фазе отрисовки ([skeleton]), поэтому
 * анимация не вызывает рекомпозиций — только перерисовку.
 */
private val LocalSkeletonProgress = staticCompositionLocalOf<State<Float>?> { null }

/**
 * Контейнер скелетона (P17.T3): одна анимация блика на весь экран/секцию, а не на каждый блок, и
 * одна семантическая нода «Загрузка» для скринридера (сами блоки — декоративные). При системном
 * «уменьшить движение» ([rememberReduceMotion]) блик не бежит — статичная заливка.
 */
@Composable
fun SkeletonContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val loading = LocalStrings.current.commonLoading
    val progress: State<Float> =
        if (rememberReduceMotion()) {
            remember { mutableFloatStateOf(-1f) }
        } else {
            rememberInfiniteTransition(label = "skeleton").animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec =
                    infiniteRepeatable(tween(SHIMMER_DURATION_MS, easing = LinearEasing), RepeatMode.Restart),
                label = "skeletonShimmer",
            )
        }
    Box(modifier = modifier.clearAndSetSemantics { contentDescription = loading }) {
        CompositionLocalProvider(LocalSkeletonProgress provides progress) { content() }
    }
}

/**
 * Заливка-заглушка формы [shape]: приглушённый `onSurface` (читается в обеих темах) и, внутри
 * [SkeletonContainer], диагональный блик, пробегающий слева направо.
 */
@Composable
fun Modifier.skeleton(shape: Shape = RoundedCornerShape(AnixThemeTokens.dimens.cornerS)): Modifier {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val base = onSurface.copy(alpha = BASE_ALPHA)
    val highlight = onSurface.copy(alpha = HIGHLIGHT_ALPHA)
    val progress = LocalSkeletonProgress.current
    return clip(shape).drawBehind {
        drawRect(base)
        val p = progress?.value ?: return@drawBehind
        if (p < 0f) return@drawBehind
        val band = size.width * BAND_FRACTION
        val x = -band + (size.width + band * 2) * p
        drawRect(
            Brush.linearGradient(
                colors = listOf(Color.Transparent, highlight, Color.Transparent),
                start = Offset(x - band, 0f),
                end = Offset(x + band, size.height),
            ),
        )
    }
}

/** Прямоугольный блок-заглушка. */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(AnixThemeTokens.dimens.cornerS),
) {
    Box(modifier = modifier.skeleton(shape))
}

/** Строка текста-заглушка высотой [height] на долю [widthFraction] ширины. */
@Composable
fun SkeletonLine(
    widthFraction: Float = 1f,
    height: Dp = TEXT_LINE_HEIGHT,
    modifier: Modifier = Modifier,
) {
    SkeletonBox(modifier = modifier.fillMaxWidth(widthFraction).height(height), shape = RoundedCornerShape(height / 2))
}

/**
 * Карточка-постер: постер с пропорцией токена + две строки названия — та же форма, что у
 * `TitleCard` в сетке (две строки зарезервированы и там, поэтому при приходе данных ничего не
 * прыгает). [width] `null` — на всю ширину ячейки.
 */
@Composable
fun PosterCardSkeleton(
    modifier: Modifier = Modifier,
    width: Dp? = null,
) {
    val dimens = AnixThemeTokens.dimens
    val sized = if (width != null) modifier.width(width) else modifier.fillMaxWidth()
    Column(modifier = sized, verticalArrangement = Arrangement.spacedBy(dimens.spaceXs)) {
        SkeletonBox(
            modifier = Modifier.fillMaxWidth().aspectRatio(dimens.posterAspectRatio),
            shape = RoundedCornerShape(dimens.cornerM),
        )
        SkeletonLine(widthFraction = 0.9f, modifier = Modifier.padding(top = dimens.spaceXs))
        SkeletonLine(widthFraction = 0.6f)
    }
}

/** Горизонтальная рельса постеров: [count] карточек шириной [posterWidth]. */
@Composable
fun PosterRailSkeleton(
    posterWidth: Dp,
    modifier: Modifier = Modifier,
    count: Int = RAIL_PLACEHOLDER_COUNT,
) {
    val dimens = AnixThemeTokens.dimens
    SkeletonContainer(modifier = modifier) {
        // Неактивный horizontalScroll — та же раскладка, что у настоящей ленты: карточки получают
        // свою ширину, а не делят оставшееся место (иначе хвостовые сжимались до нуля и
        // aspectRatio раздувал их по высоте), лишнее просто уходит за край.
        Row(
            modifier =
                Modifier
                    .horizontalScroll(rememberScrollState(), enabled = false)
                    .padding(horizontal = dimens.spaceM),
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
        ) {
            repeat(count) { PosterCardSkeleton(width = posterWidth) }
        }
    }
}

/**
 * Сетка постеров с той же колоночностью ([columns]), отступами и зазором, что у настоящей сетки
 * экрана, — данные встают ровно на места заглушек. Скролл выключен: это заглушка.
 */
@Composable
fun PosterGridSkeleton(
    columns: GridCells,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    gap: Dp = AnixThemeTokens.dimens.spaceS,
    count: Int = GRID_PLACEHOLDER_COUNT,
) {
    SkeletonContainer(modifier = modifier) {
        LazyVerticalGrid(
            columns = columns,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            userScrollEnabled = false,
        ) {
            items(count) { PosterCardSkeleton() }
        }
    }
}

/**
 * Строка списка в духе `ProgressRow`: миниатюра-постер слева + три строки текста справа.
 * [thumbWidth] — ширина миниатюры.
 */
@Composable
fun ListRowSkeleton(
    modifier: Modifier = Modifier,
    thumbWidth: Dp = AnixThemeTokens.dimens.posterWidthS,
) {
    val dimens = AnixThemeTokens.dimens
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(dimens.space12)) {
        SkeletonBox(
            modifier = Modifier.width(thumbWidth).aspectRatio(dimens.posterAspectRatio),
            shape = RoundedCornerShape(dimens.cornerS),
        )
        Column(
            modifier = Modifier.weight(1f).padding(top = dimens.spaceXs),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
        ) {
            SkeletonLine(widthFraction = 0.85f, height = TITLE_LINE_HEIGHT)
            SkeletonLine(widthFraction = 0.5f)
            SkeletonLine(widthFraction = 0.35f)
        }
    }
}

/** Список из [count] строк [ListRowSkeleton]. */
@Composable
fun ListSkeleton(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(AnixThemeTokens.dimens.spaceM),
    count: Int = LIST_PLACEHOLDER_COUNT,
) {
    val dimens = AnixThemeTokens.dimens
    SkeletonContainer(modifier = modifier) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
        ) {
            repeat(count) { ListRowSkeleton() }
        }
    }
}

private const val SHIMMER_DURATION_MS = 1_300
private const val BASE_ALPHA = 0.07f
private const val HIGHLIGHT_ALPHA = 0.10f
private const val BAND_FRACTION = 0.35f
private const val RAIL_PLACEHOLDER_COUNT = 8
private const val GRID_PLACEHOLDER_COUNT = 18
private const val LIST_PLACEHOLDER_COUNT = 8
private val TEXT_LINE_HEIGHT = 12.dp
private val TITLE_LINE_HEIGHT = 16.dp
