package com.aniko.app.feature.television

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.feature.search.CatalogTab
import com.aniko.app.feature.search.SearchEffect
import com.aniko.app.feature.search.SearchIntent
import com.aniko.app.feature.search.SearchState
import com.aniko.app.feature.search.SearchViewModel
import com.aniko.app.mvi.CollectEffects
import com.aniko.app.ui.rememberErrorSnackbar
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.testing.AnixTestTags
import org.koin.compose.viewmodel.koinViewModel

/** TV Catalog: поиск через системную IME, крупные табы и D-pad сетка постеров. */
@Composable
fun TelevisionCatalogScreen(
    onReleaseClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val showError = rememberErrorSnackbar()
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            is SearchEffect.ShowError -> showError(effect.error)
        }
    }
    TelevisionCatalogContent(
        state = state,
        onIntent = viewModel::dispatch,
        onReleaseClick = onReleaseClick,
        modifier = modifier,
    )
}

@Composable
private fun TelevisionCatalogContent(
    state: SearchState,
    onIntent: (SearchIntent) -> Unit,
    onReleaseClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Surface(
        color = Color.Transparent,
        modifier = modifier.fillMaxSize().testTag(AnixTestTags.SEARCH_SCREEN_ROOT),
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(top = TV_CATALOG_TOP_PADDING)) {
            Text(
                text = strings.navCatalog,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = TV_CONTENT_PADDING),
            )
            TelevisionCatalogToolbar(state = state, onIntent = onIntent)

            val paging = state.pagingState
            when {
                paging.isLoading && paging.items.isEmpty() ->
                    TelevisionCatalogMessage(message = strings.commonLoading, modifier = Modifier.weight(1f))
                paging.error != null && paging.items.isEmpty() ->
                    TelevisionCatalogMessage(
                        message = strings.searchError,
                        retryLabel = strings.commonRetry,
                        onRetry = { onIntent(SearchIntent.Retry) },
                        modifier = Modifier.weight(1f),
                    )
                paging.items.isEmpty() ->
                    TelevisionCatalogMessage(message = strings.catalogEmptyResults, modifier = Modifier.weight(1f))
                else ->
                    TelevisionCatalogGrid(
                        state = state,
                        onIntent = onIntent,
                        onReleaseClick = onReleaseClick,
                        modifier = Modifier.weight(1f),
                    )
            }
        }
    }
}

@Composable
private fun TelevisionCatalogToolbar(
    state: SearchState,
    onIntent: (SearchIntent) -> Unit,
) {
    val strings = LocalStrings.current
    OutlinedTextField(
        value = state.query,
        onValueChange = { onIntent(SearchIntent.QueryChanged(it)) },
        modifier = Modifier.fillMaxWidth().televisionTextFieldNavigation().padding(TV_CONTENT_PADDING),
        textStyle = MaterialTheme.typography.titleMedium,
        shape = RoundedCornerShape(TV_CATALOG_SEARCH_CORNER),
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor =
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = TV_CATALOG_SEARCH_RESTING_ALPHA),
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = Color.Transparent,
            ),
        placeholder = { Text(strings.searchPlaceholder) },
        leadingIcon = {
            AnixIcon(name = "search", contentDescription = strings.searchIconContentDescription)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onIntent(SearchIntent.QuerySubmitted) }),
    )
    Row(
        modifier = Modifier.padding(horizontal = TV_CONTENT_PADDING),
        horizontalArrangement = Arrangement.spacedBy(TV_CATALOG_TAB_GAP),
    ) {
        CatalogTab.entries.forEach { tab ->
            TelevisionActionButton(
                text = if (tab == CatalogTab.All) strings.catalogTabAll else strings.catalogTabNew,
                selected = state.tab == tab,
                onClick = { onIntent(SearchIntent.TabSelected(tab)) },
            )
        }
    }
}

@Composable
private fun TelevisionCatalogGrid(
    state: SearchState,
    onIntent: (SearchIntent) -> Unit,
    onReleaseClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val items = state.pagingState.items
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = TV_CATALOG_MIN_CELL_WIDTH),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(TV_CONTENT_PADDING),
        horizontalArrangement = Arrangement.spacedBy(TV_CATALOG_GRID_GAP),
        verticalArrangement = Arrangement.spacedBy(TV_CATALOG_GRID_GAP),
    ) {
        itemsIndexed(items, key = { _, release -> release.id }) { index, release ->
            if (index >= items.size - TV_CATALOG_PREFETCH_THRESHOLD) onIntent(SearchIntent.LoadMore)
            TelevisionReleaseCard(
                release = release,
                onClick = {
                    onIntent(SearchIntent.ResultOpened)
                    onReleaseClick(release.id)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.pagingState.isLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = strings.commonLoading,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(TV_CATALOG_LOADING_PADDING),
                )
            }
        }
    }
}

@Composable
private fun TelevisionCatalogMessage(
    message: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TelevisionSectionMessage(
            message = message,
            retryLabel = retryLabel,
            onRetry = onRetry,
        )
    }
}

private val TV_CATALOG_TOP_PADDING = 24.dp
private val TV_CATALOG_SEARCH_CORNER = 16.dp
private val TV_CATALOG_TAB_GAP = 12.dp
private val TV_CATALOG_GRID_GAP = 16.dp
private val TV_CATALOG_MIN_CELL_WIDTH = 156.dp
private val TV_CATALOG_LOADING_PADDING = 24.dp
private const val TV_CATALOG_SEARCH_RESTING_ALPHA = 0.72f
private const val TV_CATALOG_PREFETCH_THRESHOLD = 5
