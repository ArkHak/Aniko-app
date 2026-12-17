package com.aniko.app

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.aniko.app.feature.collections.CollectionsScreen
import com.aniko.app.feature.comments.ReleaseCommentsScreen
import com.aniko.app.feature.feed.FeedScreen
import com.aniko.app.feature.gallery.TokenGalleryScreen
import com.aniko.app.feature.home.HomeScreen
import com.aniko.app.feature.library.LibraryScreen
import com.aniko.app.feature.notifications.NotificationsScreen
import com.aniko.app.feature.pairing.PhoneTvPairingScreen
import com.aniko.app.feature.player.PlayerScreen
import com.aniko.app.feature.profile.ProfileScreen
import com.aniko.app.feature.release.ReleaseDetailsScreen
import com.aniko.app.feature.schedule.ScheduleScreen
import com.aniko.app.feature.search.SearchScreen
import com.aniko.app.feature.settings.NotificationSettingsScreen
import com.aniko.app.feature.settings.SettingsScreen
import com.aniko.app.feature.television.TelevisionCatalogScreen
import com.aniko.app.feature.television.TelevisionHomeScreen
import com.aniko.app.feature.television.TelevisionReleaseDetailsScreen
import com.aniko.app.feature.tv.TvScreen
import com.aniko.app.navigation.AnixDestination
import com.aniko.app.navigation.DetailPaneRoute
import com.aniko.app.navigation.DetailPaneStack
import com.aniko.app.navigation.DetailPaneStacks
import com.aniko.app.navigation.DetailPaneTab
import com.aniko.app.navigation.ListDetailHost
import com.aniko.app.navigation.TitleNavigator
import com.aniko.app.navigation.navigateToTabRoot
import com.aniko.data.locale.LocaleStore
import com.aniko.data.theme.ThemeStore
import com.aniko.player.isAndroidTv
import com.aniko.ui.transition.LocalPosterVisibilityScope
import com.aniko.ui.transition.LocalSharedTransitionScope

/**
 * Граф маршрутов основного каркаса — вынесен из [App.kt] в отдельный файл (detekt
 * `TooManyFunctions`). Сами маршруты разложены по трём `NavGraphBuilder`-расширениям ниже.
 */
@Suppress("LongParameterList") // themeStore добавлен аддитивно к уже существовавшему набору
// параметров (тот же случай, что и `AnixSessionGate` в App.kt) — граф маршрутов остаётся тонким
// прокси без собственного стейта, дробить дальше означало бы заводить объект конфигурации ради
// самого счётчика.
@Composable
internal fun AnixNavGraph(
    navController: NavHostController,
    paneStacks: DetailPaneStacks,
    titleNavigator: TitleNavigator,
    localeStore: LocaleStore,
    themeStore: ThemeStore,
    modifier: Modifier = Modifier,
) {
    val television = remember { isAndroidTv() }
    // P17.T4 — корень shared-element переходов (постер карточки → обложка экрана тайтла), см.
    // `com.aniko.ui.transition.SharedPoster.kt`. Маршруты отдают свой анимационный scope через
    // [WithPosterTransitionScope].
    SharedTransitionLayout(modifier = modifier) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this) {
            NavHost(
                navController = navController,
                startDestination = AnixDestination.Home,
            ) {
                listSectionRoutes(navController, paneStacks, titleNavigator, television)
                titleDetailRoutes(navController, titleNavigator, television)
                chromeRoutes(navController, paneStacks, titleNavigator, localeStore, themeStore)
            }
        }
    }
}

/**
 * `composable<T>`, отдающий анимационный scope маршрута постерам внутри
 * ([LocalPosterVisibilityScope]) — без него `sharedPosterSource`/`sharedPosterTarget` не участвуют в
 * переходе (P17.T4). Переходы маршрута — как у обычного `composable` (`null` — дефолт `NavHost`).
 */
private inline fun <reified T : Any> NavGraphBuilder.posterComposable(
    noinline enterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? = null,
    noinline exitTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition?)? = null,
    noinline popEnterTransition: (AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition?)? =
        enterTransition,
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = enterTransition,
        exitTransition = exitTransition,
        popEnterTransition = popEnterTransition,
    ) { entry ->
        CompositionLocalProvider(LocalPosterVisibilityScope provides this) { content(entry) }
    }
}

