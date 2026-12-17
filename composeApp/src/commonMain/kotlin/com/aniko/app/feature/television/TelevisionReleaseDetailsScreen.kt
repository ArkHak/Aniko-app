package com.aniko.app.feature.television

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.feature.release.LoadError
import com.aniko.app.feature.release.PlayTarget
import com.aniko.app.feature.release.ReleaseDetailsPendingDeepLinks
import com.aniko.app.feature.release.ReleaseDetailsUiState
import com.aniko.app.feature.release.ReleaseDetailsViewModel
import com.aniko.app.feature.release.toReleaseMessage
import com.aniko.app.navigation.LocalTitleNavigator
import com.aniko.model.Episode
import com.aniko.model.ListStatus
import com.aniko.model.VideoHost
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.Strings
import com.aniko.ui.testing.AnixTestTags
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** Полноэкранная 10-foot карточка тайтла. Мобильный экран и его навигация не изменяются. */
@Suppress("LongParameterList") // Тот же deep-link/плеерный контракт, что у обычной карточки.
@Composable
fun TelevisionReleaseDetailsScreen(
    releaseId: Int,
    modifier: Modifier = Modifier,
    pendingEpisodeSourceId: Int? = null,
    pendingEpisodePosition: Int? = null,
    pendingVoiceTypeId: Int? = null,
    onEpisodeClick: (releaseId: Int, sourceId: Int, position: Int, host: VideoHost) -> Unit = { _, _, _, _ -> },
    viewModel: ReleaseDetailsViewModel = koinViewModel(),
) {
    LaunchedEffect(releaseId) { viewModel.load(releaseId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val titleNavigator = LocalTitleNavigator.current
    val strings = LocalStrings.current
    val openTarget = { target: PlayTarget -> onEpisodeClick(releaseId, target.sourceId, target.position, target.host) }

    ReleaseDetailsPendingDeepLinks(
        releaseId = releaseId,
        release = state.release,
        voiceTypes = state.voiceTypes,
        selectedTypeId = state.selectedTypeId,
        pendingEpisodeSourceId = pendingEpisodeSourceId,
        pendingEpisodePosition = pendingEpisodePosition,
        pendingVoiceTypeId = pendingVoiceTypeId,
        resolveDeepLinkEpisode = viewModel::resolveDeepLinkEpisode,
        onDeepLinkEpisodeResolved = openTarget,
        selectVoiceType = viewModel::selectVoiceType,
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxSize().testTag(AnixTestTags.RELEASE_DETAILS_SCREEN_ROOT),
    ) {
        when {
            state.release != null ->
                TelevisionReleaseDetailsContent(
                    state = state,
                    onWatchTargetResolved = openTarget,
                    resolvePlayTarget = viewModel::resolvePlayTarget,
                    onSelectVoiceType = viewModel::selectVoiceType,
                    onSelectSource = viewModel::selectSource,
                    onEpisodeClick = { sourceId, position, host ->
                        onEpisodeClick(releaseId, sourceId, position, host)
                    },
                    onToggleWatched = viewModel::toggleWatched,
                    onChangeListStatus = viewModel::changeListStatus,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onRetryDetails = viewModel::retryDetails,
                    onRetry = viewModel::retry,
                    onOpenTitle = titleNavigator::openTitle,
                    onBack = { titleNavigator.back() },
                )
            state.errorMessage != null && !state.isLoading ->
                TelevisionDetailsCenteredMessage(
                    message = state.errorMessage?.toReleaseMessage(strings).orEmpty(),
                    retryLabel = strings.commonRetry,
                    onRetry = viewModel::retry,
                )
            else -> TelevisionDetailsLoading()
        }
    }
}

@Suppress("LongParameterList") // Координация независимых секций существующей ReleaseDetailsViewModel.
@Composable
private fun TelevisionReleaseDetailsContent(
    state: ReleaseDetailsUiState,
    onWatchTargetResolved: (PlayTarget) -> Unit,
    resolvePlayTarget: suspend () -> PlayTarget?,
    onSelectVoiceType: (Int) -> Unit,
    onSelectSource: (Int) -> Unit,
    onEpisodeClick: (sourceId: Int, position: Int, host: VideoHost) -> Unit,
    onToggleWatched: (Episode) -> Unit,
    onChangeListStatus: (ListStatus?) -> Unit,
    onToggleFavorite: () -> Unit,
    onRetryDetails: () -> Unit,
    onRetry: () -> Unit,
    onOpenTitle: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val release = state.release ?: return
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = TV_DETAILS_BOTTOM_PADDING),
        verticalArrangement = Arrangement.spacedBy(TV_DETAILS_SECTION_GAP),
    ) {
        item(key = "tv_details_hero") {
            TelevisionReleaseHero(
                state = state,
                onWatchClick = {
                    scope.launch {
                        resolvePlayTarget()?.let(onWatchTargetResolved)
                    }
                },
                onToggleFavorite = onToggleFavorite,
                onBack = onBack,
            )
        }
        item(key = "tv_details_list_status") {
            TelevisionListStatusSelector(release = release, onChangeListStatus = onChangeListStatus)
        }
        if (state.detailsError != null && state.details == null) {
            item(key = "tv_details_metadata_error") {
                TelevisionSectionMessage(
                    message = state.detailsError.toTelevisionDetailsMessage(strings),
                    retryLabel = strings.commonRetry,
                    onRetry = onRetryDetails,
                )
            }
        }
        item(key = "tv_details_playback") {
            TelevisionReleasePlaybackSection(
                state = state,
                onSelectVoiceType = onSelectVoiceType,
                onSelectSource = onSelectSource,
                onEpisodeClick = onEpisodeClick,
                onToggleWatched = onToggleWatched,
                onRetry = onRetry,
            )
        }
        televisionRelatedItems(state = state, onOpenTitle = onOpenTitle)
    }
}

