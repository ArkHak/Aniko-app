package com.aniko.app.feature.release

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.feature.comments.CommentMessage
import com.aniko.app.feature.release.rating.ReleaseRatingSection
import com.aniko.app.navigation.LocalTitleNavigator
import com.aniko.app.ui.StaleDataNotice
import com.aniko.data.voicepin.LocalVoicePinStore
import com.aniko.model.Episode
import com.aniko.model.ListStatus
import com.aniko.model.Release
import com.aniko.model.ReleaseComment
import com.aniko.model.VideoHost
import com.aniko.model.VoiceType
import com.aniko.ui.adaptive.AnixWindowSize
import com.aniko.ui.adaptive.LocalAnixWindowSize
import com.aniko.ui.component.AnixAsyncImage
import com.aniko.ui.component.AnixAvatar
import com.aniko.ui.component.AnixErrorState
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.share.ShareResult
import com.aniko.ui.share.rememberShareController
import com.aniko.ui.skeleton.SkeletonBox
import com.aniko.ui.skeleton.SkeletonContainer
import com.aniko.ui.skeleton.SkeletonLine
import com.aniko.ui.testing.AnixTestTags
import com.aniko.ui.theme.AnixThemeTokens
import com.aniko.ui.transition.pressedPosterMemoryKey
import com.aniko.ui.transition.pressedPosterUrl
import com.aniko.ui.transition.sharedPosterTarget
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Title Detail (P7.T7-T13, Трек C плана): постер, метаданные/жанры/скриншоты, кнопка "Смотреть",
 * статус в списке/избранное, синопсис ([ReleaseHeaderSection]), легальные стриминг-площадки
 * ([ReleaseStreamingPlatformsSection], сверено вживую 2026-09-23), сетка серий watched/unwatched
 * ([ReleaseEpisodesSection]), похожие/рекомендуемые тайтлы ([ReleaseRelatedSection]), ссылка на
 * комментарии.
 *
 * Вертикальный скролл — один корневой `Column(verticalScroll)`, БЕЗ вложенных `LazyColumn`/
 * `LazyVerticalGrid` того же направления (см. D6 задания трека C и KDoc `EpisodeGrid` про тот же
 * класс проблемы: вложенный ленивый список с неограниченной высотой роняет measure). Комментарии —
 * кликабельная строка-ссылка на отдельный экран ([LocalTitleNavigator.openComments], [CommentsLinkRow])
 * ПЛЮС инлайн-превью первых `COMMENTS_PREVIEW_LIMIT` уже загруженных комментариев
 * (P13.T12, [CommentsPreviewList]) — по той же причине НЕ `LazyColumn`, а обычный bounded `Column`
 * из фиксированного маленького списка: превью не листается, оно затравка перед переходом на
 * [com.aniko.app.feature.comments.ReleaseCommentsScreen], который и остаётся единственной точкой
 * входа с пагинацией/сортировкой/голосованием.
 *
 * **Кнопка "назад"**: `titleNavigator.back()` (P13 [FIX] — живая проверка на Android/iOS вскрыла,
 * что раньше у экрана не было НИКАКОГО способа вернуться назад, кроме системной кнопки Android —
 * на iOS, без edge-swipe в androidx.navigation.compose "из коробки", это был настоящий тупик;
 * `titleNavigator.back()` сам разбирает, где мы — pane-стек на широком экране или NavController на
 * телефоне, см. её KDoc). Track A (design-match-remaining-screens, 2026-09-04): на phone Compact
 * разметка макета (`showDetail`) кладёт эту кнопку прямо поверх hero-обложки шапки (полупрозрачный
 * круг, [ReleaseHeaderSection]), не отдельным `TopAppBar` над контентом — иначе получилась бы
 * дублирующая кнопка назад. Desktop-проход (2026-09-15, мокап `showDetail`): на Expanded тот же
 * приём, что и на Compact — экран живёт в правом ящике `ListDetailHost` и рисует кнопку "назад"
 * на hero-обложке (`ExpandedDrawerHeader` в `ReleaseHeaderSection.kt`), поэтому `TopAppBar`
 * остаётся только на Medium.
 */
