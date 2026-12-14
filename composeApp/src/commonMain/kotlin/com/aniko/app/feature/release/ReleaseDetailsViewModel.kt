package com.aniko.app.feature.release

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aniko.data.cache.Cached
import com.aniko.data.geo.GeoRegionStore
import com.aniko.data.repository.CommentRepository
import com.aniko.data.repository.EpisodeRepository
import com.aniko.data.repository.LibraryRepository
import com.aniko.data.repository.ReleaseRepository
import com.aniko.data.voicepin.LocalVoicePinStore
import com.aniko.data.voicepreference.TitleVoicePreferenceStore
import com.aniko.model.AnixError
import com.aniko.model.Episode
import com.aniko.model.EpisodeSource
import com.aniko.model.ListStatus
import com.aniko.model.Release
import com.aniko.model.ReleaseDetails
import com.aniko.model.VoiceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * ViewModel карточки релиза (Title Detail, P7.T7-T13, Трек C).
 *
 * `releaseId` не передаётся в конструктор через Koin (`parametersOf` только усложнило бы DI
 * ради параметра, который и так приходит из type-safe навигации) — вместо этого экран сам
 * вызывает [load] из `LaunchedEffect(releaseId)`. [load] идемпотентен для одного и того же id,
 * пока не было ошибки — повторная композиция/пересоздание того же route не долбит сеть.
 *
 * Независимые шаги загрузки после успешного [load]:
 * 1. [loadVoiceTypes] — типы озвучки, первый шаг цепочки резолвинга плеера.
 * 2. [loadDetails] — расширенная карточка `ReleaseDetails` (метаданные/скриншоты/похожее),
 *    сетевая one-shot модель, падает независимо от базового релиза (D1: см. KDoc
 *    [ReleaseDetailsUiState] и [com.aniko.model.ReleaseDetails]).
 * 3. [loadStreamingPlatforms] — легальные стриминг-площадки, тот же принцип "падает молча", что
 *    и у [loadCommentsPreview] (сверено вживую 2026-09-23, см. KDoc [ReleaseDetailsUiState]).
 * 4. Подписка на регион ([observeUserRegion]) + [GeoRegionStore.refreshIfStale] — geo-IP гейтинг
 *    лицензионной блокировки (см. KDoc `ReleaseDetailsUiState.isLicensedPlaybackBlocked`): старт
 *    из персиста сразу, сеть — только если кэш протух (TTL 24 ч), при сбое регион остаётся
 *    последним известным/UNKNOWN и доступ открыт (fail-open).
 *
 * Флоу выбора серии (типы → источники → серии) — простой линейный стейт-машина без пагинации:
 * выбор типа сбрасывает источники и серии, выбор источника сбрасывает серии и переподписывается
 * на локальный оверрайд просмотренного (см. [observeWatchedForSource]). Ошибки на этом флоу не
 * путаются с ошибкой загрузки самого релиза — у них отдельное поле
 * [ReleaseDetailsUiState.episodesStepError], чтобы неудачный запрос источников не перекрывал уже
 * отрисованную карточку релиза.
 *
 * `TooManyFunctions`: один экран — один ViewModel, каждая функция отвечает ровно за один
 * пользовательский интент (load/retry/select.../toggle...) — дробить дальше означало бы либо
 * мигрировать на MVI-контракт (вне объёма трека C), либо резать по произвольной границе ради
 * самого счётчика.
 */
