package com.aniko.app.feature.television

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.feature.release.LoadError
import com.aniko.app.feature.release.ReleaseDetailsUiState
import com.aniko.app.feature.release.displayEpisodes
import com.aniko.app.feature.release.isLicensedPlaybackBlocked
import com.aniko.app.feature.release.sortedForVoicePicker
import com.aniko.data.voicepin.LocalVoicePinStore
import com.aniko.model.Episode
import com.aniko.model.EpisodeSource
import com.aniko.model.VideoHost
import com.aniko.model.VoiceType
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.component.displayNumber
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.Strings
import com.aniko.ui.i18n.qualityBadgeLabel
import org.koin.compose.koinInject

/** На легализованном тайтле остаются только официальные площадки, иначе — полный выбор серии. */
@Suppress("LongParameterList") // Состояние и четыре независимых действия существующей ViewModel.
@Composable
internal fun TelevisionReleasePlaybackSection(
    state: ReleaseDetailsUiState,
    onSelectVoiceType: (Int) -> Unit,
    onSelectSource: (Int) -> Unit,
    onEpisodeClick: (sourceId: Int, position: Int, host: VideoHost) -> Unit,
    onToggleWatched: (Episode) -> Unit,
    onRetry: () -> Unit,
) {
    if (state.isLicensedPlaybackBlocked) {
        TelevisionLicensedPlayback(state = state)
    } else {
        TelevisionEpisodeSelection(
            state = state,
            onSelectVoiceType = onSelectVoiceType,
            onSelectSource = onSelectSource,
            onEpisodeClick = onEpisodeClick,
            onToggleWatched = onToggleWatched,
            onRetry = onRetry,
        )
    }
}

@Composable
private fun rememberTelevisionVoiceTypes(voiceTypes: List<VoiceType>): List<VoiceType> {
    val pinStore = koinInject<LocalVoicePinStore>()
    val localPinnedIds by pinStore.pinnedIds().collectAsStateWithLifecycle(initialValue = emptySet())
    return remember(voiceTypes, localPinnedIds) { voiceTypes.sortedForVoicePicker(localPinnedIds) }
}

@Suppress("LongParameterList") // Координирует существующий флоу озвучка → источник → серии.
@Composable
private fun TelevisionEpisodeSelection(
    state: ReleaseDetailsUiState,
    onSelectVoiceType: (Int) -> Unit,
    onSelectSource: (Int) -> Unit,
    onEpisodeClick: (sourceId: Int, position: Int, host: VideoHost) -> Unit,
    onToggleWatched: (Episode) -> Unit,
    onRetry: () -> Unit,
) {
    val strings = LocalStrings.current
    val voiceTypes = rememberTelevisionVoiceTypes(state.voiceTypes)

    Column(
        modifier = Modifier.padding(horizontal = TV_CONTENT_PADDING),
        verticalArrangement = Arrangement.spacedBy(TV_PLAYBACK_SECTION_GAP),
    ) {
        TelevisionSectionTitle(title = strings.releaseInfoEpisodesLabel)
        if (voiceTypes.isNotEmpty()) {
            TelevisionChoiceRow(
                title = strings.releaseSectionVoiceType,
                items = voiceTypes,
                selectedId = state.selectedTypeId,
                id = { it.id },
                label = { it.televisionLabel(strings) },
                onSelect = onSelectVoiceType,
            )
        }
        if (state.sources.isNotEmpty()) {
            TelevisionChoiceRow(
                title = strings.releaseSectionSource,
                items = state.sources,
                selectedId = state.selectedSourceId,
                id = { it.id },
                label = { it.televisionLabel(strings) },
                onSelect = onSelectSource,
            )
        }
        when {
            state.isEpisodesStepLoading ->
                Text(text = strings.commonLoading, style = MaterialTheme.typography.bodyLarge)
            state.episodesStepError != null ->
                TelevisionEpisodeError(error = state.episodesStepError, onRetry = onRetry)
            state.displayEpisodes.isNotEmpty() -> {
                val sourceId = state.selectedSourceId
                val host = state.sources.firstOrNull { it.id == sourceId }?.host ?: VideoHost.UNKNOWN
                Text(
                    text = strings.releaseSectionEpisodesList,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TelevisionEpisodeGrid(
                    episodes = state.displayEpisodes,
                    currentPosition = state.release?.lastViewEpisode,
                    onEpisodeClick = { episode ->
                        if (sourceId != null) onEpisodeClick(sourceId, episode.position, host)
                    },
                    onToggleWatched = onToggleWatched,
                )
            }
            else ->
                Text(text = strings.releaseNothingPlayable, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Suppress("LongParameterList") // Универсальная рельса: заголовок, данные, выбор, ключ, подпись и действие.
@Composable
private fun <T> TelevisionChoiceRow(
    title: String,
    items: List<T>,
    selectedId: Int?,
    id: (T) -> Int,
    label: (T) -> String,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TV_PLAYBACK_LABEL_GAP)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(TV_PLAYBACK_ROW_GAP)) {
            items(items = items, key = id) { item ->
                TelevisionActionButton(
                    text = label(item),
                    selected = id(item) == selectedId,
                    onClick = { onSelect(id(item)) },
                )
            }
        }
    }
}

@Composable
private fun TelevisionEpisodeError(
    error: LoadError,
    onRetry: () -> Unit,
) {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TV_PLAYBACK_ROW_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = error.toTelevisionEpisodeMessage(strings),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TelevisionActionButton(text = strings.commonRetry, onClick = onRetry)
    }
}

/** Обычный FlowRow: ленивая сетка того же направления внутри LazyColumn недопустима. */
@Composable
private fun TelevisionEpisodeGrid(
    episodes: List<Episode>,
    currentPosition: Int?,
    onEpisodeClick: (Episode) -> Unit,
    onToggleWatched: (Episode) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TV_PLAYBACK_ROW_GAP),
        verticalArrangement = Arrangement.spacedBy(TV_PLAYBACK_ROW_GAP),
    ) {
        episodes.forEach { episode ->
            TelevisionEpisodeCard(
                episode = episode,
                isCurrent = episode.position == currentPosition,
                onClick = { onEpisodeClick(episode) },
                onToggleWatched = { onToggleWatched(episode) },
            )
        }
    }
}

