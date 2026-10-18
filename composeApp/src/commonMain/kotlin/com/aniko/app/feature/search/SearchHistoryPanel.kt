package com.aniko.app.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.theme.AnixThemeTokens

/**
 * Выпадающая панель истории поиска (P17, волна 2) — рисуется поверх выдачи, пока поле поиска в
 * фокусе (см. [CatalogScreenContent]): при пустом поле — «Недавние запросы» с кнопкой
 * «Очистить», при вводе — подсказки из истории, содержащие введённый текст
 * ([SearchState.historySuggestions]). Поверх, а не над выдачей, — чтобы сетка не «прыгала»
 * при получении/потере фокуса.
 *
 * Каждая строка — область ≥ 48.dp: тап подставляет запрос ([onSelect]), ✕ удаляет его из
 * истории ([onRemove], отдельный узел с доступным именем «Удалить из истории: …»).
 *
 * @param showHeader `true` — показать заголовок и «Очистить» (режим «Недавние», пустое поле).
 */
@Suppress("LongParameterList")
@Composable
internal fun SearchHistoryPanel(
    entries: List<String>,
    showHeader: Boolean,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val strings = LocalStrings.current
    Surface(
        modifier =
            modifier
                .widthIn(max = PANEL_MAX_WIDTH)
                .fillMaxWidth()
                .padding(horizontal = dimens.spaceM)
                .testTag(SEARCH_HISTORY_PANEL_TAG),
        shape = RoundedCornerShape(dimens.cornerM),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.padding(vertical = dimens.spaceXs)) {
            if (showHeader) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = dimens.spaceM, end = dimens.spaceXs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings.searchHistoryTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    TextButton(
                        onClick = onClear,
                        modifier = Modifier.heightIn(min = dimens.minTouchTarget),
                    ) {
                        Text(strings.searchHistoryClear)
                    }
                }
            }
            entries.forEach { entry ->
                SearchHistoryRow(
                    entry = entry,
                    removeDescription = strings.searchHistoryRemoveContentDescription(entry),
                    onSelect = { onSelect(entry) },
                    onRemove = { onRemove(entry) },
                )
            }
        }
    }
}

@Composable
private fun SearchHistoryRow(
    entry: String,
    removeDescription: String,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val dimens = AnixThemeTokens.dimens
    val hint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = dimens.minTouchTarget)
                .clickable(role = Role.Button, onClick = onSelect)
                .padding(start = dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        AnixIcon(name = "search", contentDescription = null, modifier = Modifier.size(ICON_SIZE), tint = hint)
        Spacer(Modifier.width(dimens.space12))
        Text(
            text = entry,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier =
                Modifier
                    .size(dimens.minTouchTarget)
                    .clickable(onClick = onRemove)
                    .clearAndSetSemantics {
                        contentDescription = removeDescription
                        role = Role.Button
                    },
            contentAlignment = Alignment.Center,
        ) {
            AnixIcon(name = "close", contentDescription = null, modifier = Modifier.size(ICON_SIZE), tint = hint)
        }
    }
}

/** `testTag` панели истории для UI-тестов. */
internal const val SEARCH_HISTORY_PANEL_TAG = "catalog_search_history"

private val PANEL_MAX_WIDTH = 560.dp
private val ICON_SIZE = 20.dp