@Suppress("LongParameterList", "LongMethod") // LongMethod: кроссфейд фаз (2026-10-14) — линейная
// раздача тех же трёх веток, что и раньше. LongParameterList: 7 параметров: releaseId/modifier/viewModel — обязательный
// каркас экрана, pendingEpisode*/pendingVoiceTypeId/onEpisodeClick — deep link (P10.T7 + шеринг
// любимой озвучки, см. их собственный KDoc); группировать deep-link-параметры в конфиг-класс
// добавило бы косвенность ради пары полей.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReleaseDetailsScreen(
    releaseId: Int,
    modifier: Modifier = Modifier,
    /** Заполняется ТОЛЬКО навигацией из deep link (P10.T7), см. KDoc
     * `AnixDestination.ReleaseDetails`. `null`/`null` — обычный вход на карточку тайтла. */
    pendingEpisodeSourceId: Int? = null,
    pendingEpisodePosition: Int? = null,
    /** ТОЛЬКО deep link `?voice={typeId}` (шеринг любимой озвучки) — см. KDoc `ReleaseDetailsPendingDeepLinks`. */
    pendingVoiceTypeId: Int? = null,
    onEpisodeClick: (releaseId: Int, sourceId: Int, position: Int, host: VideoHost) -> Unit = { _, _, _, _ -> },
    viewModel: ReleaseDetailsViewModel = koinViewModel(),
) {
    LaunchedEffect(releaseId) { viewModel.load(releaseId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val titleNavigator = LocalTitleNavigator.current
    val windowSize = LocalAnixWindowSize.current
    val snackbarHostState = remember { SnackbarHostState() }
    val onShareClick = rememberShareReleaseHandler(snackbarHostState, { state.voiceTypes }) { state.release }
    // Общий переход в плеер по резолвнутому PlayTarget (кнопка «Смотреть» и deep link на серию).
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

    // См. KDoc функции про кнопку "назад" (P13 [FIX] + Track A + desktop-проход 2026-09-15:
    // `TopAppBar` только на Medium; Compact и Expanded рисуют кнопку на hero-обложке сами).
    Scaffold(
        modifier = modifier.testTag(AnixTestTags.RELEASE_DETAILS_SCREEN_ROOT),
        topBar = { if (windowSize == AnixWindowSize.Medium) ReleaseDetailsTopBar(onBack = { titleNavigator.back() }) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val phase =
                when {
                    state.release != null -> DetailsPhase.CONTENT
                    state.errorMessage != null && !state.isLoading -> DetailsPhase.ERROR
                    else -> DetailsPhase.LOADING
                }
            // Скелетон → контент мягким кроссфейдом, а не скачком кадра (2026-10-14): обложка
            // скелетона и героя лежат в одном месте, поэтому смена читается как «дорисовка».
            Crossfade(targetState = phase, animationSpec = tween(DETAILS_CROSSFADE_MS), label = "details-phase") {
                when (it) {
                    DetailsPhase.LOADING ->
                        ReleaseDetailsSkeleton(releaseId = releaseId, modifier = Modifier.fillMaxSize())

                    DetailsPhase.ERROR ->
                        AnixErrorState(
                            message = state.errorMessage?.toReleaseMessage(LocalStrings.current).orEmpty(),
                            onRetry = viewModel::retry,
                            modifier = Modifier.fillMaxSize(),
                        )

                    DetailsPhase.CONTENT ->
                        ReleaseDetailsContent(
                            state = state,
                            onWatchTargetResolved = openTarget,
                            resolvePlayTarget = viewModel::resolvePlayTarget,
                            onSelectVoiceType = viewModel::selectVoiceType,
                            onSelectSource = viewModel::selectSource,
                            onEpisodeClick = { sourceId, position, host ->
                                onEpisodeClick(releaseId, sourceId, position, host)
                            },
                            onEpisodeLongClick = viewModel::toggleWatched,
                            onChangeListStatus = viewModel::changeListStatus,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onRetryDetails = viewModel::retryDetails,
                            onRetryStale = viewModel::retryStaleRelease,
                            onOpenTitle = titleNavigator::openTitle,
                            onOpenComments = titleNavigator::openComments,
                            onShareClick = onShareClick,
                            onBackClick = { titleNavigator.back() },
                        )
                }
            }

            SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** `TopAppBar` с кнопкой "назад" — вынесена отдельно (detekt `LongMethod`), см. её причину в
 *  KDoc [ReleaseDetailsScreen] про фикс P13. Без заголовка: постер/название уже показаны в
 *  контенте ниже, дублировать текст в баре незачем. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReleaseDetailsTopBar(onBack: () -> Unit) {
    val strings = LocalStrings.current
    TopAppBar(
        title = {},
        navigationIcon = {
            IconButton(
                onClick = onBack,
                modifier = Modifier.semantics { contentDescription = strings.backContentDescription },
            ) {
                AnixIcon(name = "arrow_back", contentDescription = null)
            }
        },
    )
}

/**
 * Кнопка "Поделиться" (P10.T9) — `shareController.shareText` + Desktop-фоллбэк-снекбар, вынесена
 * из [ReleaseDetailsScreen] отдельной factory-функцией (detekt `LongMethod`).
 *
 * В ссылку зашивается «верхняя любимая озвучка» (`?voice={typeId}`, см. KDoc `releaseDeepLink` и
 * [topFavoriteVoiceType]). Локальные пины читаются здесь, а не в экране: [voiceTypes] передаётся
 * лямбдой и значение «верхней любимой» вычисляется ЛЕНИВО, в момент тапа — список типов и пины
 * доезжают асинхронно, и снапшот на момент первой композиции разошёлся бы с тем, что видит
 * пользователь в чипах. Пока вычисление даёт `null` (типы ещё не загружены или любимых нет) —
 * ссылка обычная, без `?voice` (см. KDoc `releaseDeepLink`). Pin-стор — тот же `LocalVoicePinStore`,
 * что рисует булавки в `ReleaseEpisodesSection.VoiceTypeSelector` (через `koinInject`, тот же
 * приём).
 */
@Composable
private fun rememberShareReleaseHandler(
    snackbarHostState: SnackbarHostState,
    voiceTypes: () -> List<VoiceType>,
    release: () -> Release?,
): () -> Unit {
    val voicePinStore = koinInject<LocalVoicePinStore>()
    val localPinnedVoiceIds by voicePinStore.pinnedIds().collectAsStateWithLifecycle(initialValue = emptySet())
    val shareController = rememberShareController()
    val scope = rememberCoroutineScope()
    val shareLinkCopiedMessage = LocalStrings.current.shareLinkCopiedMessage
    return {
        val current = release()
        if (current != null) {
            val result =
                shareController.shareText(
                    text =
                        "${current.title}\n${
                            releaseDeepLink(current.id, topFavoriteVoiceType(voiceTypes(), localPinnedVoiceIds)?.id)
                        }",
                    subject = current.title,
                )
            // Android/iOS открывают нативный шер-диалог сами — там уже есть системная обратная
            // связь, снекбар не нужен (см. KDoc ShareResult). Desktop-фоллбэк ничего не
            // показывает пользователю сам по себе — экран обязан явно подтвердить копирование.
            if (result == ShareResult.COPIED_TO_CLIPBOARD) {
                scope.launch { snackbarHostState.showSnackbar(shareLinkCopiedMessage) }
            }
        }
    }
}

/**
 * `aniko://release/{id}` — тот же формат, что разбирает `parseDeepLink` (`DeepLink.kt`, P10.T7).
 *
 * [voiceTypeId] — «верхняя любимая озвучка» на момент шеринга: не-null добавляет
 * `?voice={voiceTypeId}`, получатель предвыбирает этот чип в карточке (без автозапуска плеера,
 * см. KDoc `HandlePendingVoiceTypeDeepLink`). `null` (типы ещё не загрузились — значение читается
 * лениво в момент тапа, см. KDoc `rememberShareReleaseHandler` — или любимых нет) — ссылка как
 * раньше, без query. Деградация безопасна в обе стороны: старый клиент проигнорирует неизвестный
 * query-параметр, битый `?voice` в новом клиенте игнорируется парсером.
 */
private fun releaseDeepLink(
    releaseId: Int,
    voiceTypeId: Int? = null,
): String {
    val query = voiceTypeId?.let { "?voice=$it" }.orEmpty()
    return "aniko://release/$releaseId$query"
}

@Suppress("LongParameterList") // Экран-оркестратор — каждый параметр это отдельный обязательный
// колбэк одной из независимых секций (шапка/серии/похожее/комментарии), см. KDoc файла.
@Composable
private fun ReleaseDetailsContent(
    state: ReleaseDetailsUiState,
    onWatchTargetResolved: (PlayTarget) -> Unit,
    resolvePlayTarget: suspend () -> PlayTarget?,
    onSelectVoiceType: (Int) -> Unit,
    onSelectSource: (Int) -> Unit,
    onEpisodeClick: (sourceId: Int, position: Int, host: VideoHost) -> Unit,
    onEpisodeLongClick: (Episode) -> Unit,
    onChangeListStatus: (ListStatus?) -> Unit,
    onToggleFavorite: () -> Unit,
    onRetryDetails: () -> Unit,
    onRetryStale: () -> Unit,
    onOpenTitle: (Int) -> Unit,
    onOpenComments: (Int) -> Unit,
    onShareClick: () -> Unit,
    onBackClick: () -> Unit,
) {
    val dimens = AnixThemeTokens.dimens
    val release = state.release ?: return
    val scope = rememberCoroutineScope()
    // Track A: см. KDoc [ReleaseDetailsScreen] про `isCompact` в `Scaffold.topBar` — тот же
    // признак здесь решает, нужна ли горизонтальная страничная отбивка (`spaceM`) вокруг шапки:
    // Compact-шапка ([ReleaseHeaderSection]) рисует свою hero-обложку край-в-край сама и сама
    // задаёт padding у карточки-нахлёста (18dp по макету, не `spaceM`=16dp), поэтому родительский
    // отступ ей не нужен и даже мешал бы (обложка перестала бы быть во всю ширину). Остальные
    // секции ниже (рейтинг/серии/похожее/комментарии) и Medium/Expanded-раскладка шапки — как и
    // раньше, получают `spaceM` тем же способом, каким раньше был запятнан весь `Column`.
    val windowSize = LocalAnixWindowSize.current
    val isCompact = windowSize == AnixWindowSize.Compact
    // Desktop-проход (2026-09-15): на Expanded экран живёт в правом ящике 520dp `ListDetailHost`
    // (мокап `showDetail`) — шапка (`ExpandedDrawerHeader`) full-bleed, как и Compact-hero
    // (обложка 230dp край-в-край + собственный контентный padding), поэтому родительский отступ
    // не нужен и ей; секции ниже получают 24dp вместо spaceM, зазоры — 16dp вместо spaceL
    // (блок мокапа: `padding:0 24px 30px; gap:16px`).
    val isExpanded = windowSize == AnixWindowSize.Expanded
    val sectionModifier =
        Modifier.padding(horizontal = if (isExpanded) DRAWER_CONTENT_PADDING else dimens.spaceM)

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(if (isExpanded) dimens.spaceM else dimens.spaceL),
    ) {
        if (windowSize == AnixWindowSize.Medium) Spacer(modifier = Modifier.height(dimens.spaceM))

        ReleaseHeaderSection(
            release = release,
            details = state.details,
            detailsError = state.detailsError,
            isResolvingPlay = state.isResolvingPlay,
            playbackBlocked = state.isLicensedPlaybackBlocked,
            onWatchClick = {
                scope.launch {
                    val target = resolvePlayTarget()
                    if (target != null) onWatchTargetResolved(target)
                }
            },
            onChangeListStatus = onChangeListStatus,
            onToggleFavorite = onToggleFavorite,
            onRetryDetails = onRetryDetails,
            onShareClick = onShareClick,
            onBackClick = onBackClick,
            modifier = if (isCompact || isExpanded) Modifier else sectionModifier,
        )

        // Под шапкой, а не над ней: сверху — обложка край-в-край под статус-баром с кнопкой
        // «назад» и целью перелёта постера (P17.T4), строка поверх них мешала бы обоим.
        StaleDataNotice(state.staleError?.let { it == LoadError.NO_CONNECTION }, state.staleSince, onRetryStale)

        ReleaseRatingSection(releaseId = release.id, averageGrade = release.grade, modifier = sectionModifier)

        EpisodesOrStreamingPlatformsSection(
            state = state,
            onSelectVoiceType = onSelectVoiceType,
            onSelectSource = onSelectSource,
            onEpisodeClick = onEpisodeClick,
            onEpisodeLongClick = onEpisodeLongClick,
            sectionModifier = sectionModifier,
        )

        ReleaseRelatedSection(
            related = state.details?.relatedReleases.orEmpty(),
            recommended = state.details?.recommendedReleases.orEmpty(),
            onOpenTitle = onOpenTitle,
            modifier = sectionModifier,
        )

        ReleaseCommentsSection(
            commentCount = state.details?.commentCount ?: 0,
            preview = state.commentsPreview,
            onOpenComments = { onOpenComments(release.id) },
            modifier = sectionModifier,
        )

        Spacer(modifier = Modifier.height(if (isExpanded) DRAWER_BOTTOM_PADDING else dimens.spaceM))
    }
}

/**
 * Блок комментариев на Title Detail (P13.T12) — заголовок-ссылка [CommentsLinkRow] на весь
 * счёт комментариев + инлайн-превью первых `state.commentsPreview` под ним, см. KDoc файла.
 * [preview] может быть пустым (ещё грузится/не удалось загрузить/комментариев нет) — тогда
 * рисуется только заголовок, как и раньше до P13.T12.
 */
@Composable
private fun ReleaseCommentsSection(
    commentCount: Int,
    preview: List<ReleaseComment>,
    onOpenComments: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
        CommentsLinkRow(commentCount = commentCount, onClick = onOpenComments)
        if (preview.isNotEmpty()) {
            CommentsPreviewList(preview = preview, onCommentClick = onOpenComments)
        }
    }
}

/**
 * Bounded `Column` из уже загруженных превью-комментариев (P13.T12) — НЕ `LazyColumn`, см. KDoc
 * файла: список фиксированный и маленький (`COMMENTS_PREVIEW_LIMIT`), лениво отрисовывать его
 * незачем, а вложенный ленивый список того же направления внутри неограниченного
 * `verticalScroll`-`Column` экрана ронял бы measure (тот же класс проблемы, что и у `EpisodeGrid`).
 */
@Composable
private fun CommentsPreviewList(
    preview: List<ReleaseComment>,
    onCommentClick: () -> Unit,
) {
    val dimens = AnixThemeTokens.dimens
    Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
        preview.forEach { comment ->
            ReleaseCommentPreviewRow(comment = comment, onClick = onCommentClick)
        }
    }
}

/**
 * Карточка одного превью-комментария (структура по мокапу Claude Design, секция `comments`
 * `Reelwave Prototype.dc.html`: аватар-плейсхолдер + имя + текст на фоне `surfaceVariant`).
 *
 * Текст/спойлер — [CommentMessage] (`feature/comments`, P13.T12) — переиспользует ТУ ЖЕ логику
 * раскрытия спойлера, что и полный `CommentRow` на [com.aniko.app.feature.comments.ReleaseCommentsScreen]
 * (D10: плашка "Показать спойлер" вместо `Modifier.blur`, см. KDoc [CommentMessage] про причину —
 * `blur` не гарантирован на Android <12/iOS-Skia). Мокап рисует спойлер размытым текстом — здесь
 * сознательно то же архитектурное решение D10, что и на полном экране комментариев, а не второй,
 * несовместимый способ показа спойлера в том же приложении.
 *
 * Вся карточка кликабельна ([onClick] — переход на [com.aniko.app.feature.comments.ReleaseCommentsScreen],
 * та же точка входа, что и у [CommentsLinkRow]) — превью не умеет лайкать/отвечать само по себе,
 * это по-прежнему функциональность только полного экрана.
 */
@Composable
private fun ReleaseCommentPreviewRow(
    comment: ReleaseComment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val colors = AnixThemeTokens.colors
    val shape = RoundedCornerShape(dimens.cornerM)
    // Track A (design-match-remaining-screens, 2026-09-04): точные токены разметки `comments` —
    // фон `overlay045` + бордер `overlay07` (было: непрозрачность 0.6 поверх `surfaceVariant`,
    // без бордера вовсе), padding 12dp (было 16dp/`spaceM`), имя 12/700 (было `labelMedium`
    // 12/500), текст 12.5px на `textSecondary75` (было `bodySmall` 12/400 на дефолтном
    // `onSurface`).
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.overlay045, shape)
                .border(BorderStroke(COMMENT_PREVIEW_BORDER_WIDTH, colors.overlay07), shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(dimens.space12),
        horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
    ) {
        AnixAvatar(
            avatarUrl = comment.author.avatarUrl,
            login = comment.author.login,
            size = COMMENT_PREVIEW_AVATAR_SIZE,
        )
        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceXs)) {
            Text(
                text = comment.author.login,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            )
            CommentMessage(
                comment = comment,
                textStyle =
                    MaterialTheme.typography.bodySmall.copy(
                        fontSize = COMMENT_PREVIEW_TEXT_SIZE,
                        color = colors.textSecondary75,
                    ),
            )
        }
    }
}

