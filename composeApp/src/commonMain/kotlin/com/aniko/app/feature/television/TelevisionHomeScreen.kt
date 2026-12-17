package com.aniko.app.feature.television

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.feature.home.HomeEffect
import com.aniko.app.feature.home.HomeIntent
import com.aniko.app.feature.home.HomeState
import com.aniko.app.feature.home.HomeViewModel
import com.aniko.app.feature.home.PersonalRailReason
import com.aniko.app.feature.home.SectionState
import com.aniko.app.mvi.CollectEffects
import com.aniko.app.ui.rememberErrorSnackbar
import com.aniko.model.InterestingBanner
import com.aniko.model.Release
import com.aniko.ui.component.AnixAsyncImage
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.Strings
import com.aniko.ui.testing.AnixTestTags
import org.koin.compose.viewmodel.koinViewModel

/** 10-foot Home: один кинематографичный hero и независимые горизонтальные рельсы. */
@Composable
fun TelevisionHomeScreen(
    onReleaseClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val showError = rememberErrorSnackbar()
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            is HomeEffect.ShowError -> showError(effect.error)
            is HomeEffect.NavigateToRelease -> onReleaseClick(effect.releaseId)
        }
    }

    TelevisionHomeContent(
        state = state,
        onIntent = viewModel::dispatch,
        onReleaseClick = onReleaseClick,
        modifier = modifier,
    )
}

@Composable
private fun TelevisionHomeContent(
    state: HomeState,
    onIntent: (HomeIntent) -> Unit,
    onReleaseClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Surface(
        color = Color.Transparent,
        modifier = modifier.fillMaxSize().testTag(AnixTestTags.HOME_SCREEN_ROOT),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = TV_HOME_TOP_PADDING, bottom = TV_HOME_BOTTOM_PADDING),
            verticalArrangement = Arrangement.spacedBy(TV_HOME_SECTION_GAP),
        ) {
            televisionHeroItem(state, strings, onIntent, onReleaseClick)
            televisionWatchingItem(state, strings, onIntent, onReleaseClick)
            televisionReleaseSection(
                key = "tv_top_week",
                title = strings.homeTopWeek,
                section = state.discussing,
                retryIntent = HomeIntent.RetryDiscussing,
                strings = strings,
                onIntent = onIntent,
                onReleaseClick = onReleaseClick,
            )
            televisionReleaseSection(
                key = "tv_new_episodes",
                title = strings.homeSectionNewEpisodes,
                section = state.newEpisodes,
                retryIntent = HomeIntent.RetryNewEpisodes,
                strings = strings,
                onIntent = onIntent,
                onReleaseClick = onReleaseClick,
            )
            state.personalRails.forEachIndexed { index, rail ->
                item(key = "tv_personal_$index") {
                    TelevisionReleaseRail(
                        title = personalRailTitle(rail.reason),
                        items = rail.items,
                        onReleaseClick = onReleaseClick,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.televisionHeroItem(
    state: HomeState,
    strings: Strings,
    onIntent: (HomeIntent) -> Unit,
    onReleaseClick: (Int) -> Unit,
) {
    val hero = state.banners.items.firstOrNull { it.releaseId != null }
    when {
        hero != null ->
            item(key = "tv_hero") {
                TelevisionHero(banner = hero, onClick = { hero.releaseId?.let(onReleaseClick) })
            }
        state.banners.isLoading ->
            item(key = "tv_hero_loading") {
                TelevisionSectionMessage(message = strings.commonLoading)
            }
        state.banners.error != null ->
            item(key = "tv_hero_error") {
                TelevisionSectionMessage(
                    message = strings.homeSectionLoadError,
                    retryLabel = strings.commonRetry,
                    onRetry = { onIntent(HomeIntent.RetryBanners) },
                )
            }
    }
}

private fun LazyListScope.televisionWatchingItem(
    state: HomeState,
    strings: Strings,
    onIntent: (HomeIntent) -> Unit,
    onReleaseClick: (Int) -> Unit,
) {
    val watching = state.watching
    if (watching.items.isNotEmpty()) {
        item(key = "tv_continue") {
            TelevisionReleaseRail(
                title = strings.homeContinueWatching,
                items = watching.items,
                onReleaseClick = onReleaseClick,
                subtitleOf = { release -> release.lastViewEpisode?.let(strings.releaseEpisodeFallbackName) },
                onLoadMore = { onIntent(HomeIntent.LoadMoreWatching) },
            )
        }
    } else if (watching.isLoading || watching.error != null) {
        item(key = "tv_continue_state") {
            TelevisionSectionMessage(
                message = if (watching.isLoading) strings.commonLoading else strings.homeSectionLoadError,
                retryLabel = if (watching.error != null) strings.commonRetry else null,
                onRetry = if (watching.error != null) ({ onIntent(HomeIntent.RetryWatching) }) else null,
            )
        }
    }
}

@Suppress("LongParameterList") // Одна непагинированная Home-секция и её retry/навигация.
private fun LazyListScope.televisionReleaseSection(
    key: String,
    title: String,
    section: SectionState<Release>,
    retryIntent: HomeIntent,
    strings: Strings,
    onIntent: (HomeIntent) -> Unit,
    onReleaseClick: (Int) -> Unit,
) {
    if (section.items.isNotEmpty()) {
        item(key = key) {
            TelevisionReleaseRail(title = title, items = section.items, onReleaseClick = onReleaseClick)
        }
    } else if (section.isLoading || section.error != null) {
        item(key = "${key}_state") {
            TelevisionSectionMessage(
                message = if (section.isLoading) strings.commonLoading else strings.homeSectionLoadError,
                retryLabel = if (section.error != null) strings.commonRetry else null,
                onRetry = if (section.error != null) ({ onIntent(retryIntent) }) else null,
            )
        }
    }
}

@Composable
private fun personalRailTitle(reason: PersonalRailReason): String {
    val strings = LocalStrings.current
    return when (reason) {
        is PersonalRailReason.BecauseYouWatched -> strings.homeBecauseYouWatched(reason.title)
        is PersonalRailReason.FavoriteGenre -> strings.homeMoreInGenre(reason.genre)
    }
}

@Composable
private fun TelevisionHero(
    banner: InterestingBanner,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(TV_HERO_CORNER)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = TV_CONTENT_PADDING)
                .height(TV_HERO_HEIGHT)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        AnixAsyncImage(
            model = banner.imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        TelevisionHeroScrims()
        TelevisionHeroContent(
            banner = banner,
            onClick = onClick,
            modifier = Modifier.align(Alignment.BottomStart),
        )
    }
}

@Composable
private fun TelevisionHeroScrims() {
    Box(
        modifier =
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = TV_HERO_SCRIM_ALPHA),
                    TV_HERO_SCRIM_STOP to Color.Transparent,
                ),
            ),
    )
    Box(
        modifier =
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    TV_HERO_BOTTOM_SCRIM_START to Color.Transparent,
                    1f to Color.Black.copy(alpha = TV_HERO_BOTTOM_SCRIM_ALPHA),
                ),
            ),
    )
}

