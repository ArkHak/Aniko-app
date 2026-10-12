package com.aniko.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.aniko.app.feature.comments.ReleaseCommentsScreen
import com.aniko.app.feature.release.ReleaseDetailsScreen
import com.aniko.ui.adaptive.AnixWindowSize
import com.aniko.ui.adaptive.LocalAnixWindowSize
import com.aniko.ui.theme.AnixThemeTokens
import com.aniko.ui.transition.LocalPosterCoveredId
import com.aniko.ui.transition.LocalPosterCoveredScope
import com.aniko.ui.transition.LocalPosterVisibilityScope
import com.aniko.ui.transition.LocalSharedTransitionScope
import org.koin.compose.viewmodel.koinViewModel

/**
 * Хост detail-панели поверх list-секций (P5.T3, трек B; desktop-проход 2026-09-15).
 *
 * До 2026-09-08 здесь жил `ListDetailPaneScaffold` из material3-adaptive (две панели рядом);
 * 2026-09-08 панели были выключены на всех размерах по тогдашнему макету; desktop-артборд мокапа
 * Claude Design (2026-09-15, блок `showDetail`) возвращает панель, но в другой форме — НЕ
 * разделение списка на колонки, а **правый ящик поверх списка**:
 * `position:absolute;top/right/bottom:0;width:520px;background:--bg-elevated;
 * border-left:1px solid --w09; box-shadow:-24px 0 60px rgba(0,0,0,0.4)`. Поэтому
 * material3-adaptive отсюда убран окончательно: его двухпанельная раскладка с
 * `defaultPanePreferredWidth` этот дизайн не выражает, а нужный результат — тривиальный [Box]
 * с оверлеем. Это также снимает историческую границу "единственный файл с импортом
 * experimental material3-adaptive" (она была нужна ровно для того кода, что удалён).
 *
 * Размерная вилка:
 * - `Expanded` + непустой [DetailPaneStack] — список + ящик 520dp поверх него справа;
 *   закрытие — `TitleNavigator.back()` (кнопка "назад" на hero обложки
 *   `ReleaseDetailsScreen`, см. её KDoc) / `DetailPaneStack.pop()`.
 * - `Expanded` + пустой стек, а также Compact/Medium всегда — только [listPane]: на
 *   Compact/Medium тайтл открывается полноэкранным маршрутом (`AdaptiveTitleNavigator`,
 *   `panesEnabled` в `App.kt` — `true` только на `Expanded`).
 *
 * [listPane] вызывается РОВНО из одного места композиции (фикс 2026-09-18, «каталог прыгает
 * наверх при открытии карточки»): раньше список рисовался в двух разных позициях — отдельная
 * early-return ветка для «ящика нет» и первый ребёнок [Box] для «ящик есть». Открытие/закрытие
 * ящика переносило список между этими позициями, и всё его поддерево (включая `LazyGrid` со
 * скроллом) уничтожалось и создавалось заново с позиции 0 — `rememberSaveable` здесь не
 * спасает, потому что при переносе между call site внутри одного SaveableStateRegistry нода
 * просто unregister'ится, не дожидаясь `performSave()`. Теперь список — всегда первый ребёнок
 * единственного [Box], а ящик — условный второй: поддерево списка не покидает композицию, и
 * скролл живёт сам, без каких-либо изменений в экранах-списках (Каталог/Главная/Библиотека/
 * Расписание — все четыре чинятся этим одним местом, см. `AppNavGraph.kt`).
 *
 * Скрим под ящиком не рисуется (в мокапе его нет — список остаётся читаемым слева от ящика);
 * клик по списку под ящиком не перехватывается специально — клик по другой карточке просто
 * заменяет содержимое ящика ([DetailPaneStack.open] сбрасывает стек до нового `Details`).
 */