/**
 * Переносит открытый тайтл между маршрутом [com.aniko.app.navigation.AdaptiveTitleNavigator]
 * (compact) и [DetailPaneStack] (wide) при смене [isTwoPane] — вынесена из [App.kt] в отдельный
 * файл (detekt `TooManyFunctions`).
 *
 * Известное упрощение: обрабатывает только САМЫЙ ВЕРХНИЙ элемент соответствующего стека. Если на
 * compact параллельно открыты и `Details`, и `Comments` (`Comments` поверх `Details` в истории
 * [navController]), при переходе на wide смигрирует только верхний `Comments` — `Details`
 * останется висеть в истории [navController] непереехавшим. Не создаёт видимых проблем на
 * практике ([DetailPaneStack.open] всё равно требует `Details` под `Comments`, см. её KDoc), но
 * не покрывает произвольную глубину стека — полная миграция потребовала бы обхода всего
 * `NavController.currentBackStack`, что не укладывалось по объёму Фазы 5.
 */
internal fun migratePaneRoutes(
    navController: NavHostController,
    currentPaneStack: () -> DetailPaneStack,
    isTwoPane: Boolean,
) {
    if (isTwoPane) {
        val entry = navController.currentBackStackEntry
        when {
            entry != null && entry.destination.hasRoute(AnixDestination.ReleaseDetails::class) -> {
                val route = entry.toRoute<AnixDestination.ReleaseDetails>()
                currentPaneStack().open(DetailPaneRoute.Details(route.releaseId))
                navController.popBackStack()
            }
            entry != null && entry.destination.hasRoute(AnixDestination.ReleaseComments::class) -> {
                val route = entry.toRoute<AnixDestination.ReleaseComments>()
                currentPaneStack().open(DetailPaneRoute.Comments(route.releaseId))
                navController.popBackStack()
            }
        }
    } else {
        // Уходим с wide на compact: мигрирует только стек ТЕКУЩЕЙ вкладки (видимой в момент
        // ресайза); стеки остальных вкладок остаются «припаркованными» и снова видны при
        // возврате на Expanded — то же упрощение, что и «только верхний элемент» выше.
        currentPaneStack().entries.forEach { route -> navController.navigate(route.toDestination()) }
        currentPaneStack().clear()
    }
}

internal fun DetailPaneRoute.toDestination(): AnixDestination =
    when (this) {
        is DetailPaneRoute.Details -> AnixDestination.ReleaseDetails(releaseId)
        is DetailPaneRoute.Comments -> AnixDestination.ReleaseComments(releaseId)
    }

/**
 * Пять корневых маршрутов каркаса (P5.T5): Home/Search/Schedule/Library оборачиваются в
 * [ListDetailHost] (P5.T3), а TV пока содержит только список каналов без detail-панели.
 *
 * `enterTransition`/`exitTransition` = `None` на всех пяти — иначе действует дефолт самого
 * `NavHost` (не переопределён нигде в [AnixNavGraph]): `androidx.navigation:navigation-compose`
 * с версии 2.8 анимирует КАЖДЫЙ `composable()` без явного оверрайда через `fadeIn(tween(700))`/
 * `fadeOut(tween(700))` (сверено с реальным `NavHost.kt` из sources-jar артефакта
 * `navigation-compose-android:2.9.7`). Живая проверка на эмуляторе (`dumpsys gfxinfo`) подтвердила
 * реальный джанк при переключении вкладок (78–100% janky-кадров), но A/B-тест того же перехода с
 * этими `None` против дефолтного fade НЕ показал измеримой разницы (в пределах шума), а джанк той
 * же интенсивности воспроизвёлся даже на локальной рекомпозиции без единой навигации — то есть
 * жалоба "фриз при переключении вкладок", скорее всего, НЕ объясняется полностью этим 700мс-фейдом
 * (честный вывод расследования, не переоценивать). Оставлено как отдельное валидное улучшение:
 * bottom-таб-бары по конвенции Material Design (см. Now-in-Android) не анимируют переключение
 * между вкладками верхнего уровня — мгновенный переход здесь корректен сам по себе, независимо от
 * того, решает ли он замеченный джанк целиком. `titleDetailRoutes`/`chromeRoutes` ниже (drill-down
 * на карточку релиза/комментарии/плеер/настройки) сохраняют дефолтный fade — он уместен для
 * перехода "вглубь", не между вкладками. Единственное исключение — `AnixDestination.Profile`
 * в `chromeRoutes`: это 6-я вкладка таб-бара (см. [com.aniko.app.navigation.AnixSection]),
 * поэтому она обязана переключаться так же мгновенно, как и эти пять, хотя физически объявлена
 * в другой функции (её `composable` читает `themeStore`/навигацию в `actions`, которых нет у
 * этой группы маршрутов, см. KDoc `chromeRoutes`).
 */