@Composable
private fun TelevisionHeroContent(
    banner: InterestingBanner,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    Column(
        modifier = modifier.padding(TV_HERO_TEXT_PADDING).widthIn(max = TV_HERO_TEXT_MAX_WIDTH),
        verticalArrangement = Arrangement.spacedBy(TV_HERO_TEXT_GAP),
    ) {
        Text(
            text = strings.homeBannerTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = banner.title,
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        banner.description?.let { description ->
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = TV_HERO_DESCRIPTION_ALPHA),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TelevisionActionButton(
            text = strings.tvHeroMoreInfo,
            onClick = onClick,
            prominent = true,
            icon = "arrow_forward",
        )
    }
}

private val TV_HOME_TOP_PADDING = 16.dp
private val TV_HOME_BOTTOM_PADDING = 40.dp
private val TV_HOME_SECTION_GAP = 24.dp
private val TV_HERO_HEIGHT = 330.dp
private val TV_HERO_CORNER = 20.dp
private val TV_HERO_TEXT_PADDING = 32.dp
private val TV_HERO_TEXT_MAX_WIDTH = 600.dp
private val TV_HERO_TEXT_GAP = 12.dp
private const val TV_HERO_SCRIM_ALPHA = 0.9f
private const val TV_HERO_SCRIM_STOP = 0.78f
private const val TV_HERO_BOTTOM_SCRIM_START = 0.45f
private const val TV_HERO_BOTTOM_SCRIM_ALPHA = 0.76f
private const val TV_HERO_DESCRIPTION_ALPHA = 0.9f