@Suppress( // DI-конструктор: 7 сторов/репозиториев + geoRegionStore (гео-гейтинг лицензионной
    // блокировки, см. KDoc класса) — группировка в конфиг-класс добавила бы косвенность ради
    // обхода линта: Koin-определение (`viewModelOf`) резолвит конструктор напрямую.
    "LongParameterList",
    // Один экран — один ViewModel, см. обоснование в KDoc класса (было до добавления региона).
    "TooManyFunctions",
)
class ReleaseDetailsViewModel(
    private val releaseRepository: ReleaseRepository,
    private val episodeRepository: EpisodeRepository,
    private val libraryRepository: LibraryRepository,
    private val commentRepository: CommentRepository,
    private val titleVoicePreferenceStore: TitleVoicePreferenceStore,
    private val localVoicePinStore: LocalVoicePinStore,
    private val geoRegionStore: GeoRegionStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReleaseDetailsUiState())
    val uiState: StateFlow<ReleaseDetailsUiState> = _uiState.asStateFlow()

    private var loadedReleaseId: Int? = null
    private var watchedJob: Job? = null

    /**
     * Загрузка источников/серий по выбору пользователя ([selectVoiceType]/[selectSource]). Новый выбор
     * отменяет прежнюю загрузку: иначе при быстром переключении поздний ответ прежней озвучки
     * перетирал список текущей (P18.T19).
     */
    private var selectionJob: Job? = null
    private var regionJob: Job? = null

    /**
     * Реактивная загрузка через `ReleaseRepository.observeRelease` (P4.T7, S3) — БД остаётся SSOT,
     * поэтому оптимистичные локальные записи `changeListStatus`/`toggleFavorite` доходят до UI без
     * ручного патчинга стейта. Деградация при отсутствии сети реализована самим
     * `cacheFirstFlow`/`observeRelease` (см. их KDoc): если в кэше уже есть строка, сетевая ошибка
     * фонового обновления не роняет поток — сюда просто продолжает приходить кэшированное
     * значение. Полный `errorMessage` (блокирующий экран) — только если кэша не было вовсе.
     *
     * `cacheFirstFlow` (см. `CacheFirst.kt`, не трогать) — не вечная подписка, а один
     * (max два: кэш + сеть) эмит на вызов, после чего сам поток завершается — поэтому именно
     * здесь, после успешного `collect`, как и раньше, запускаются [loadVoiceTypes]/[loadDetails]:
     * точка «релиз успешно получен» не изменилась, изменился только источник (кэш вместо прямого
     * сетевого вызова). Все шаги независимы и запускаются параллельно (каждый — свой
     * `viewModelScope.launch`), ошибка одного не блокирует остальные.
     */
    fun load(releaseId: Int) {
        val state = _uiState.value
        if (loadedReleaseId == releaseId && state.release != null && state.errorMessage == null) return
        loadedReleaseId = releaseId
        watchedJob?.cancel()
        regionJob?.cancel()

        // userRegion сохраняем из стора при ресете: `region` — горячий StateFlow, повторная
        // подписка (ниже) НЕ переэмитит текущее значение — без этой строки после retry() регион
        // «зависал» в UNKNOWN до следующего реального изменения региона.
        _uiState.value = ReleaseDetailsUiState(isLoading = true, userRegion = geoRegionStore.region.value)
        observeUserRegion()
        viewModelScope.launch { geoRegionStore.refreshIfStale() }
        viewModelScope.launch {
            try {
                releaseRepository.observeRelease(releaseId).collect { cached -> applyCachedRelease(cached) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.value = ReleaseDetailsUiState(errorMessage = e.toLoadError())
                return@launch
            }
            loadVoiceTypes(releaseId)
            loadDetails(releaseId)
            loadStreamingPlatforms(releaseId)
        }
    }

    fun retry() {
        loadedReleaseId?.let { load(it) }
    }

    /**
     * Повтор фонового обновления устаревшего релиза (пометка «данные устарели»): в отличие от
     * [retry] не сбрасывает экран в скелетон и не перезапускает шаги деталей/серий — только
     * заново проходит cache-first поток релиза поверх уже показанных данных.
     */
    @Suppress("TooGenericExceptionCaught") // Та же схема, что в load: ошибку видно пометкой, не падением.
    fun retryStaleRelease() {
        val releaseId = loadedReleaseId ?: return
        viewModelScope.launch {
            try {
                releaseRepository.observeRelease(releaseId).collect { cached -> applyCachedRelease(cached) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(staleError = e.toLoadError()) }
            }
        }
    }

    private fun applyCachedRelease(cached: Cached<Release>) {
        _uiState.update {
            it.copy(
                isLoading = false,
                release = cached.value,
                errorMessage = null,
                staleError = cached.refreshError?.toLoadError(),
                staleSince = cached.fetchedAt.takeIf { cached.refreshError != null },
            )
        }
    }

    /** Повторная попытка только расширенной карточки — не трогает уже отрисованный базовый релиз. */
    fun retryDetails() {
        loadedReleaseId?.let { loadDetails(it) }
    }

    private fun loadDetails(releaseId: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDetailsLoading = true, detailsError = null) }
            try {
                val details = fetchDetailsWithRetry(releaseId)
                _uiState.update { it.copy(details = details, isDetailsLoading = false) }
                // Отдельный независимый запрос (P13.T12) — `ReleaseDetails` не несёт сами
                // комментарии, только commentCount (см. KDoc `ReleaseDetails` в shared/model).
                // Гейтим на commentCount > 0 — иначе даром бьём в сеть за заведомо пустой страницей.
                if (details.commentCount > 0) loadCommentsPreview(releaseId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isDetailsLoading = false, detailsError = e.toLoadError()) }
            }
        }
    }

    /**
     * Расширенная карточка — единственный некэшируемый запрос экрана (база релиза — cache-first
     * из БД, см. KDoc [load]), поэтому одиночный транзиентный сбой сети/сервера раньше сразу
     * превращался в блок «Не удалось загрузить дополнительную информацию» на иначе рабочем
     * экране. Даём транзиентным ошибкам ([Exception.isTransient]) до [DETAILS_MAX_AUTO_RETRIES]
     * автоматических повторов с паузой; кнопка «Повторить» ([retryDetails]) остаётся.
     */
    private suspend fun fetchDetailsWithRetry(releaseId: Int): ReleaseDetails {
        var attempt = 0
        while (true) {
            try {
                return releaseRepository.releaseDetails(releaseId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt >= DETAILS_MAX_AUTO_RETRIES || !e.isTransient()) throw e
                attempt++
                delay(DETAILS_RETRY_DELAY_MS)
            }
        }
    }

    /**
     * Инлайн-превью первых комментариев под ссылкой "N комментариев" (P13.T12,
     * [ReleaseDetailsUiState.commentsPreview]) — отдельный лёгкий запрос (первая страница
     * `CommentRepository.previewComments`, тот же живьём проверенный эндпоинт, что и у полного
     * `ReleaseCommentsScreen`, см. KDoc `ReleaseCommentApi.comments`), не `LazyColumn`-пагинация:
     * превью — не точка входа для листания, только затравка перед переходом на весь список.
     *
     * Ошибка молча проглатывается (см. KDoc [ReleaseDetailsUiState.commentsPreview]) — превью
     * необязательное, `CommentsLinkRow` уже отрисован и рабочий независимо от её результата.
     */
    private fun loadCommentsPreview(releaseId: Int) {
        viewModelScope.launch {
            try {
                val preview = commentRepository.previewComments(releaseId, COMMENTS_PREVIEW_LIMIT)
                _uiState.update { it.copy(commentsPreview = preview) }
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("SwallowedException", "TooGenericExceptionCaught") e: Exception,
            ) {
                // Намеренно проглочено, см. KDoc функции: превью — необязательное украшение,
                // не отдельная точка входа с UI ошибок.
            }
        }
    }

    /**
     * Легальные стриминг-площадки (сверено вживую 2026-09-23, см. KDoc [ReleaseDetailsUiState].
     * [ReleaseDetailsUiState.streamingPlatforms]) — отдельный лёгкий запрос, независимый от
     * [loadDetails]/[loadVoiceTypes]. Ошибка молча проглатывается той же причине, что и у
     * [loadCommentsPreview]: список необязательный, остальной экран уже отрисован и рабочий вне
     * зависимости от её результата.
     */
    private fun loadStreamingPlatforms(releaseId: Int) {
        viewModelScope.launch {
            try {
                val platforms = releaseRepository.streamingPlatforms(releaseId)
                _uiState.update { it.copy(streamingPlatforms = platforms) }
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("SwallowedException", "TooGenericExceptionCaught") e: Exception,
            ) {
                // Намеренно проглочено, см. KDoc функции: необязательный список, не отдельная
                // точка входа с UI ошибок.
            }
        }
    }

    private fun loadVoiceTypes(releaseId: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isEpisodesStepLoading = true, episodesStepError = null) }
            try {
                val types = episodeRepository.voiceTypes(releaseId)
                _uiState.update { it.copy(voiceTypes = types, isEpisodesStepLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isEpisodesStepLoading = false, episodesStepError = e.toLoadError())
                }
            }
        }
    }

    fun selectVoiceType(typeId: Int) {
        val releaseId = loadedReleaseId ?: return
        if (_uiState.value.selectedTypeId == typeId) return
        watchedJob?.cancel()
        selectionJob?.cancel()
        _uiState.update {
            it.copy(
                selectedTypeId = typeId,
                sources = emptyList(),
                selectedSourceId = null,
                episodes = emptyList(),
                isEpisodesStepLoading = true,
                episodesStepError = null,
                watchedOverrides = emptyMap(),
                localToggleOverrides = emptyMap(),
            )
        }
        selectionJob =
            viewModelScope.launch {
                try {
                    val sources = episodeRepository.sources(releaseId, typeId)
                    if (_uiState.value.selectedTypeId != typeId) return@launch
                    _uiState.update { it.copy(sources = sources, isEpisodesStepLoading = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (_uiState.value.selectedTypeId != typeId) return@launch
                    _uiState.update {
                        it.copy(isEpisodesStepLoading = false, episodesStepError = e.toLoadError())
                    }
                }
            }
    }

    fun selectSource(sourceId: Int) {
        val releaseId = loadedReleaseId ?: return
        val typeId = _uiState.value.selectedTypeId ?: return
        if (_uiState.value.selectedSourceId == sourceId) return
        watchedJob?.cancel()
        selectionJob?.cancel()
        _uiState.update {
            it.copy(
                selectedSourceId = sourceId,
                episodes = emptyList(),
                isEpisodesStepLoading = true,
                episodesStepError = null,
                watchedOverrides = emptyMap(),
                localToggleOverrides = emptyMap(),
            )
        }
        // Dubbing memory: оба ID известны — фиксируем пару как последний явный выбор пользователя.
        titleVoicePreferenceStore.save(releaseId, typeId, sourceId)
        selectionJob =
            viewModelScope.launch {
                try {
                    val episodes = episodeRepository.episodes(releaseId, typeId, sourceId)
                    val state = _uiState.value
                    if (state.selectedTypeId != typeId || state.selectedSourceId != sourceId) return@launch
                    _uiState.update { it.copy(episodes = episodes, isEpisodesStepLoading = false) }
                    observeWatchedForSource(releaseId, sourceId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (_uiState.value.selectedSourceId != sourceId) return@launch
                    _uiState.update {
                        it.copy(isEpisodesStepLoading = false, episodesStepError = e.toLoadError())
                    }
                }
            }
    }

    /** Подписка на локальный оверрайд просмотренного текущего источника — см. D4 в KDoc класса. */
    private fun observeWatchedForSource(
        releaseId: Int,
        sourceId: Int,
    ) {
        watchedJob?.cancel()
        watchedJob =
            viewModelScope.launch {
                episodeRepository.observeWatchedPositions(releaseId, sourceId).collect { positions ->
                    _uiState.update { it.copy(watchedOverrides = positions) }
                }
            }
    }

    /**
     * Подписка на сетевой регион пользователя ([GeoRegionStore.region]) — гейтинг лицензионной
     * блокировки (см. KDoc предиката `ReleaseDetailsUiState.isLicensedPlaybackBlocked`). Стартует
     * из персиста сразу (значение уже в стейте ещё до первого collect — см. KDoc [load]), потом
     * применяются результаты фонового `refreshIfStale`. Отменяется при повторном [load].
     */
    private fun observeUserRegion() {
        regionJob =
            viewModelScope.launch {
                geoRegionStore.region.collect { region ->
                    _uiState.update { it.copy(userRegion = region) }
                }
            }
    }

    /**
     * Долгий тап по ячейке `EpisodeGrid` (D4) — переключает watched/unwatched. [episode] уже
     * пришёл смерженным (см. [displayEpisodes]), поэтому `!episode.isWatched` — корректная целевая
     * сторона тоггла без отдельного поиска текущего состояния.
     *
     * Пишет в [ReleaseDetailsUiState.localToggleOverrides] СИНХРОННО, до ухода в
     * `EpisodeRepository` — грид обновляется немедленно, не дожидаясь оптимистичной записи в БД
     * (которая тоже придёт следом через [observeWatchedForSource], но позже одного тика).
     */
    fun toggleWatched(episode: Episode) {
        val releaseId = loadedReleaseId ?: return
        val sourceId = _uiState.value.selectedSourceId ?: return
        val target = !episode.isWatched
        _uiState.update {
            it.copy(localToggleOverrides = it.localToggleOverrides + (episode.position to target))
        }
        viewModelScope.launch {
            if (target) {
                episodeRepository.markWatched(releaseId, sourceId, episode.position)
            } else {
                episodeRepository.markUnwatched(releaseId, sourceId, episode.position)
            }
        }
    }

    /**
     * Кнопка "Смотреть" (P7.T7) — сама проходит цепочку типы → источники → серии, резолвит
     * стартовую позицию — продолжение с `release.lastViewEpisode`, если такая серия есть в
     * списке, иначе первая серия. По пути заполняет тот же стейт выбора серии, что и ручной
     * флоу чипов (voiceTypes/sources/episodes), чтобы после возврата из плеера пользователь видел
     * уже сделанный выбор, а не пустые чипы.
     *
     * Выбор типа озвучки идёт по приоритетам (см. [chooseDefaultVoiceType]): 1) явный выбор в UI
     * (чипы этого экрана), 2) серверный `VoiceType.pinned` (любимая озвучка в профиле Anixart),
     * 3) локальный пин [LocalVoicePinStore] (P16.T6), 4) пара, запомненная
     * [TitleVoicePreferenceStore] при прошлых выборах/просмотрах этого тайтла (dubbing memory;
     * сохранённый sourceId учитывается только в паре с его typeId — источники в Anixart отдельные
     * записи на каждую пару тип/хост, не общий пул id), 5) первый доступный тип/источник.
     * Любимая озвучка намеренно ВЫШЕ dubbing memory: явный пин в тайтле должен выигрывать у
     * просто недавно использованной (решение пользователя 2026-09-24). Разрешённая до играбельной
     * пары пара дополнительно записывается в стор — сам факт "Смотреть" тоже фиксирует выбор.
     *
     * Если у выбранной озвучки ни один источник не дал серий, перебираются остальные озвучки в
     * порядке пикера ([playbackVoiceOrder]/[findFirstPlayable]); итог записывается в стейт и стор.
     *
     * Возвращает `null`, если резолвить нечего (ни одна озвучка не дала серий — тогда
     * [ReleaseDetailsUiState.episodesStepError] = [LoadError.NOTHING_PLAYABLE], не молчаливый
     * no-op), воспроизведение заблокировано ([ReleaseDetailsUiState.isLicensedPlaybackBlocked] — легализованный тайтл,
     * guard нужен и при скрытой кнопке "Смотреть": обход через deep link/внешний вызов не должен
     * запускать плеер) или шаг упал — `ReleaseDetailsScreen` в этом случае просто не переходит в
     * плеер, ошибка попадает в то же поле [ReleaseDetailsUiState.episodesStepError], что и у
     * ручного флоу.
     */
    suspend fun resolvePlayTarget(): PlayTarget? {
        val releaseId = loadedReleaseId
        val release = _uiState.value.release
        // Единый guard (detekt ReturnCount): нет релиза ИЛИ воспроизведение заблокировано
        // (легализованный тайтл, см. KDoc функции) — в обоих случаях плеер не запускаем.
        if (releaseId == null || release == null || _uiState.value.isLicensedPlaybackBlocked) return null

        _uiState.update { it.copy(isResolvingPlay = true) }
        return try {
            // Ни одна озвучка не дала серий — не молчим, а показываем типизированную ошибку.
            resolvePlayTargetChain(releaseId, release).also { target ->
                if (target == null) _uiState.update { it.copy(episodesStepError = LoadError.NOTHING_PLAYABLE) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update { it.copy(episodesStepError = e.toLoadError()) }
            null
        } finally {
            _uiState.update { it.copy(isResolvingPlay = false) }
        }
    }

    /**
     * Цепочка `types -> sources -> episodes` вынесена из [resolvePlayTarget] отдельной функцией
     * (detekt `ReturnCount`) — сама цепочка остаётся серией guard clauses (идиоматичнее вложенных
     * `let`/`when` для линейного разрешения "лучший доступный на каждом шаге" — приоритеты см.
     * в KDoc [resolvePlayTarget]).
     *
     * Источники перебираются до первого с непустым списком серий: опустевшие хосты
     * (`episodesCount == 0` или фактически пустой ответ `episodes`) пропускаются, иначе мёртвый
     * первый источник озвучки молча блокировал старт воспроизведения всего тайтла. Если пуста
     * вся выбранная озвучка — следующая по порядку пикера (см. [findFirstPlayable]).
     */
    @Suppress("ReturnCount")
    private suspend fun resolvePlayTargetChain(
        releaseId: Int,
        release: Release,
    ): PlayTarget? {
        val state = _uiState.value
        val types = state.voiceTypes.ifEmpty { episodeRepository.voiceTypes(releaseId) }
        val saved = titleVoicePreferenceStore.load(releaseId)
        val localPinnedIds = localVoicePinStore.pinnedIds().first()

        val type =
            chooseDefaultVoiceType(
                types = types,
                selectedTypeId = state.selectedTypeId,
                localPinnedIds = localPinnedIds,
                savedTypeId = saved?.typeId,
            ) ?: return null

        // Сохранённый sourceId валиден только в паре со своим typeId: id источников не общий
        // пул между типами (см. KDoc [resolveDeepLinkEpisode]).
        val savedSourceId = saved?.takeIf { it.typeId == type.id }?.sourceId
        val selectedSourceId = state.selectedSourceId?.takeIf { state.selectedTypeId == type.id }
        // Предпочтённая озвучка может оказаться пустой целиком (живая находка 2026-10-02: у
        // релиза 19081 запиненная озвучка с единственным Kodik отдала `episodes: []`, и
        // "Смотреть" молча ничего не делало) — тогда идём по остальным озвучкам в порядке пикера.
        val preferredSourceIds = listOfNotNull(selectedSourceId, savedSourceId)
        val playable =
            findFirstPlayable(
                voiceOrder = playbackVoiceOrder(types, type, localPinnedIds),
                loadSources = { episodeRepository.sources(releaseId, it.id) },
                preferredSourceIds = { if (it.id == type.id) preferredSourceIds else emptyList() },
                loadEpisodes = { voice, candidate -> episodeRepository.episodes(releaseId, voice.id, candidate.id) },
            ) ?: return null
        val source = playable.source
        val episodes = playable.episodes
        val resumePosition = release.lastViewEpisode?.let { last -> episodes.firstOrNull { it.position == last } }
        val position = (resumePosition ?: episodes.first()).position

        watchedJob?.cancel()
        _uiState.update {
            it.copy(
                voiceTypes = types,
                selectedTypeId = playable.type.id,
                sources = playable.sources,
                selectedSourceId = source.id,
                episodes = episodes,
                episodesStepError = null,
                watchedOverrides = emptyMap(),
                localToggleOverrides = emptyMap(),
            )
        }
        // Дошли до играбельной пары — "Смотреть" само по себе фиксирует выбор (dubbing memory).
        titleVoicePreferenceStore.save(releaseId, playable.type.id, source.id)
        observeWatchedForSource(releaseId, source.id)
        return PlayTarget(sourceId = source.id, position = position, host = source.host)
    }

    /**
     * Резолвит deep link на конкретную серию (P10.T7, `AnixDestination.ReleaseDetails.
     * pendingEpisodeSourceId`/`pendingEpisodePosition`) в [PlayTarget] — вызывается
     * `ReleaseDetailsScreen` один раз после успешной загрузки релиза, если маршрут пришёл с этой
     * парой параметров.
     *
     * URL деплинка несёт только `sourceId`/`position` — БЕЗ `typeId` (см. обоснование схемы в
     * `DeepLink.kt`), а `EpisodeRepository.sources`/`episodes` требуют его явно. Поэтому цепочка
     * перебирает `voiceTypes` по очереди и на каждом ищет источник с нужным `id` — источники
     * (`EpisodeSource.id`) в Anixart отдельные записи БД на каждую пару тип-озвучки/хост, а не общий
     * пул id, переиспользуемый между типами, поэтому первое совпадение по `id` уже верное, не
     * просто "первое попавшееся" — более одного успешного попадания по построению не ожидается.
     *
     * Возвращает `null`, если сеть недоступна, серия/источник не существуют (протухшая или битая
     * ссылка) или воспроизведение заблокировано ([ReleaseDetailsUiState.isLicensedPlaybackBlocked]
     * — легализованный тайтл нельзя обойти deep link'ом, defense in depth поверх скрытых кнопок
     * в UI) — экран в этом случае просто остаётся на карточке тайтла, ошибка НЕ выставляется в
     * [ReleaseDetailsUiState.episodesStepError]: неудачный deep link не должен выглядеть как
     * поломка обычного флоу выбора серии.
     */
    suspend fun resolveDeepLinkEpisode(
        sourceId: Int,
        position: Int,
    ): PlayTarget? {
        val releaseId = loadedReleaseId
        // Единый guard (detekt ReturnCount): нет загруженного релиза ИЛИ воспроизведение
        // заблокировано (легализованный тайтл нельзя обойти deep link'ом, см. KDoc функции).
        if (releaseId == null || _uiState.value.isLicensedPlaybackBlocked) return null
        _uiState.update { it.copy(isResolvingPlay = true) }
        return try {
            resolveDeepLinkEpisodeChain(releaseId, sourceId, position)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("SwallowedException", "TooGenericExceptionCaught") e: Exception,
        ) {
            // Намеренно проглочено, см. KDoc функции выше: битый/протухший deep link не должен
            // выглядеть как ошибка обычного флоу выбора серии (episodesStepError не трогаем).
            null
        } finally {
            _uiState.update { it.copy(isResolvingPlay = false) }
        }
    }

    @Suppress("ReturnCount") // серия guard clauses по цепочке типы→источники→серии, см. KDoc выше.
    private suspend fun resolveDeepLinkEpisodeChain(
        releaseId: Int,
        sourceId: Int,
        position: Int,
    ): PlayTarget? {
        val types = _uiState.value.voiceTypes.ifEmpty { episodeRepository.voiceTypes(releaseId) }
        val saved = titleVoicePreferenceStore.load(releaseId)?.takeIf { it.sourceId == sourceId }
        for (type in types.sortedByDescending { it.id == saved?.typeId }) {
            val sources = episodeRepository.sources(releaseId, type.id)
            val source = sources.firstOrNull { it.id == sourceId } ?: continue
            val episodes = episodeRepository.episodes(releaseId, type.id, sourceId)
            val episode = episodes.firstOrNull { it.position == position } ?: return null

            watchedJob?.cancel()
            _uiState.update {
                it.copy(
                    voiceTypes = types,
                    selectedTypeId = type.id,
                    sources = sources,
                    selectedSourceId = source.id,
                    episodes = episodes,
                    watchedOverrides = emptyMap(),
                    localToggleOverrides = emptyMap(),
                )
            }
            observeWatchedForSource(releaseId, source.id)
            // Открытие серии по deep link тоже явный выбор озвучки — фиксируем пару (dubbing memory).
            titleVoicePreferenceStore.save(releaseId, type.id, source.id)
            return PlayTarget(sourceId = source.id, position = episode.position, host = source.host)
        }
        return null
    }

    /**
     * Меняет статус релиза в списке пользователя ([status] `null` — снять статус).
     *
     * `LibraryRepository.addToList`/`removeFromList` (P4.T7) сами пишут новый статус в БД
     * оптимистично, синхронно, до постановки в офлайн-очередь — тут больше не нужен ручной
     * `_uiState`-патчинг с откатом: провал отправки на сервер (сеть/401/перманентная ошибка)
     * теперь забота `SyncQueueWorker` (см. его KDoc про last-write-wins и обработку ошибок), а не
     * этого ViewModel. [refreshRelease] сразу после — перечитывает уже обновлённую строку из кэша
     * (см. KDoc [refreshRelease] про то, почему это одноразовое чтение, а не продолжение
     * подписки [load]).
     */
    fun changeListStatus(status: ListStatus?) {
        val release = _uiState.value.release ?: return
        if (release.myListStatus == status) return

        viewModelScope.launch {
            if (status != null) {
                libraryRepository.addToList(status, release.id)
            } else {
                libraryRepository.removeFromList(release.id)
            }
            refreshRelease(release.id)
        }
    }

    /**
     * Тоггл избранного — та же схема, что и [changeListStatus] (оптимистичная запись в БД
     * репозиторием + перечитывание).
     */
    fun toggleFavorite() {
        val release = _uiState.value.release ?: return

        viewModelScope.launch {
            if (release.isFavorite) {
                libraryRepository.removeFavorite(release.id)
            } else {
                libraryRepository.addFavorite(release.id)
            }
            refreshRelease(release.id)
        }
    }

    /**
     * Одноразовое чтение свежего значения релиза из кэша после мутации `LibraryRepository`.
     *
     * Не переиспользует уже запущенный в [load] `collect`: `cacheFirstFlow` (см. `CacheFirst.kt`)
     * — не вечная подписка на БД, а один (максимум два — кэш, затем сеть) эмит на вызов, после
     * чего сам поток завершается, так что коллектор из [load] к этому моменту уже неактивен.
     * Локальная запись `LibraryRepository.addToList`/... происходит синхронно до возврата из
     * suspend-функции, поэтому здесь `observeRelease(...).first()` гарантированно видит
     * обновлённый JOIN с `listMembership`, не задевая сеть (штамп свежести самого релиза при
     * этом не менялся).
     */
    private suspend fun refreshRelease(releaseId: Int) {
        val cached = releaseRepository.observeRelease(releaseId).first()
        _uiState.update { it.copy(release = cached.value) }
    }
}

private inline fun MutableStateFlow<ReleaseDetailsUiState>.update(block: (ReleaseDetailsUiState) -> ReleaseDetailsUiState) {
    value = block(value)
}

/**
 * Выбор типа озвучки по умолчанию для кнопки "Смотреть" (P7.T7) — чистая функция, вынесена из
 * [ReleaseDetailsViewModel.resolvePlayTargetChain] для табличного юнит-теста (образец —
 * `shouldStartLoad` в `PlayerViewModel`).
 *
 * Приоритеты (первое попадание выигрывает):
 * 1. [selectedTypeId] — явный выбор чипами этого экрана;
 * 2. серверный [VoiceType.pinned] — любимая озвучка в профиле Anixart (используется также для
 *    сортировки чипов в `ReleaseEpisodesSection` и пикера в `PlayerOverlay`);
 * 3. локальный пин [LocalVoicePinStore] ([localPinnedIds], P16.T6 — id озвучек глобальные между
 *    релизами);
 * 4. dubbing memory — [savedTypeId] из `TitleVoicePreferenceStore`;
 * 5. первый в списке.
 *
 * Пины намеренно ВЫШЕ dubbing memory (решение пользователя 2026-09-24): явный выбор любимой
 * озвучки в тайтле должен выигрывать у просто недавно использованной. При равенстве сигналов
 * (несколько pinned) выигрывает порядок серверного списка — тот же, что видит пользователь в чипах.
 *
 * Возвращает `null`, только если [types] пуст.
 */
internal fun chooseDefaultVoiceType(
    types: List<VoiceType>,
    selectedTypeId: Int?,
    localPinnedIds: Set<Int>,
    savedTypeId: Int?,
): VoiceType? =
    types.firstOrNull { it.id == selectedTypeId }
        ?: types.firstOrNull { it.pinned }
        ?: types.firstOrNull { it.id in localPinnedIds }
        ?: types.firstOrNull { it.id == savedTypeId }
        ?: types.firstOrNull()

/**
 * Порядок озвучек в пикерах (`ReleaseEpisodesSection`, `PlayerOverlay`): локально закреплённые
 * ([localPinnedIds], `LocalVoicePinStore`) первыми, затем серверные [VoiceType.pinned], затем
 * остальные; внутри группы — серверный порядок (`sortedWith` стабилен).
 */
internal fun List<VoiceType>.sortedForVoicePicker(localPinnedIds: Set<Int>): List<VoiceType> =
    sortedWith(compareByDescending<VoiceType> { it.id in localPinnedIds }.thenByDescending { it.pinned })

/**
 * Порядок перебора озвучек кнопкой "Смотреть": сначала [preferred] (итог
 * [chooseDefaultVoiceType]), затем остальные в порядке пикера ([sortedForVoicePicker]).
 */
internal fun playbackVoiceOrder(
    types: List<VoiceType>,
    preferred: VoiceType,
    localPinnedIds: Set<Int>,
): List<VoiceType> = (listOf(preferred) + types.sortedForVoicePicker(localPinnedIds)).distinctBy { it.id }

/** Первая играбельная пара озвучка/источник, найденная [findFirstPlayable]. */
internal data class PlayableSelection(
    val type: VoiceType,
    val sources: List<EpisodeSource>,
    val source: EpisodeSource,
    val episodes: List<Episode>,
)

/**
 * Перебирает озвучки [voiceOrder] и их источники до первого непустого списка серий.
 *
 * Внутри озвучки сначала [preferredSourceIds] (явный выбор/dubbing memory), затем остальные
 * источники, опустевшие (`episodesCount == 0`) — в конце: счётчик только подсказка, поэтому
 * они всё равно пробуются. Ошибки загрузчиков пробрасываются как есть.
 *
 * Возвращает `null`, если ни одна озвучка не дала серий.
 */
internal suspend fun findFirstPlayable(
    voiceOrder: List<VoiceType>,
    loadSources: suspend (VoiceType) -> List<EpisodeSource>,
    preferredSourceIds: (VoiceType) -> List<Int>,
    loadEpisodes: suspend (VoiceType, EpisodeSource) -> List<Episode>,
): PlayableSelection? {
    for (type in voiceOrder) {
        val sources = loadSources(type)
        val prioritized = sources.sortedBy { if (it.episodesCount == 0) 1 else 0 }
        val preferred = preferredSourceIds(type).mapNotNull { id -> prioritized.firstOrNull { it.id == id } }
        for (candidate in (preferred + prioritized).distinctBy { it.id }) {
            val episodes = loadEpisodes(type, candidate)
            if (episodes.isNotEmpty()) return PlayableSelection(type, sources, candidate, episodes)
        }
    }
    return null
}

private fun Exception.toLoadError(): LoadError {
    val error = this as? AnixError ?: return LoadError.GENERIC
    return when (error) {
        is AnixError.Network -> LoadError.NO_CONNECTION
        is AnixError.Unauthorized -> LoadError.UNAUTHORIZED
        else -> LoadError.GENERIC
    }
}

/** Транзиентные сбои расширенной карточки (сеть/5xx/неизвестное), при которых автоповтор
 *  осмыслен; `Api`/`Parsing`/`Unauthorized` детерминированы — повтор ничего не изменит. */
private fun Exception.isTransient(): Boolean =
    when (val error = this as? AnixError) {
        null -> true
        is AnixError.Network, is AnixError.Unknown -> true
        is AnixError.Http -> error.statusCode >= HTTP_SERVER_ERROR_FIRST
        else -> false
    }

private const val DETAILS_MAX_AUTO_RETRIES = 2
private const val DETAILS_RETRY_DELAY_MS = 1_500L
private const val HTTP_SERVER_ERROR_FIRST = 500

/** Сколько комментариев показываем инлайн под ссылкой "N комментариев" (P13.T12, макет Claude
 *  Design — секция "comments" в мокапе на Title Detail показывает 2 карточки; 3-й элемент запаса
 *  ради `Paginator.commentsPaginator`, отдающего первую страницу, не обязательно короче лимита). */
private const val COMMENTS_PREVIEW_LIMIT = 3