private fun NavGraphBuilder.listSectionRoutes(
    navController: NavHostController,
    paneStacks: DetailPaneStacks,
    titleNavigator: TitleNavigator,
    television: Boolean,
) {
    posterComposable<AnixDestination.Home>(
        enterTransition = { EnterTransition.None },
        exitTransition = { listExitTransition() },
        popEnterTransition = { listPopEnterTransition() },
    ) {
        if (television) {
            TelevisionHomeScreen(onReleaseClick = titleNavigator::openTitle)
        } else {
            ListDetailHost(paneStacks.forTab(DetailPaneTab.HOME)) {
                HomeScreen(
                    onReleaseClick = titleNavigator::openTitle,
                    onCatalogClick = { navController.navigateToTabRoot(AnixDestination.Search) },
                    onScheduleClick = { navController.navigateToTabRoot(AnixDestination.Schedule) },
                    // Track C (2026-09-04): в макете плитка "Filters" (была "Library") ведёт в тот же
                    // Catalog, что и "Popular" — не в `AnixDestination.Library` (он остаётся доступен
                    // через нижнюю навигацию, вкладка "Мои списки", просто эта конкретная плитка Home
                    // больше туда не ведёт, см. KDoc `HomeQuickActions`).
                    onFilterClick = { navController.navigateToTabRoot(AnixDestination.Search) },
                    onFeedClick = { navController.navigate(AnixDestination.Feed) },
                    onCollectionsClick = { navController.navigate(AnixDestination.Collections) },
                )
            }
        }
    }
    posterComposable<AnixDestination.Search>(
        enterTransition = { EnterTransition.None },
        exitTransition = { listExitTransition() },
        popEnterTransition = { listPopEnterTransition() },
    ) {
        if (television) {
            TelevisionCatalogScreen(onReleaseClick = titleNavigator::openTitle)
        } else {
            ListDetailHost(paneStacks.forTab(DetailPaneTab.SEARCH)) {
                SearchScreen(onReleaseClick = titleNavigator::openTitle)
            }
        }
    }
    posterComposable<AnixDestination.Schedule>(
        enterTransition = { EnterTransition.None },
        exitTransition = { listExitTransition() },
        popEnterTransition = { listPopEnterTransition() },
    ) {
        ListDetailHost(paneStacks.forTab(DetailPaneTab.SCHEDULE)) { ScheduleScreen() }
    }
    posterComposable<AnixDestination.Tv>(
        enterTransition = { EnterTransition.None },
        exitTransition = { listExitTransition() },
        popEnterTransition = { listPopEnterTransition() },
    ) {
        TvScreen()
    }
    posterComposable<AnixDestination.Library>(
        enterTransition = { EnterTransition.None },
        exitTransition = { listExitTransition() },
        popEnterTransition = { listPopEnterTransition() },
    ) {
        ListDetailHost(paneStacks.forTab(DetailPaneTab.LIBRARY)) {
            LibraryScreen(onReleaseClick = titleNavigator::openTitle)
        }
    }
}

/**
 * Полноэкранные маршруты карточки релиза/комментариев. Сюда [TitleNavigator] ведёт на
 * Compact и Medium всегда; на Expanded (Desktop, 2026-09-15) карточка/комментарии живут в правом
 * ящике [ListDetailHost] поверх списка (см. её KDoc) — с 2026-10-13 ящик обслуживает и
 * Profile/Notifications, поэтому эти маршруты на Expanded остаются только для deep link'ов.
 * Плеер — полноэкранный маршрут на всех размерах окна.
 */