/**
 * Заголовок блока комментариев (P7.T12 вход, D6) — кликабельная строка-ссылка на весь экран
 * комментариев, отдельно от инлайн-превью под ней ([CommentsPreviewList], P13.T12, см. KDoc
 * файла) — единственная точка входа с пагинацией/сортировкой/голосованием остаётся полный экран.
 * `Strings.releaseCommentsTitle(count)` уже несёт число, поэтому текст самодостаточен без
 * дополнительной подписи.
 */
@Composable
private fun CommentsLinkRow(
    commentCount: Int,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    val title = strings.releaseCommentsTitle(commentCount)

    // Подтверждено на устройстве (Фаза 11, T9): Text{} не сливается с кликабельным Row сам по
    // себе — тот же паттерн, что и остальные M3/самописные clickable-строки этой фазы.
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .clearAndSetSemantics { contentDescription = title },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Track A (design-match-remaining-screens, 2026-09-04): заголовки секций карточки Title
        // Detail на макете — 14px/700 (было `titleMedium` — 16px/700), тот же приём, что и
        // `HeroSectionTitle` в `ReleaseHeaderSection.kt`/секция серий в `ReleaseEpisodesSection.kt`.
        Text(
            text = title,
            style =
                MaterialTheme.typography.titleSmall.copy(
                    fontSize = COMMENTS_TITLE_SIZE,
                    fontWeight = FontWeight.Bold,
                ),
        )
        AnixIcon(name = "arrow_forward", contentDescription = null)
    }
}

