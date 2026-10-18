package com.aniko.app.feature.home

import androidx.lifecycle.viewModelScope
import com.aniko.app.mvi.BaseViewModel
import com.aniko.data.paging.Paginator
import com.aniko.data.repository.LibraryRepository
import com.aniko.data.repository.ReleaseRepository
import com.aniko.data.repository.ScheduleRepository
import com.aniko.model.AnixError
import com.aniko.model.CatalogFilter
import com.aniko.model.CatalogSort
import com.aniko.model.ListStatus
import com.aniko.model.Release
import com.aniko.model.WeekDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * ViewModel главного экрана под макет (P7.T1/T2, MVI-контракт — см. `HomeContract.kt`).
 *
 * Четыре независимые секции: один [Paginator] («Продолжить смотреть», P5.T8) плюс три
 * непагинированные (баннеры/«Обсуждаемое» он же «Top This Week»/«Новые серии», см.
 * [SectionState]) — каждая грузится сама по себе при создании ViewModel (см. `init`), ошибка
 * одной секции не блокирует остальные.
 *
 * Track C (2026-09-04): секция «Рекомендации» (`recommendationsPaginator`) убрана — grep
 * подтвердил, что `HomeState.recommendations`/`HomeIntent.RetryRecommendations`/
 * `LoadMoreRecommendations` нигде не читались за пределами Home, так что это мёртвый код, а не
 * просто отключённый рендер (см. KDoc [HomeState]). `releaseRepository.recommendationsPaginator()`
 * тоже удалён отдельным коммитом вместе с `.recommendations()`/`.observeRecommendations()`
 * (`ReleaseRepository`, `shared/data`) — проверено, что без вызывающей стороны и не покрыт
 * тестами.
 */
