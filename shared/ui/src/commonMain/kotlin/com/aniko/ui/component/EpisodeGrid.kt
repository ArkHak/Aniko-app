package com.aniko.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aniko.model.Episode
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.theme.AnixThemeTokens

/**
 * Сетка номеров серий. Встраивается в `ReleaseDetailsScreen`, у которого корневой `Column`
 * уже прокручивается (`Modifier.verticalScroll`, см. `ReleaseDetailsScreen.kt`) — вложенный
 * ленивый список того же направления скролла (`LazyVerticalGrid`) упал бы с ошибкой
 * бесконечной высоты во время measure-прохода. `FlowRow` не ленивый (меряет всех детей сразу),
 * поэтому переносится в такой контейнер без проблем; для реалистичного числа серий одного
 * релиза (десятки, изредка сотни у долгих тайтлов) это не узкое место. `FlowRow` в
 * `compose.foundation` этой версии (Compose Multiplatform 1.11.1) — стабильный публичный API,
 * `ExperimentalLayoutApi` не требуется (проверено компиляцией).
 *
 * [initialFocusRequester] — опциональный входной фокус для D-pad: запрашивается у текущей серии
 * ([currentPosition]), а если её нет — у первой. По умолчанию сетка не управляет фокусом.
 */
@Suppress("LongParameterList") // Публичная сигнатура зафиксирована брифом P6.T8: episodes/
// onEpisodeClick обязательны, currentPosition/isFiller/cellMinSize/onEpisodeLongClick/
// initialFocusRequester — опциональные точки расширения с дефолтами.
@Composable
fun EpisodeGrid(
    episodes: List<Episode>,
    onEpisodeClick: (Episode) -> Unit,
    modifier: Modifier = Modifier,
    currentPosition: Int? = null,
    isFiller: (Episode) -> Boolean = { false },
    cellMinSize: Dp = AnixThemeTokens.dimens.episodeCellMinSize,
    onEpisodeLongClick: ((Episode) -> Unit)? = null,
    initialFocusRequester: FocusRequester? = null,
) {
    val dimens = AnixThemeTokens.dimens
    val initialFocusPosition =
        currentPosition?.takeIf { position -> episodes.any { it.position == position } }
            ?: episodes.firstOrNull()?.position

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
    ) {
        episodes.forEach { episode ->
            val focusModifier =
                initialFocusRequester
                    ?.takeIf { episode.position == initialFocusPosition }
                    ?.let { requester ->
                        LaunchedEffect(requester) { requester.requestFocus() }
                        Modifier.focusRequester(requester)
                    } ?: Modifier
            EpisodeCell(
                episode = episode,
                modifier = focusModifier,
                isCurrent = currentPosition == episode.position,
                isFiller = isFiller(episode),
                cellMinSize = cellMinSize,
                onClick = { onEpisodeClick(episode) },
                onLongClick = onEpisodeLongClick?.let { callback -> { callback(episode) } },
            )
        }
    }
}

/**
 * Номер серии для показа пользователю. [Episode.position] — это ключ API (`episode/target/...`),
 * а не человеческий номер: хосты несогласованы (у Kodik нумерация с 1, у Sibnet — с 0), зато
 * человеческий номер приходит в [Episode.name] («1 серия»). Берём первое число из имени; если
 * его нет (нештатные имена) — сырой [Episode.position] как последний фолбэк.
 */
fun Episode.displayNumber(): String = name?.let { EPISODE_NAME_NUMBER_REGEX.find(it)?.value } ?: position.toString()

private val EPISODE_NAME_NUMBER_REGEX = Regex("""\d+""")

// Приватная функция, зеркалит параметры публичного EpisodeGrid (см. @Suppress выше по файлу)
// плюс onLongClick, добавленный аддитивно в Фазе 7.
@Suppress("LongParameterList")
@Composable
private fun EpisodeCell(
    episode: Episode,
    modifier: Modifier,
    isCurrent: Boolean,
    isFiller: Boolean,
    cellMinSize: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val dimens = AnixThemeTokens.dimens
    val strings = LocalStrings.current
    val shape = RoundedCornerShape(dimens.cornerS)
    val alpha = if (isFiller) FILLER_ALPHA else 1f
    val accent = MaterialTheme.colorScheme.primary

    // Track A (design-match-remaining-screens, 2026-09-04) [FIX]: раньше было ровно наоборот —
    // НЕпросмотренная серия получала подсветку `primaryContainer`, а просмотренная — нейтральный
    // `surfaceVariant`. Разметка макета (`showDetail`/episodes) требует обратного: просмотренная
    // серия — accent(primary)-тинт подложки/бордера, непросмотренная — просто нейтральная ячейка
    // с тонким бордером `overlay09`. Использует `MaterialTheme.colorScheme.primary` напрямую —
    // после Track A он равен accent-токену макета (см. `AnixPalette.PrimaryDark`/`PrimaryLight`,
    // `Color.kt`), отдельного alias-токена в [AnixThemeTokens.colors] под "accent" нет.
    val containerColor =
        if (episode.isWatched) {
            accent.copy(alpha = WATCHED_BACKGROUND_ALPHA)
        } else {
            Color.Transparent
        }
    val contentColor =
        if (episode.isWatched) {
            AnixThemeTokens.colors.primaryText
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    val borderColor =
        when {
            isCurrent -> accent
            episode.isWatched -> accent.copy(alpha = WATCHED_BORDER_ALPHA)
            else -> AnixThemeTokens.colors.overlay09
        }
    val borderWidth = if (isCurrent) CURRENT_BORDER_WIDTH else DEFAULT_BORDER_WIDTH
    val contentDescription =
        if (episode.isWatched) {
            strings.episodeWatchedContentDescription
        } else {
            strings.episodeUnwatchedContentDescription
        }

    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = cellMinSize, minHeight = cellMinSize)
                .clip(shape)
                .background(containerColor.copy(alpha = containerColor.alpha * alpha), shape)
                .border(BorderStroke(borderWidth, borderColor.copy(alpha = borderColor.alpha * alpha)), shape)
                .semantics { this.contentDescription = contentDescription }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = episode.displayNumber(),
            color = contentColor.copy(alpha = alpha),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private val CURRENT_BORDER_WIDTH = 2.dp
private val DEFAULT_BORDER_WIDTH = 1.dp
private const val FILLER_ALPHA = 0.55f
private const val WATCHED_BACKGROUND_ALPHA = 0.22f
private const val WATCHED_BORDER_ALPHA = 0.5f