/** См. `ReleaseDetailsViewModel.COMMENTS_PREVIEW_LIMIT` (та же цифра, дублируется намеренно —
 *  экран не должен знать о деталях загрузки, вьюмодель не должна знать о рендере). */
private val COMMENT_PREVIEW_AVATAR_SIZE = 30.dp
private val COMMENT_PREVIEW_BORDER_WIDTH = 1.dp
private val COMMENT_PREVIEW_TEXT_SIZE = 12.5.sp
private val COMMENTS_TITLE_SIZE = 14.sp

// Правый ящик Expanded (мокап `showDetail`, 2026-09-15): контентный padding 0/24/30 —
// горизонталь и низ здесь (верх задаёт hero-нахлёст шапки); ширина самого ящика (520dp) —
// константа `ListDetailHost`, она владеет раскладкой поверх списка. Литеральные значения
// одного блока макета — не общие токены AnixDimens.
private val DRAWER_CONTENT_PADDING = 24.dp
private val DRAWER_BOTTOM_PADDING = 30.dp

/**
 * P17.T3 — скелетон карточки тайтла: обложка-герой во всю ширину, заголовок, мета-строки, кнопки
 * «Смотреть»/статус и абзац описания — те же блоки и порядок, что у загруженного экрана.
 *
 * P17.T4: если тайтл открыли касанием постера, обложка — уже эта картинка (а не заглушка) и цель
 * перелёта постера: экран загружается позже анимации перехода, и без готовой цели постер не
 * «прилетел» бы никуда (проверено записью экрана iOS-симулятора).
 */
