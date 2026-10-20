package com.aniko.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.aniko.app.feature.comments.ReleaseCommentsScreen
import com.aniko.app.feature.player.BackHandler
import com.aniko.app.feature.release.ReleaseDetailsScreen
import com.aniko.ui.adaptive.AnixWindowSize
import com.aniko.ui.adaptive.LocalAnixWindowSize
import com.aniko.ui.theme.AnixThemeTokens
import kotlinx.coroutines.delay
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
    // Системный «назад» (планшет на Expanded) закрывает ящик, а не вкладку под ним (P18.T20).
    BackHandler(enabled = drawerRoute != null) { paneStack.pop() }
    val viewModelOwners = rememberDrawerViewModelOwners(paneStack)

    Box(modifier = modifier.fillMaxSize()) {
        listPane()

        // P17.T4 — ящик выезжает справа (и уезжает при закрытии), а не появляется рывком; на время
        // ухода в нём остаётся последний показанный тайтл ([lastRoute]), иначе он опустел бы
        // посреди анимации.
        var lastRoute by remember { mutableStateOf(drawerRoute) }
        if (drawerRoute != null) lastRoute = drawerRoute
        AnimatedVisibility(
            visible = drawerRoute != null,
            modifier = Modifier.align(Alignment.TopEnd),
            enter = slideInHorizontally(tween(DRAWER_ANIMATION_MS)) { it } + fadeIn(tween(DRAWER_ANIMATION_MS)),
            exit = slideOutHorizontally(tween(DRAWER_ANIMATION_MS)) { it } + fadeOut(tween(DRAWER_ANIMATION_MS)),
        ) {
            val shownRoute = lastRoute ?: return@AnimatedVisibility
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
                // key(route) обязателен: ящик живёт вне NavBackStackEntry — без key(...) состояние
                // одного тайтла переехало бы на другой. ViewModel — в собственном хранилище экрана
                // ящика (а не вкладки): оно очищается, когда экран уходит из стека, а не копится
                // всю сессию (P18.T20).
                key(shownRoute) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides viewModelOwners.ownerFor(shownRoute)) {
                        DetailPaneContent(shownRoute)
                    }
                }
            }
        }
    }
}

/**
 * Хранилища ViewModel экранов ящика: по одному на [DetailPaneRoute], пока он лежит в стеке
 * (тайтл → комментарии → «назад» возвращает тот же ViewModel тайтла, со скроллом и данными).
 * Экран ушёл из стека — его хранилище очищается (`onCleared` у ViewModel).
 */
internal class DrawerViewModelOwners {
    private val owners = mutableMapOf<DetailPaneRoute, ViewModelStoreOwner>()

    fun ownerFor(route: DetailPaneRoute): ViewModelStoreOwner =
        owners.getOrPut(route) {
            object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
        }

    /** Очищает хранилища экранов, которых больше нет в [alive]. */
    fun retainOnly(alive: Collection<DetailPaneRoute>) {
        val gone = owners.keys - alive.toSet()
        gone.forEach { route -> owners.remove(route)?.viewModelStore?.clear() }
    }

    fun clearAll() = retainOnly(emptyList())
}

@Composable
private fun rememberDrawerViewModelOwners(paneStack: DetailPaneStack): DrawerViewModelOwners {
    val owners = remember(paneStack) { DrawerViewModelOwners() }
    val entries = paneStack.entries
    // После кадра, а не в композиции: на время ухода ящика (анимация) его экран ещё рисуется.
    LaunchedEffect(owners, entries) {
        delay(DRAWER_ANIMATION_MS.toLong())
        owners.retainOnly(entries)
    }
    DisposableEffect(owners) { onDispose { owners.clearAll() } }
    return owners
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
                viewModel = koinViewModel(),
            )

        is DetailPaneRoute.Comments ->
            ReleaseCommentsScreen(
                releaseId = route.releaseId,
                viewModel = koinViewModel(),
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
