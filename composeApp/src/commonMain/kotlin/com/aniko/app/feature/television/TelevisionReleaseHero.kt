package com.aniko.app.feature.television

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aniko.app.feature.release.ReleaseDetailsUiState
import com.aniko.app.feature.release.isLicensedPlaybackBlocked
import com.aniko.model.ListStatus
import com.aniko.model.Release
import com.aniko.ui.component.AnixAsyncImage
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.component.formatGrade
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.displayName

/** Кинематографичный hero с фоновым кадром, основными действиями и видимой кнопкой назад. */
@Composable
internal fun TelevisionReleaseHero(
    state: ReleaseDetailsUiState,
    onWatchClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val release = state.release ?: return
    val initialFocus = remember(release.id) { FocusRequester() }
    LaunchedEffect(release.id) { initialFocus.requestFocus() }

    Box(modifier = modifier.fillMaxWidth().height(TV_DETAILS_HERO_HEIGHT)) {
        AnixAsyncImage(
            model = state.details?.screenshotUrls?.firstOrNull() ?: release.posterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        TelevisionHeroScrim()
        TelevisionHeroBackButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.TopStart).padding(TV_CONTENT_PADDING),
        )
        TelevisionHeroContent(
            state = state,
            initialFocus = initialFocus,
            onWatchClick = onWatchClick,
            onToggleFavorite = onToggleFavorite,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun TelevisionHeroContent(
    state: ReleaseDetailsUiState,
    initialFocus: FocusRequester,
    onWatchClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val release = state.release ?: return
    Column(
        modifier =
            modifier
                .widthIn(max = TV_DETAILS_HERO_TEXT_MAX_WIDTH)
                .padding(horizontal = TV_CONTENT_PADDING, vertical = TV_DETAILS_HERO_TEXT_PADDING),
        verticalArrangement = Arrangement.spacedBy(TV_DETAILS_HERO_TEXT_GAP),
    ) {
        Text(
            text = release.title,
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        release.originalTitle
            ?.takeIf { it.isNotBlank() && it != release.title }
            ?.let { originalTitle ->
                Text(
                    text = originalTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = TV_DETAILS_SECONDARY_TEXT_ALPHA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        TelevisionReleaseMetadata(state = state)
        release.description
            ?.takeIf { it.isNotBlank() }
            ?.let { description ->
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = TV_DETAILS_SECONDARY_TEXT_ALPHA),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        TelevisionHeroActions(
            state = state,
            initialFocus = initialFocus,
            onWatchClick = onWatchClick,
            onToggleFavorite = onToggleFavorite,
        )
    }
}

@Composable
private fun TelevisionHeroActions(
    state: ReleaseDetailsUiState,
    initialFocus: FocusRequester,
    onWatchClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val release = state.release ?: return
    val strings = LocalStrings.current
    Row(horizontalArrangement = Arrangement.spacedBy(TV_DETAILS_ACTION_GAP)) {
        if (!state.isLicensedPlaybackBlocked) {
            TelevisionActionButton(
                text = if (state.isResolvingPlay) strings.commonLoading else strings.titleDetailWatch,
                prominent = true,
                icon = "play_arrow",
                onClick = { if (!state.isResolvingPlay) onWatchClick() },
                modifier = Modifier.focusRequester(initialFocus),
            )
        }
        TelevisionActionButton(
            text =
                if (release.isFavorite) {
                    strings.commonRemoveFromFavorites
                } else {
                    strings.commonAddToFavorites
                },
            selected = release.isFavorite,
            onClick = onToggleFavorite,
            modifier =
                if (state.isLicensedPlaybackBlocked) {
                    Modifier.focusRequester(initialFocus)
                } else {
                    Modifier
                },
        )
    }
}

@Composable
private fun TelevisionHeroScrim() {
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier =
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    TV_DETAILS_HERO_SCRIM_START to surface,
                    TV_DETAILS_HERO_SCRIM_MIDDLE to surface.copy(alpha = TV_DETAILS_HERO_SCRIM_ALPHA),
                    TV_DETAILS_HERO_SCRIM_END to Color.Transparent,
                ),
            ),
    )
    Box(
        modifier =
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    TV_DETAILS_HERO_BOTTOM_SCRIM_START to Color.Transparent,
                    TV_DETAILS_HERO_SCRIM_END to surface,
                ),
            ),
    )
}

@Composable
private fun TelevisionHeroBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = LocalStrings.current.backContentDescription
    Box(
        modifier =
            modifier
                .size(TV_DETAILS_BACK_SIZE)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = TV_DETAILS_BACK_ALPHA))
                .televisionFocusable(onClick = onClick, shape = CircleShape)
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        AnixIcon(name = "arrow_back", contentDescription = null)
    }
}

@Composable
private fun TelevisionReleaseMetadata(state: ReleaseDetailsUiState) {
    val release = state.release ?: return
    val strings = LocalStrings.current
    val episodes =
        when {
            release.episodesReleased != null && release.episodesTotal != null ->
                "${release.episodesReleased}/${release.episodesTotal}"
            else -> (release.episodesReleased ?: release.episodesTotal)?.toString()
        }
    val parts =
        listOfNotNull(
            release.year?.toString(),
            episodes?.let { "${strings.releaseInfoEpisodesLabel}: $it" },
            release.grade?.let { "★ ${formatGrade(it)}" },
            state.details?.category?.takeIf { it.isNotBlank() },
            state.details?.studio?.takeIf { it.isNotBlank() },
        )
    if (parts.isNotEmpty()) {
        Text(
            text = parts.joinToString(" · "),
            style = MaterialTheme.typography.titleSmall,
            color = Color.White.copy(alpha = TV_DETAILS_SECONDARY_TEXT_ALPHA),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Статусы библиотеки — обычные TV-кнопки вместо сенсорного dropdown. Повторный выбор снимает статус. */
@Composable
internal fun TelevisionListStatusSelector(
    release: Release,
    onChangeListStatus: (ListStatus?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier.padding(horizontal = TV_CONTENT_PADDING),
        verticalArrangement = Arrangement.spacedBy(TV_DETAILS_SELECTOR_GAP),
    ) {
        TelevisionSectionTitle(title = strings.titleDetailAddToList)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(TV_DETAILS_ACTION_GAP)) {
            items(ListStatus.entries, key = { it }) { status ->
                TelevisionActionButton(
                    text = status.displayName(strings),
                    selected = release.myListStatus == status,
                    onClick = {
                        onChangeListStatus(if (release.myListStatus == status) null else status)
                    },
                )
            }
        }
    }
}

private val TV_DETAILS_HERO_HEIGHT = 430.dp
private val TV_DETAILS_HERO_TEXT_MAX_WIDTH = 680.dp
private val TV_DETAILS_HERO_TEXT_PADDING = 24.dp
private val TV_DETAILS_HERO_TEXT_GAP = 12.dp
private val TV_DETAILS_BACK_SIZE = 52.dp
private val TV_DETAILS_ACTION_GAP = 12.dp
private val TV_DETAILS_SELECTOR_GAP = 12.dp
private const val TV_DETAILS_HERO_SCRIM_START = 0f
private const val TV_DETAILS_HERO_SCRIM_MIDDLE = 0.55f
private const val TV_DETAILS_HERO_SCRIM_END = 1f
private const val TV_DETAILS_HERO_SCRIM_ALPHA = 0.82f
private const val TV_DETAILS_HERO_BOTTOM_SCRIM_START = 0.38f
private const val TV_DETAILS_SECONDARY_TEXT_ALPHA = 0.88f
private const val TV_DETAILS_BACK_ALPHA = 0.88f