@Composable
fun ListDetailHost(
    paneStack: DetailPaneStack,
    modifier: Modifier = Modifier,
    listPane: @Composable () -> Unit,
) {
    val drawerRoute =
        if (LocalAnixWindowSize.current == AnixWindowSize.Expanded) paneStack.top else null

    // P17.T4 — ящик выезжает справа (и уезжает при закрытии), а не появляется рывком; на время
    // ухода в нём остаётся последний показанный тайтл ([lastRoute]), иначе он опустел бы
    // посреди анимации. Transition поднят из AnimatedVisibility наружу, чтобы знать момент
    // бегущей анимации для [coveredPosterId].
    val drawerTransition = updateTransition(drawerRoute != null, label = "detailDrawer")
    var lastRoute by remember { mutableStateOf(drawerRoute) }
    if (drawerRoute != null) lastRoute = drawerRoute

    // Волна 2 Фазы 17 — перелёт постера в ящик. Список при открытии ящика не покидает композицию,
    // поэтому постер-источник перепривязывается к [coveredScope] на время полётов: фреймворк видит
    // пару «источник уходит → цель приходит» и анимирует полёт. В покое открытого ящика источник
    // остаётся в NavHost-scope и рисуется на месте карточки — иначе карточка-источник остаётся
    // пустой всё время, пока открыт ящик (sharedElement рисуется только в позиции цели).
    // На закрытии targetState covered-перехода переключается PostExit → Visible, переход бежит,
    // и обратный перелёт анимируется симметрично открытию. В гейт включён и currentState: на
    // первом кадре закрытия drawerRoute уже null, а isRunning/flight ещё false — без currentState
    // карточка на один кадр осталась бы в settled NavHost-переходе, и bounds-анимация матча
    // сконфигурировалась бы мгновенным снапом (перелёт «отравляется»).
    val flightActive = LocalSharedTransitionScope.current?.isTransitionActive == true
    val coveredPosterId =
        when {
            drawerRoute is DetailPaneRoute.Details ->
                if (drawerTransition.isRunning || flightActive) drawerRoute.releaseId else null

            drawerTransition.currentState || drawerTransition.isRunning || flightActive ->
                (lastRoute as? DetailPaneRoute.Details)?.releaseId

            else -> null
        }
    val coveredTransition =
        updateTransition(
            if (drawerRoute is DetailPaneRoute.Details) EnterExitState.PostExit else EnterExitState.Visible,
            label = "coveredPoster",
        )
    val coveredScope = remember(coveredTransition) { CoveredPosterScope(coveredTransition) }
    // keep-alive: без анимируемых значений coveredTransition «защёлкивается» в targetState за один
    // кадр, и дочерний Boolean-переход bounds-анимации общего элемента стартует уже в конечном
    // состоянии — bounds снапаются мгновенно. Перелёт в оверлее ведётся bounds-анимацией
    // ПРИХОДЯЩЕЙ стороны матча (SharedContentNode.approachPlaceMatchInTransition обновляет
    // matchState.currentBounds только у target-элемента): на открытии ею была шапка ящика (её
    // drawerTransition и так бежит весь слайд), а на закрытии — карточка-источник, чей
    // coveredTransition без этого трюка летал бы 0 кадров. Значение нигде не используется, важна
    // сама длительность бега перехода.
    coveredTransition.animateFloat(
        transitionSpec = { tween(DRAWER_ANIMATION_MS) },
        label = "coveredPosterKeepAlive",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    CompositionLocalProvider(
        LocalPosterCoveredId provides coveredPosterId,
        LocalPosterCoveredScope provides coveredScope,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            listPane()

            drawerTransition.AnimatedVisibility(
                visible = { it },
                modifier = Modifier.align(Alignment.TopEnd),
                enter = slideInHorizontally(tween(DRAWER_ANIMATION_MS)) { it } + fadeIn(tween(DRAWER_ANIMATION_MS)),
                exit = slideOutHorizontally(tween(DRAWER_ANIMATION_MS)) { it } + fadeOut(tween(DRAWER_ANIMATION_MS)),
            ) {
                val shownRoute = lastRoute ?: return@AnimatedVisibility
                // Перелёт постера в ящик: scope видимости ящика (этот выезд за
                // DRAWER_ANIMATION_MS, управляемый drawerRoute) отдаётся целям внутри как
                // LocalPosterVisibilityScope. NavHost при открытии ящика не переходит, поэтому без
                // этого провайдера sharedPosterTarget в шапке ящика был бы no-op (SharedPoster.kt).
                CompositionLocalProvider(LocalPosterVisibilityScope provides this) {
                    DetailDrawer(shownRoute)
                }
            }
        }
    }
}