@Composable
private fun TelevisionEpisodeCard(
    episode: Episode,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onToggleWatched: () -> Unit,
) {
    val strings = LocalStrings.current
    val shape = RoundedCornerShape(TV_PLAYBACK_EPISODE_CORNER)
    val watchedDescription =
        if (episode.isWatched) strings.episodeWatchedContentDescription else strings.episodeUnwatchedContentDescription
    val toggleDescription = if (episode.isWatched) strings.playerMarkUnwatched else strings.playerMarkWatched
    val episodeDescription =
        listOf(strings.releaseEpisodeFallbackName(episode.position), watchedDescription, toggleDescription)
            .joinToString(", ")
    val backgroundColor =
        when {
            isCurrent -> MaterialTheme.colorScheme.primary.copy(alpha = TV_PLAYBACK_CURRENT_ALPHA)
            episode.isWatched -> MaterialTheme.colorScheme.primary.copy(alpha = TV_PLAYBACK_WATCHED_ALPHA)
            else -> MaterialTheme.colorScheme.surfaceVariant
        }
    val badgeModifier = Modifier.padding(TV_PLAYBACK_EPISODE_BADGE_INSET).size(TV_PLAYBACK_EPISODE_BADGE_SIZE)

    Box(
        modifier =
            Modifier
                .defaultMinSize(minWidth = TV_PLAYBACK_EPISODE_WIDTH, minHeight = TV_PLAYBACK_EPISODE_HEIGHT)
                .clip(shape)
                .background(backgroundColor)
                .televisionFocusable(
                    onClick = onClick,
                    onLongClick = onToggleWatched,
                    onLongClickLabel = toggleDescription,
                    shape = shape,
                    focusedScale = TV_PLAYBACK_EPISODE_FOCUSED_SCALE,
                ).onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && isTelevisionEpisodeMenuKey(event.key)) {
                        onToggleWatched()
                        true
                    } else {
                        false
                    }
                }.clearAndSetSemantics {
                    contentDescription = episodeDescription
                    role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = episode.displayNumber(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (episode.isWatched) {
            AnixIcon(
                name = "check_circle",
                contentDescription = null,
                filled = true,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.BottomEnd).then(badgeModifier),
            )
        }
    }
}

private fun VoiceType.televisionLabel(strings: Strings): String =
    listOfNotNull(
        name,
        episodesCount?.let(strings.releaseEpisodesCount),
        strings.qualityBadgeLabel(quality),
    ).joinToString(" · ")

private fun EpisodeSource.televisionLabel(strings: Strings): String =
    listOfNotNull(
        name,
        episodesCount?.let(strings.releaseEpisodesCount),
        strings.qualityBadgeLabel(quality),
    ).joinToString(" · ")

private fun LoadError.toTelevisionEpisodeMessage(strings: Strings): String =
    when (this) {
        LoadError.NO_CONNECTION -> strings.commonErrorNoConnection
        LoadError.UNAUTHORIZED -> strings.commonErrorUnauthorized
        LoadError.GENERIC -> strings.releaseEpisodesLoadError
        LoadError.NOTHING_PLAYABLE -> strings.releaseNothingPlayable
    }

private val TV_PLAYBACK_SECTION_GAP = 16.dp
private val TV_PLAYBACK_ROW_GAP = 12.dp
private val TV_PLAYBACK_LABEL_GAP = 8.dp
private val TV_PLAYBACK_EPISODE_CORNER = 14.dp
private val TV_PLAYBACK_EPISODE_WIDTH = 72.dp
private val TV_PLAYBACK_EPISODE_HEIGHT = 60.dp
private val TV_PLAYBACK_EPISODE_BADGE_INSET = 5.dp
private val TV_PLAYBACK_EPISODE_BADGE_SIZE = 17.dp
private const val TV_PLAYBACK_CURRENT_ALPHA = 0.4f
private const val TV_PLAYBACK_WATCHED_ALPHA = 0.22f
private const val TV_PLAYBACK_EPISODE_FOCUSED_SCALE = 1.08f