class HomeViewModel(
    private val releaseRepository: ReleaseRepository,
    private val scheduleRepository: ScheduleRepository,
    private val libraryRepository: LibraryRepository,
    private val clock: Clock,
) : BaseViewModel<HomeState, HomeIntent, HomeEffect>(initialState = HomeState()) {
    // Личная история без досмотренного, а не `discover/watching` (общая лента «Сейчас смотрят»),
    // см. KDoc `LibraryRepository.continueWatchingPaginator`.
    private val watchingPaginator = libraryRepository.continueWatchingPaginator()

    init {
        watchingPaginator.state
            .onEach { watching -> updateState { copy(watching = watching) } }
            .launchIn(viewModelScope)

        // Персональные рельсы — по личной истории просмотра, независимо от фильтра «Продолжить
        // смотреть» (см. KDoc loadPersonalRails).
        viewModelScope.launch { loadPersonalRails() }

        dispatch(HomeIntent.LoadMoreWatching)
        dispatch(HomeIntent.RetryBanners)
        dispatch(HomeIntent.RetryDiscussing)
        dispatch(HomeIntent.RetryNewEpisodes)
    }

    override suspend fun handleIntent(intent: HomeIntent) {
        when (intent) {
            HomeIntent.RetryWatching, HomeIntent.LoadMoreWatching -> loadWatching()

            HomeIntent.RetryBanners -> loadBanners()
            HomeIntent.RetryDiscussing -> loadDiscussing()
            HomeIntent.RetryNewEpisodes -> loadNewEpisodes()
            HomeIntent.OpenRandomRelease -> openRandomRelease()
        }
    }

    /**
     * Страница истории может целиком уйти в фильтр «Продолжить смотреть» (всё досмотрено) —
     * тогда секция показала бы пустоту, хотя дальше в истории есть начатое. Дочитываем до
     * [CONTINUE_WATCHING_MAX_EMPTY_PAGES] страниц, пока не появится хоть один тайтл.
     */
    private suspend fun loadWatching() {
        loadNextAndReportIfMoreFailed(watchingPaginator)
        repeat(CONTINUE_WATCHING_MAX_EMPTY_PAGES) {
            val page = watchingPaginator.state.value
            if (page.items.isNotEmpty() || page.endReached || page.error != null) return
            watchingPaginator.loadNext()
        }
    }

    /**
     * Сигнал персональных рельс — первая страница `history` (от свежего к старому), без неё —
     * список «Смотрю». Гость или ошибка сети — сигнала нет, рельс тоже (секции не обязательные).
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException") // нет сигнала = нет рельс
    private suspend fun loadPersonalRails() {
        val signal =
            try {
                libraryRepository.history(0).items.ifEmpty {
                    libraryRepository.myList(ListStatus.WATCHING, 0).items
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
        val rails =
            buildPersonalRails(
                watching = signal.take(PERSONAL_SEED_WINDOW),
                detailsOf = releaseRepository::releaseDetails,
                genrePicks = { genre ->
                    val paginator =
                        releaseRepository.filterPaginator(
                            CatalogFilter(genres = setOf(genre), sort = CatalogSort.POPULARITY),
                        )
                    // Популярное в жанре у «насмотренного» аккаунта часто уже просмотрено целиком
                    // (замечено вживую) — добираем до [GENRE_PICK_PAGES] страниц, пока не хватит нового.
                    repeat(GENRE_PICK_PAGES) {
                        val page = paginator.state.value
                        val enough = page.items.count { it.isFreshForUser() } >= GENRE_PICK_TARGET
                        if (page.endReached || page.error != null || enough) return@repeat
                        paginator.loadNext()
                    }
                    paginator.state.value.items
                },
            )
        updateState { copy(personalRails = rails) }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun openRandomRelease() {
        try {
            val release = releaseRepository.random()
            emitEffect(HomeEffect.NavigateToRelease(release.id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emitEffect(HomeEffect.ShowError(e.toAnixError()))
        }
    }

    /**
     * `Paginator.loadNext()` при ошибке кладёт её в свой `PagingState.error`, ничего не удаляя
     * из уже загруженных [com.aniko.data.paging.PagingState.items]. Если список к этому моменту
     * был пуст — ошибка и так видна через `HomeState.watching.error`.
     * Если список уже непустой — рельса это поле ошибки не показывает никак, поэтому здесь
     * дополнительно шлём [HomeEffect.ShowError] для одноразового уведомления (снекбар).
     */
    private suspend fun loadNextAndReportIfMoreFailed(paginator: Paginator<Release>) {
        paginator.loadNext()
        val state = paginator.state.value
        val error = state.error
        if (error != null && state.items.isNotEmpty()) {
            emitEffect(HomeEffect.ShowError(error))
        }
    }

    // TooGenericExceptionCaught: та же схема, что и в `ReleaseDetailsViewModel.load`/
    // `ScheduleViewModel.load` (P7-фундамент) — любая ошибка сети/API маппится в типизированный
    // `AnixError` для UI, `CancellationException` пробрасывается отдельным catch выше.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun loadBanners() {
        updateState { copy(banners = banners.copy(isLoading = true, error = null)) }
        try {
            val items = releaseRepository.interesting()
            updateState { copy(banners = SectionState(items = items)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateState { copy(banners = SectionState(error = e.toAnixError())) }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun loadDiscussing() {
        updateState { copy(discussing = discussing.copy(isLoading = true, error = null)) }
        try {
            val items = releaseRepository.discussing()
            updateState { copy(discussing = SectionState(items = items)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateState { copy(discussing = SectionState(error = e.toAnixError())) }
        }
    }

    /**
     * LOC-секция «Новые серии» (см. KDoc [HomeState.newEpisodes]) — один снимок
     * `ScheduleRepository.observeSchedule()` (`.first()`: cache-first-поток эмитит максимум
     * дважды — кэш, затем сеть — и сам завершается, см. `CacheFirst.kt`; секции Home достаточно
     * первого эмита, не нужно ждать сетевой дозагрузки отдельно).
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun loadNewEpisodes() {
        updateState { copy(newEpisodes = newEpisodes.copy(isLoading = true, error = null)) }
        try {
            val schedule = scheduleRepository.observeSchedule().first().value
            val releasesToday = schedule.releasesOn(clock.todayWeekDay())
            val inUserLists = releasesToday.filter { it.myListStatus != null }
            val items = inUserLists.ifEmpty { releasesToday }
            updateState { copy(newEpisodes = SectionState(items = items)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            updateState { copy(newEpisodes = SectionState(error = e.toAnixError())) }
        }
    }
}

private fun Exception.toAnixError(): AnixError = this as? AnixError ?: AnixError.Unknown(this)

/**
 * День недели "сегодня" — без `kotlinx-datetime` (не зависимость ни `shared:model`, ни
 * `shared:data`, см. KDoc `WeekDay`), поэтому считается вручную по эпохе UTC: 1970-01-01
 * (день эпохи 0) был четвергом → порядковый номер 3 при `MONDAY = 0 .. SUNDAY = 6`.
 *
 * [TODO: verify live] Приближение по UTC, не по локальному часовому поясу устройства — около
 * полуночи по местному времени секция «Новые серии» может на короткое окно показать вчерашний/
 * завтрашний день расписания. Не блокер P7.T1: `Schedule`/`GET schedule` и так группирует только
 * по дню недели, без точного времени выхода серии (см. KDoc `Schedule`), точная локализация дня
 * не входит в контракt API.
 */
private fun Clock.todayWeekDay(): WeekDay {
    val epochDay = now().epochSeconds.floorDiv(SECONDS_PER_DAY)
    val ordinal = ((epochDay + EPOCH_DAY_ZERO_WEEKDAY_ORDINAL) % DAYS_IN_WEEK + DAYS_IN_WEEK) % DAYS_IN_WEEK
    return WeekDay.entries[ordinal.toInt()]
}

/** Сколько пустых после фильтра страниц истории дочитываем подряд (см. `loadWatching`). */
private const val CONTINUE_WATCHING_MAX_EMPTY_PAGES = 3

/** Сколько страниц каталога по жанру максимум листаем ради рельсы «Ещё в жанре». */
private const val GENRE_PICK_PAGES = 3

/** Сколько «новых» тайтлов достаточно для рельсы жанра. */
private const val GENRE_PICK_TARGET = 10

/** Сколько свежих тайтлов истории служат сигналом для персональных рельс. */
private const val PERSONAL_SEED_WINDOW = 20

private const val SECONDS_PER_DAY = 86_400L
private const val DAYS_IN_WEEK = 7L
private const val EPOCH_DAY_ZERO_WEEKDAY_ORDINAL = 3L
