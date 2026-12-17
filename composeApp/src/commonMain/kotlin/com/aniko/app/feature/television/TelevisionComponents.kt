package com.aniko.app.feature.television

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aniko.model.Release
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.component.AnixPoster
import com.aniko.ui.component.TopEndRatingBadge

/** Единый 10-foot фокус: заметная рамка и увеличение без изменения геометрии соседних элементов. */
@Suppress("LongParameterList") // Базовый TV-примитив объединяет клик, контекстное действие и фокус.
@Composable
internal fun Modifier.televisionFocusable(
    onClick: () -> Unit,
    shape: Shape = RoundedCornerShape(TV_FOCUS_CORNER),
    focusedScale: Float = TV_FOCUSED_SCALE,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onFocusChanged: (Boolean) -> Unit = {},
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(targetValue = if (focused) focusedScale else 1f, label = "tvFocusScale")
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }.border(
            width = if (focused) TV_FOCUSED_BORDER else TV_RESTING_BORDER,
            color = if (focused) MaterialTheme.colorScheme.primary else Color.Transparent,
            shape = shape,
        ).onFocusChanged {
            focused = it.hasFocus
            onFocusChanged(it.hasFocus)
        }.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = onLongClickLabel,
        )
}

/** Постерная карточка с крупным названием, рейтингом и D-pad/Enter активацией всей ячейки. */
@Composable
internal fun TelevisionReleaseCard(
    release: Release,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val shape = RoundedCornerShape(TV_CARD_CORNER)
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(
                    if (focused) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                    shape,
                ).televisionFocusable(
                    onClick = onClick,
                    shape = shape,
                    onFocusChanged = { focused = it },
                ).padding(TV_CARD_INNER_PADDING),
        verticalArrangement = Arrangement.spacedBy(TV_CARD_TEXT_GAP),
    ) {
        Box(
            modifier =
                Modifier
                    .clip(shape)
                    .background(if (focused) Color.White else Color.Transparent)
                    .padding(TV_CARD_POSTER_BORDER),
        ) {
            AnixPoster(
                url = release.posterUrl,
                contentDescription = null,
                width = null,
                modifier = Modifier.fillMaxWidth(),
                transitionReleaseId = release.id,
            )
            release.grade?.let { grade ->
                TopEndRatingBadge(
                    grade = grade,
                    modifier = Modifier.align(Alignment.TopEnd).padding(TV_RATING_INSET),
                )
            }
        }
        Text(
            text = release.title,
            style = MaterialTheme.typography.titleSmall,
            color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Горизонтальная TV-рельса. Последние видимые элементы заранее запрашивают следующую страницу. */
@Suppress("LongParameterList") // Заголовок, элементы, навигация и опциональные подпись/пагинация рельсы.
@Composable
internal fun TelevisionReleaseRail(
    title: String,
    items: List<Release>,
    onReleaseClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitleOf: (Release) -> String? = { null },
    onLoadMore: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().focusGroup(),
        verticalArrangement = Arrangement.spacedBy(TV_SECTION_TITLE_GAP),
    ) {
        TelevisionSectionTitle(title = title, modifier = Modifier.padding(horizontal = TV_CONTENT_PADDING))
        LazyRow(
            contentPadding = PaddingValues(horizontal = TV_CONTENT_PADDING),
            horizontalArrangement = Arrangement.spacedBy(TV_CARD_GAP),
        ) {
            itemsIndexed(items, key = { _, release -> release.id }) { index, release ->
                if (index >= items.size - TV_PREFETCH_THRESHOLD) onLoadMore?.invoke()
                TelevisionReleaseCard(
                    release = release,
                    subtitle = subtitleOf(release),
                    onClick = { onReleaseClick(release.id) },
                    // Явная ширина обязательна: внутри LazyRow текст иначе получает бесконечные constraints.
                    modifier = Modifier.width(TV_CARD_WIDTH).heightIn(min = TV_CARD_MIN_HEIGHT),
                )
            }
        }
    }
}

@Composable
internal fun TelevisionSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

@Suppress("LongParameterList") // Единая TV-кнопка: действие, выбор, основной стиль и опциональная иконка.
@Composable
internal fun TelevisionActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    prominent: Boolean = false,
    icon: String? = null,
) {
    val shape = RoundedCornerShape(TV_ACTION_CORNER)
    val backgroundColor =
        when {
            prominent -> Color.White
            selected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = TV_ACTION_BACKGROUND_ALPHA)
        }
    val contentColor =
        when {
            prominent -> Color.Black
            selected -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        }
    Box(
        modifier =
            modifier
                .clip(shape)
                .background(backgroundColor, shape)
                .televisionFocusable(onClick = onClick, shape = shape, focusedScale = TV_ACTION_FOCUSED_SCALE)
                .padding(horizontal = TV_ACTION_HORIZONTAL_PADDING, vertical = TV_ACTION_VERTICAL_PADDING),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(TV_ACTION_CONTENT_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon?.let {
                AnixIcon(
                    name = it,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(TV_ACTION_ICON_SIZE),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun TelevisionSectionMessage(
    message: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = TV_CONTENT_PADDING),
        horizontalArrangement = Arrangement.spacedBy(TV_CARD_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (retryLabel != null && onRetry != null) {
            TelevisionActionButton(text = retryLabel, onClick = onRetry)
        }
    }
}

internal val TV_CONTENT_PADDING = 32.dp
internal val TV_CARD_WIDTH = 156.dp
private val TV_CARD_MIN_HEIGHT = 290.dp
private val TV_CARD_GAP = 16.dp
private val TV_CARD_INNER_PADDING = 5.dp
private val TV_CARD_POSTER_BORDER = 3.dp
private val TV_CARD_TEXT_GAP = 8.dp
private val TV_SECTION_TITLE_GAP = 12.dp
private val TV_CARD_CORNER = 14.dp
private val TV_FOCUS_CORNER = 14.dp
private val TV_RATING_INSET = 8.dp
private val TV_FOCUSED_BORDER = 3.dp
private val TV_RESTING_BORDER = 1.dp
private val TV_ACTION_CORNER = 14.dp
private val TV_ACTION_HORIZONTAL_PADDING = 22.dp
private val TV_ACTION_VERTICAL_PADDING = 14.dp
private val TV_ACTION_ICON_SIZE = 22.dp
private val TV_ACTION_CONTENT_GAP = 8.dp
private const val TV_ACTION_BACKGROUND_ALPHA = 0.14f
private const val TV_FOCUSED_SCALE = 1.055f
private const val TV_ACTION_FOCUSED_SCALE = 1.04f
private const val TV_PREFETCH_THRESHOLD = 3