private fun NavGraphBuilder.titleDetailRoutes(
    navController: NavHostController,
    titleNavigator: TitleNavigator,
    television: Boolean,
) {
    // Без перелёта постера (обычный `composable`, без scope для `sharedPosterTarget`): переход —
    // shared axis Z, см. KDoc `TitleTransitions.kt`.
    composable<AnixDestination.ReleaseDetails>(
        enterTransition = { titleEnterTransition() },
        exitTransition = { titleExitTransition() },
        popEnterTransition = { titlePopEnterTransition() },
        popExitTransition = { titlePopExitTransition() },
    ) { entry ->
        val route: AnixDestination.ReleaseDetails = entry.toRoute()
        if (television) {
            TelevisionReleaseDetailsScreen(
                releaseId = route.releaseId,
                pendingEpisodeSourceId = route.pendingEpisodeSourceId,
                pendingEpisodePosition = route.pendingEpisodePosition,
                pendingVoiceTypeId = route.pendingVoiceTypeId,
                onEpisodeClick = titleNavigator::openPlayer,
            )
        } else {
            ReleaseDetailsScreen(
                releaseId = route.releaseId,
                pendingEpisodeSourceId = route.pendingEpisodeSourceId,
                pendingEpisodePosition = route.pendingEpisodePosition,
                pendingVoiceTypeId = route.pendingVoiceTypeId,
                onEpisodeClick = titleNavigator::openPlayer,
            )
        }
    }
    composable<AnixDestination.ReleaseComments> { entry ->
        val route: AnixDestination.ReleaseComments = entry.toRoute()
        ReleaseCommentsScreen(releaseId = route.releaseId)
    }
    // Без анимаций (как и пять таб-рутов выше, см. KDoc `listSectionRoutes`): дефолтный
    // 700ms fade NavHost при входе/выходе плеера держал в композиции ДВА экрана плеера
    // одновременно (старый entry жив, пока не завершится exit-переход) — два живых WebView с
    // видео поверх друг друга («два плеера дублируются и накладываются», жалоба 2026-09-08,
    // см. журнал). Видео-поверхности переключаются мгновенно, без кросс-фейда — как у всех
    // нормальных видеоплееров.
    composable<AnixDestination.Player>(
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) { entry ->
        val route: AnixDestination.Player = entry.toRoute()
        PlayerScreen(
            releaseId = route.releaseId,
            sourceId = route.sourceId,
            position = route.position,
            hostKey = route.hostKey,
            // Не `titleNavigator.back()`: на wide-экранах он сначала разбирает стек detail-панелей,
            // а плеер лежит полноэкранным маршрутом ПОВЕРХ них — «назад» из плеера обязан снимать
            // именно маршрут (см. KDoc `PlayerScreen.onBack`).
            onBack = { navController.popBackStack() },
        )
    }
}

/**
 * Profile (таб) + Settings и остальные экраны, открываемые из него (NotificationSettings).
 * Маршрут `TokenGallery` тоже объявлен здесь, но из UI недостижим: пункт «Дизайн-токены» убран
 * из `SettingsScreen` по запросу пользователя (2026-09-21), сам экран оставлен в коде.
 *
 * P13.T2 развернула прежний поток: раньше `Settings` был вкладкой таб-бара, а `Profile` —
 * дочерним экраном («Настройки» → «Мой профиль»). Теперь `Profile` сам вкладка таб-бара
 * (см. [AnixSection]), а `Settings` — дочерний маршрут, открываемый шестерёнкой из `TopAppBar`
 * `ProfileScreen.kt` ([ProfileScreen.onSettingsClick]).
 *
 * Живой фидбек пользователя (2026-09-11) развернул часть P13.T2 про тему: `AnixThemePicker`
 * переезжает ОБРАТНО на `SettingsScreen` (был там до P13.T2, затем P13.T2 перенёс его на
 * `ProfileScreen` под мокап — теперь пользователь явно попросил вернуть) — отсюда `themeStore`
 * читается снова для `AnixDestination.Settings`, а не для `Profile`. Язык (`AnixLanguagePicker`)
 * этой правкой не тронут — остаётся в `Settings`, как и был всё это время. Футер сайдбара
 * (`sidebarFooter` `AdaptiveScaffold`) с 2026-09-18 занят кнопками уведомлений/настроек
 * (`SidebarChromeActions` в `App.kt`) — они переехали туда из топбара профиля по запросу
 * пользователя; переключателя языка там больше нет (убран 2026-09-17 как дубль пункта «Язык»).
 *
 * `AnixDestination.Profile` ниже явно оверрайдит `enterTransition`/`exitTransition` на `None` —
 * это 6-я вкладка таб-бара (см. [AnixSection]), обязана переключаться так же мгновенно, как
 * пять маршрутов `listSectionRoutes` (см. её подробный KDoc), просто физически объявлена здесь,
 * а не там, по причинам выше (тема/навигация в `actions`), не по причине другого UX-поведения.
 * Остальные маршруты этой функции (Settings/Notifications/Feed/Collections/TokenGallery/
 * NotificationSettings) — дочерние drill-down экраны, дефолтный fade для них уместен.
 */