private fun LazyListScope.televisionRelatedItems(
    state: ReleaseDetailsUiState,
    onOpenTitle: (Int) -> Unit,
) {
    val related = state.details?.relatedReleases.orEmpty()
    if (related.isNotEmpty()) {
        item(key = "tv_details_related") {
            TelevisionReleaseRail(
                title = LocalStrings.current.titleDetailSimilar,
                items = related,
                onReleaseClick = onOpenTitle,
            )
        }
    }
    val recommended = state.details?.recommendedReleases.orEmpty()
    if (recommended.isNotEmpty()) {
        item(key = "tv_details_recommended") {
            TelevisionReleaseRail(
                title = LocalStrings.current.titleDetailRecommended,
                items = recommended,
                onReleaseClick = onOpenTitle,
            )
        }
    }
}

@Composable
private fun TelevisionDetailsLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
        Text(
            text = LocalStrings.current.commonLoading,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = TV_DETAILS_LOADING_LABEL_TOP_PADDING),
        )
    }
}

@Composable
private fun TelevisionDetailsCenteredMessage(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TelevisionSectionMessage(message = message, retryLabel = retryLabel, onRetry = onRetry)
    }
}

private val TV_DETAILS_BOTTOM_PADDING = 48.dp
private val TV_DETAILS_SECTION_GAP = 24.dp
private val TV_DETAILS_LOADING_LABEL_TOP_PADDING = 80.dp

/** Ошибка необязательного подзапроса не должна выглядеть как провал всей карточки. */
private fun LoadError?.toTelevisionDetailsMessage(strings: Strings): String =
    when (this) {
        LoadError.NO_CONNECTION -> strings.commonErrorNoConnection
        LoadError.UNAUTHORIZED -> strings.commonErrorUnauthorized
        LoadError.GENERIC, LoadError.NOTHING_PLAYABLE, null -> strings.releaseDetailsLoadError
    }