@Composable
private fun ReleaseDetailsSkeleton(
    releaseId: Int,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val pressedUrl = pressedPosterUrl(releaseId)
    SkeletonContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(dimens.space12)) {
            val heroModifier = Modifier.fillMaxWidth().height(RELEASE_SKELETON_HERO_HEIGHT)
            if (pressedUrl != null) {
                AnixAsyncImage(
                    model = pressedUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = heroModifier.sharedPosterTarget(releaseId),
                    placeholderMemoryCacheKey = pressedPosterMemoryKey(releaseId),
                )
            } else {
                SkeletonBox(modifier = heroModifier, shape = RectangleShape)
            }
            Column(
                modifier = Modifier.padding(horizontal = dimens.spaceM),
                verticalArrangement = Arrangement.spacedBy(dimens.space12),
            ) {
                SkeletonLine(widthFraction = 0.75f, height = RELEASE_SKELETON_TITLE_HEIGHT)
                SkeletonLine(widthFraction = 0.5f)
                SkeletonLine(widthFraction = 0.6f)
                Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                    SkeletonBox(
                        modifier = Modifier.weight(1f).height(RELEASE_SKELETON_BUTTON_HEIGHT),
                        shape = RoundedCornerShape(dimens.cornerM),
                    )
                    SkeletonBox(
                        modifier = Modifier.width(RELEASE_SKELETON_STATUS_WIDTH).height(RELEASE_SKELETON_BUTTON_HEIGHT),
                        shape = RoundedCornerShape(dimens.cornerM),
                    )
                }
                repeat(RELEASE_SKELETON_DESCRIPTION_LINES) { SkeletonLine() }
                SkeletonLine(widthFraction = 0.4f)
            }
        }
    }
}

/** Фаза экрана для кроссфейда скелетон/ошибка/контент. */
private enum class DetailsPhase { LOADING, ERROR, CONTENT }

private const val DETAILS_CROSSFADE_MS = 220

private val RELEASE_SKELETON_HERO_HEIGHT = 260.dp
private val RELEASE_SKELETON_TITLE_HEIGHT = 24.dp
private val RELEASE_SKELETON_BUTTON_HEIGHT = 44.dp
private val RELEASE_SKELETON_STATUS_WIDTH = 120.dp
private const val RELEASE_SKELETON_DESCRIPTION_LINES = 4