private fun NavGraphBuilder.chromeRoutes(
    navController: NavHostController,
    paneStacks: DetailPaneStacks,
    titleNavigator: TitleNavigator,
    localeStore: LocaleStore,
    themeStore: ThemeStore,
) {
    composable<AnixDestination.Settings> {
        val languageTag by localeStore.languageTag.collectAsStateWithLifecycle()
        val themeMode by themeStore.themeMode.collectAsStateWithLifecycle()
        SettingsScreen(
            onBack = { navController.popBackStack() },
            onNotificationsClick = { navController.navigate(AnixDestination.NotificationSettings) },
            onTvPairingClick = { navController.navigate(AnixDestination.TvPairing) },
            languageTag = languageTag,
            onLanguageTagChange = localeStore::setLanguageTag,
            themeMode = themeMode,
            onThemeModeChange = themeStore::setThemeMode,
        )
    }
    composable<AnixDestination.Profile>(
        // Profile — 6-я вкладка таб-бара (см. KDoc функции выше и KDoc `listSectionRoutes`) —
        // должна переключаться так же мгновенно, как Home/Search/Schedule/Tv/Library, а не с
        // дефолтным 700ms fade `navigation-compose`.
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
    ) {
        // С 2026-10-13 профиль завёрнут в ListDetailHost, как четыре списочные вкладки: на
        // Expanded тайтл открывается в том же правом ящике (раньше здесь был всегда
        // полноэкранный маршрут — единственный экран с другой анимацией открытия карточки).
        ListDetailHost(paneStacks.forTab(DetailPaneTab.PROFILE)) {
            ProfileScreen(
                onSettingsClick = { navController.navigate(AnixDestination.Settings) },
                onNotificationsClick = { navController.navigate(AnixDestination.Notifications) },
                onReleaseClick = titleNavigator::openTitle,
                // Track A (точное соответствие макету): ссылка "My Lists →" в шапке профиля ведёт
                // на тот же маршрут, что и вкладка таб-бара `Library` (см. KDoc
                // `ProfileScreen.onOpenLists`). Переход обязан идти через `navigateToTabRoot`, а не
                // голым `navigate()` — иначе в стеке появляется второй экземпляр Library и ломается
                // учёт saveState/restoreState вкладок (см. KDoc `navigateToTabRoot`).
                onOpenLists = { navController.navigateToTabRoot(AnixDestination.Library) },
            )
        }
    }
    composable<AnixDestination.Notifications> {
        // Та же обёртка, что у Profile: на Expanded тайтл из уведомления открывается в ящике,
        // а не полноэкранным маршрутом — единообразие открытия карточки на всех экранах.
        ListDetailHost(paneStacks.forTab(DetailPaneTab.NOTIFICATIONS)) {
            NotificationsScreen(
                onBack = { navController.popBackStack() },
                onReleaseClick = titleNavigator::openTitle,
            )
        }
    }
    composable<AnixDestination.Feed> {
        FeedScreen(onBack = { navController.popBackStack() })
    }
    composable<AnixDestination.Collections> {
        CollectionsScreen(onBack = { navController.popBackStack() })
    }
    composable<AnixDestination.TokenGallery> {
        TokenGalleryScreen(onBack = { navController.popBackStack() })
    }
    composable<AnixDestination.NotificationSettings> {
        NotificationSettingsScreen(onBack = { navController.popBackStack() })
    }
    composable<AnixDestination.TvPairing> {
        PhoneTvPairingScreen(onBack = { navController.popBackStack() })
    }
}
