package com.aniko.app.feature.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.mvi.CollectEffects
import com.aniko.ui.adaptive.LocalGlassBottomInset
import com.aniko.ui.component.AnixAsyncImage
import com.aniko.ui.component.ExpandedScreenTitle
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.testing.AnixTestTags
import com.aniko.ui.theme.AnixThemeTokens
import org.koin.compose.viewmodel.koinViewModel

/**
 * Каталог телеканалов и общедоступная телепрограмма Topotoon. Воспроизведение открывается только на
 * официальной странице deep, где пользователь проходит авторизацию и использует свою подписку.
 */
@Composable
fun TvScreen(
    modifier: Modifier = Modifier,
    viewModel: TvViewModel = koinViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.dispatch(TvIntent.Load) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            TvEffect.OpenWatchPage -> uriHandler.openUri(TOPOTOON_WATCH_URL)
        }
    }

    Surface(modifier = modifier.fillMaxSize().testTag(AnixTestTags.TV_SCREEN_ROOT), color = Color.Transparent) {
        Column(modifier = Modifier.fillMaxSize()) {
            ExpandedScreenTitle(text = LocalStrings.current.navTv)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                TvGuideList(state = state, onIntent = viewModel::dispatch)
            }
        }
    }
}

@Composable
private fun TvGuideList(
    state: TvState,
    onIntent: (TvIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val listState = rememberLazyListState()
    ScrollTvGuideToCurrent(state = state, listState = listState)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().widthIn(max = TV_CONTENT_MAX_WIDTH),
        contentPadding =
            PaddingValues(
                start = dimens.spaceM,
                end = dimens.spaceM,
                top = dimens.spaceS,
                bottom = dimens.spaceM + LocalGlassBottomInset.current,
            ),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
    ) {
        item(key = "topotoon_channel") {
            TvChannelCard(onWatch = { onIntent(TvIntent.WatchOnDeep) })
        }
        item(key = "tv_guide_header") {
            TvGuideHeader(
                selectedDayOffset = state.selectedDayOffset,
                onDaySelected = { offset -> onIntent(TvIntent.SelectDay(offset)) },
            )
        }
        if (state.isGuideLoading || state.guideError != null || state.programs.isEmpty()) {
            item(key = "tv_guide_message") {
                TvGuideMessage(state = state, onRetry = { onIntent(TvIntent.Retry) })
            }
        } else {
            items(
                count = state.programs.size,
                key = { index -> state.programs[index].start.epochSeconds },
            ) { index ->
                TvProgramRow(program = state.programs[index], now = state.now)
            }
        }
        item(key = "tv_provider_note") {
            Text(
                text = LocalStrings.current.tvProviderNote,
                style = MaterialTheme.typography.bodySmall,
                color = AnixThemeTokens.colors.textSecondary60,
            )
        }
    }
}

@Composable
private fun ScrollTvGuideToCurrent(
    state: TvState,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    LaunchedEffect(state.programs, state.selectedDayOffset) {
        if (state.selectedDayOffset != TODAY_OFFSET || state.programs.isEmpty()) return@LaunchedEffect
        val current = state.programs.indexOfFirst { state.now >= it.start && state.now < it.end }
        val upcoming = state.programs.indexOfFirst { it.start > state.now }
        val programIndex = current.takeIf { it >= 0 } ?: upcoming
        if (programIndex >= 0) {
            listState.scrollToItem(programIndex + PROGRAMS_FIRST_LIST_INDEX)
        }
    }
}

@Composable
private fun TvChannelCard(
    onWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val colors = AnixThemeTokens.colors
    val strings = LocalStrings.current
    val shape = RoundedCornerShape(dimens.cornerM)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.overlay045)
                .border(1.dp, colors.overlay07, shape)
                .padding(dimens.spaceM),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
    ) {
        TvChannelHeader()
        Text(
            text = strings.tvTopotoonDescription,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary60,
        )
        Button(
            onClick = onWatch,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = dimens.minTouchTarget)
                    .semantics { contentDescription = strings.tvWatchOnDeep },
        ) {
            Text(text = strings.tvWatchOnDeep)
        }
    }
}

@Composable
private fun TvChannelHeader() {
    val dimens = AnixThemeTokens.dimens
    val strings = LocalStrings.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier =
                Modifier
                    .size(TV_LOGO_SIZE)
                    .clip(RoundedCornerShape(dimens.cornerM))
                    .background(TV_LOGO_BACKGROUND),
            contentAlignment = Alignment.Center,
        ) {
            AnixAsyncImage(
                model = TOPOTOON_LOGO_URL,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(dimens.spaceS),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
            Text(
                text = "Topotoon",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Surface(
                shape = RoundedCornerShape(dimens.cornerPill),
                color = TOPOTOON_ACCENT.copy(alpha = TOPOTOON_BADGE_ALPHA),
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    text = strings.tvTopotoonBadge,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = dimens.space12, vertical = dimens.spaceXs),
                )
            }
        }
    }
}

private val TV_CONTENT_MAX_WIDTH = 720.dp
private val TV_LOGO_SIZE = 96.dp
private const val TV_LOGO_BACKGROUND_COLOR = 0xFF121212
private val TV_LOGO_BACKGROUND = Color(TV_LOGO_BACKGROUND_COLOR)
private const val TOPOTOON_ACCENT_COLOR = 0xFF79EB24
internal val TOPOTOON_ACCENT = Color(TOPOTOON_ACCENT_COLOR)
private const val TOPOTOON_BADGE_ALPHA = 0.14f
private const val PROGRAMS_FIRST_LIST_INDEX = 2
private const val TODAY_OFFSET = 0

private const val TOPOTOON_LOGO_URL =
    "https://images.deep-ent.ru/tv-channels/814119b8-255b-4342-95bf-8bb30eb5c42b/" +
        "logo-17d76f1429c11231.png"
private const val TOPOTOON_WATCH_URL = "https://deep-ent.ru/tv/topotoon"