@Composable
private fun DetailDrawer(shownRoute: DetailPaneRoute) {
    // border-left 1px --w09 из мокапа — рисуем через drawBehind (Modifier.border умеет
    // только все четыре стороны), поверх собственного фона ящика.
    val borderColor = AnixThemeTokens.colors.overlay09
    Box(
        modifier =
            Modifier
                .fillMaxHeight()
                .width(DETAIL_DRAWER_WIDTH)
                // box-shadow:-24px 0 60px rgba(0,0,0,0.4) — Compose не даёт задать смещение
                // и размытие тени отдельно; 24dp elevation с прозрачным клипом — ближайший
                // встроенный эквивалент (тень уходит влево от правого ящика симметрично).
                .shadow(DETAIL_DRAWER_SHADOW_ELEVATION, RectangleShape, clip = false)
                .background(MaterialTheme.colorScheme.surface)
                .drawBehind {
                    drawLine(
                        color = borderColor,
                        start = Offset.Zero,
                        end = Offset(0f, size.height),
                        strokeWidth = DETAIL_DRAWER_BORDER_WIDTH.toPx(),
                    )
                },
    ) {
        // key(route) обязателен: ящик живёт вне NavBackStackEntry, у него нет собственного
        // ViewModelStoreOwner на маршрут — без key(...) koinViewModel() внутри
        // DetailPaneContent возьмёт ОДИН И ТОТ ЖЕ ViewModelStoreOwner для всех тайтлов
        // подряд, и при клике по другому релизу в списке пользователь увидит старые
        // данные предыдущего тайтла.
        key(shownRoute) { DetailPaneContent(shownRoute) }
    }
}

@Composable
private fun DetailPaneContent(route: DetailPaneRoute) {
    val titleNavigator = LocalTitleNavigator.current
    when (route) {
        is DetailPaneRoute.Details ->
            ReleaseDetailsScreen(
                releaseId = route.releaseId,
                onEpisodeClick = { releaseId, sourceId, position, host ->
                    titleNavigator.openPlayer(releaseId, sourceId, position, host)
                },
                viewModel = koinViewModel(key = "detail-pane-release-${route.releaseId}"),
            )

        is DetailPaneRoute.Comments ->
            ReleaseCommentsScreen(
                releaseId = route.releaseId,
                viewModel = koinViewModel(key = "detail-pane-comments-${route.releaseId}"),
            )
    }
}

// Литеральные px-значения desktop-артборда мокапа (`showDetail`, блок правого ящика) — не сведены
// к общим токенам AnixDimens намеренно: это точные величины одного конкретного места макета,
// а не переиспользуемые design-токены (тот же приём, что у hero-констант `ReleaseHeaderSection`).
private val DETAIL_DRAWER_WIDTH = 520.dp
private val DETAIL_DRAWER_SHADOW_ELEVATION = 24.dp
private val DETAIL_DRAWER_BORDER_WIDTH = 1.dp

/** Длительность выезда/ухода ящика деталей (P17.T4). */
private const val DRAWER_ANIMATION_MS = 260

/**
 * Минимальный [AnimatedVisibilityScope] для постера-источника, накрытого ящиком (волна 2 Фазы 17,
 * `LocalPosterCoveredId`/`LocalPosterCoveredScope` в SharedPoster.kt): `targetState = PostExit`
 * помечает источник «уходящей» стороной перелёта; единственная анимация перехода — keep-alive
 * в [ListDetailHost], нужная чтобы bounds-анимация общего элемента не снапилась за один кадр.
 */
private class CoveredPosterScope(
    override val transition: Transition<EnterExitState>,
) : AnimatedVisibilityScope
