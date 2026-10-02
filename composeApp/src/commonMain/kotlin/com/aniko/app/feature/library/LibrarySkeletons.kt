package com.aniko.app.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aniko.data.librarypreferences.LibraryViewMode
import com.aniko.ui.adaptive.AnixWindowSize
import com.aniko.ui.skeleton.ListRowSkeleton
import com.aniko.ui.skeleton.ListSkeleton
import com.aniko.ui.skeleton.PosterGridSkeleton
import com.aniko.ui.skeleton.SkeletonContainer
import com.aniko.ui.theme.AnixThemeTokens

/**
 * P17.T3 — скелетон первой загрузки вкладки «Моих списков» на Compact/Medium: «Сетка постеров» —
 * те же адаптивные колонки и отступы, что у [LibraryPosterGrid]; «Список» — строки как у [LibraryRows].
 */
@Composable
internal fun LibraryCompactSkeleton(
    viewMode: LibraryViewMode,
    windowSize: AnixWindowSize,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val padding = libraryContentPadding(horizontal = dimens.spaceS)
    val minPosterWidth = if (windowSize.isTwoPane) dimens.posterWidthL else dimens.posterWidth
    if (viewMode == LibraryViewMode.Grid) {
        PosterGridSkeleton(
            columns = GridCells.Adaptive(minSize = minPosterWidth),
            contentPadding = padding,
            gap = dimens.spaceS,
            modifier = modifier,
        )
    } else {
        ListSkeleton(contentPadding = padding, modifier = modifier)
    }
}

/**
 * P17.T3 — скелетон первой загрузки на Expanded: «Сетка постеров» — колонки [LibraryPosterGrid]
 * (адаптивные по `posterWidthL`, зазор [LIBRARY_EXPANDED_GAP]); «Список» — карточки-строки в
 * [LIBRARY_EXPANDED_GRID_COLUMNS] колонки, как у [LibraryExpandedCards].
 */
@Composable
internal fun LibraryExpandedSkeleton(viewMode: LibraryViewMode) {
    val dimens = AnixThemeTokens.dimens
    val padding = libraryContentPadding(horizontal = dimens.spaceM)
    if (viewMode == LibraryViewMode.Grid) {
        PosterGridSkeleton(
            columns = GridCells.Adaptive(minSize = dimens.posterWidthL),
            contentPadding = padding,
            gap = LIBRARY_EXPANDED_GAP,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        SkeletonContainer(modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(LIBRARY_EXPANDED_GRID_COLUMNS),
                contentPadding = padding,
                horizontalArrangement = Arrangement.spacedBy(LIBRARY_EXPANDED_GAP),
                verticalArrangement = Arrangement.spacedBy(LIBRARY_EXPANDED_GAP),
                userScrollEnabled = false,
            ) {
                items(LIBRARY_EXPANDED_SKELETON_ROWS) { ListRowSkeleton() }
            }
        }
    }
}

/** Карточек-заглушек в скелетоне вида «Список» на Expanded. */
private const val LIBRARY_EXPANDED_SKELETON_ROWS = 12
