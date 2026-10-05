package com.aniko.app.feature.release

import com.aniko.model.Episode
import com.aniko.model.EpisodeSource
import com.aniko.model.Release
import com.aniko.model.ReleaseComment
import com.aniko.model.ReleaseDetails
import com.aniko.model.ReleaseStreamingPlatform
import com.aniko.model.UserRegion
import com.aniko.model.VideoHost
import com.aniko.model.VoiceType
import kotlin.time.Instant

/**
 * UI-состояние Title Detail (P7.T7-T13, Трек C плана).
 *
 * [release] — базовая карточка, читается cache-first через `ReleaseRepository.observeRelease`
 * (см. `ReleaseDetailsViewModel.load`) — доступна даже офлайн, если была закэширована раньше
 * (просмотр каталога/истории/избранного/предыдущего открытия этого же тайтла). [details] —
 * расширенная карточка (метаданные/скриншоты/похожее/счётчик комментариев, P7.T7/T8/T11) —
 * сетевая one-shot модель [ReleaseDetails], НЕ кэшируется (см. её KDoc в `shared/model`),
 * грузится отдельным запросом и падает независимо от [release]: [detailsError] НЕ блокирует
 * экран, если [release] уже есть что показать (D1 задания трека C) — секции, которые целиком
 * зависят от [details] (метаданные/скриншоты/похожее/рекомендуем), просто остаются пустыми.
 *
 * [commentsPreview] — первые 2-3 комментария для инлайн-превью под ссылкой "N комментариев"
 * (P13.T12). Как и [details], грузится отдельным запросом (`CommentRepository.previewComments`,
 * та же живьём проверенная `GET release/comment/all/{id}/0`, что и у [ReleaseComment] на полном
 * экране комментариев) и падает молча: ошибка загрузки превью НЕ выставляет отдельное поле
 * ошибки и не блокирует остальной экран — see `ReleaseDetailsViewModel.loadCommentsPreview`,
 * превью — необязательное украшение ссылки на комментарии, а не отдельная точка входа с UI ошибок
 * (та уже есть — `ReleaseCommentsScreen`).
 *
 * [streamingPlatforms] — легальные стриминг-площадки релиза (`ReleaseRepository.
 * streamingPlatforms`, сверено вживую 2026-09-23, см. KDoc `ReleaseStreamingPlatformDto` в
 * `shared/data`), не завязано на гео. Тот же принцип, что и у [commentsPreview]: отдельный
 * независимый запрос, падает молча (`ReleaseDetailsViewModel.loadStreamingPlatforms`) — пустой
 * список ЛИБО означает «у релиза нет легальных площадок» (обычный случай, `content: []` в живых
 * сэмплах), ЛИБО «запрос ещё не завершился/упал» — экран в обоих случаях просто не рисует секцию
 * (`ReleaseStreamingPlatformsSection`), без отдельного состояния ошибки/загрузки: см. задание про
 * "падает молча, не блокирует экран" — список из необязательных площадок не самостоятельная точка
 * входа с UI ошибок, как и превью комментариев.
 */
data class ReleaseDetailsUiState(
    val isLoading: Boolean = false,
    val release: Release? = null,
    val errorMessage: LoadError? = null,
    val details: ReleaseDetails? = null,
    val isDetailsLoading: Boolean = false,
    val detailsError: LoadError? = null,
    val commentsPreview: List<ReleaseComment> = emptyList(),
    val streamingPlatforms: List<ReleaseStreamingPlatform> = emptyList(),
    // Сетевой регион пользователя (geo-IP по egress-IP — VPN меняет результат естественно), см.
    // KDoc `UserRegion` в shared/model. Гейтинг лицензионной блокировки: блок применяется
    // ТОЛЬКО при RUSSIA; UNKNOWN (ещё не проверяли/сбой) — доступ открыт (fail-open, решение
    // пользователя 2026-09-26). Источник — `GeoRegionStore.region` (персист + TTL 24 ч,
    // обновляется `ReleaseDetailsViewModel`), поэтому при сбое geo-запросов UI продолжает
    // работать по последнему известному значению, а не дергает сеть на каждую рекомпозицию.
    val userRegion: UserRegion = UserRegion.UNKNOWN,
    // Флоу выбора серии: типы озвучки → источники → серии (см. `docs/api/ENDPOINTS.md`).
    val voiceTypes: List<VoiceType> = emptyList(),
    val selectedTypeId: Int? = null,
    val sources: List<EpisodeSource> = emptyList(),
    val selectedSourceId: Int? = null,
    val episodes: List<Episode> = emptyList(),
    val isEpisodesStepLoading: Boolean = false,
    val episodesStepError: LoadError? = null,
    // --- D4: мерж watched/unwatched для EpisodeGrid текущего selectedSourceId ---
    // Весь известный локальный статус источника (EpisodeRepository.observeWatchedPositions) —
    // позиция → is_watched, исторический оверрайд поверх Episode.isWatched с сервера. Несёт ОБЕ
    // стороны явного локального статуса (и watched=true, и явный unwatched=false), не только
    // положительную — см. KDoc [mergeWatchedOverrides].
    val watchedOverrides: Map<Int, Boolean> = emptyMap(),
    // Явные тогглы, сделанные ПРЯМО НА ЭТОМ ЭКРАНЕ за время текущей сессии (долгий тап по ячейке
    // EpisodeGrid, см. ReleaseDetailsViewModel.toggleWatched) — единственный способ в рамках
    // публичного API трека C корректно выразить обе стороны D4 ("локальный watched=true бьёт
    // серверный false" И "локальный unwatched=false бьёт серверный true"), а не только первую.
    // Сбрасывается при смене selectedSourceId — оверрайды осмысленны только в разрезе источника.
    val localToggleOverrides: Map<Int, Boolean> = emptyMap(),
    // Кнопка "Смотреть" (P7.T7) идёт по цепочке types -> sources -> episodes сама — отдельный
    // индикатор, чтобы не путать с isEpisodesStepLoading (ручной выбор чипов пользователем).
    val isResolvingPlay: Boolean = false,
    /** Показан устаревший кэш релиза, а обновить его не удалось — причина для пометки на экране. */
    val staleError: LoadError? = null,
    /** Когда показанный релиз попал в кэш (возраст в пометке); `null` — неизвестно. */
    val staleSince: Instant? = null,
)

/**
 * Причина ошибки загрузки релиза/деталей/серий, без готового текста — текст живёт в `Strings`
 * (Фаза 2 плана, P2.T9: ViewModel не знает про `LocalStrings`/Compose). Одно и то же значение
 * [GENERIC] размечает ошибки нескольких независимых шагов загрузки — какой именно текст
 * показать, решает `ReleaseDetailsScreen` по тому, в какое поле стейта попала ошибка.
 */
enum class LoadError {
    NO_CONNECTION,
    UNAUTHORIZED,
    GENERIC,

    /** "Смотреть": ни у одной озвучки/источника нет серий — проигрывать нечего. */
    NOTHING_PLAYABLE,
}

/** Итог резолвинга кнопки "Смотреть" (P7.T7) — параметры для перехода в плеер. */
data class PlayTarget(
    val sourceId: Int,
    val position: Int,
    val host: VideoHost,
)

/**
 * Мержит серверный `Episode.isWatched` с локальными оверрайдами для отрисовки в `EpisodeGrid`
 * (D4 задания трека C).
 *
 * Порядок приоритета на позицию:
 * 1. [ReleaseDetailsUiState.localToggleOverrides] — явный тоггл пользователя в этой сессии этого
 *    экрана, выигрывает всегда (обе стороны: и watched=true, и unwatched=false).
 * 2. [ReleaseDetailsUiState.watchedOverrides] — весь известный локальный статус из
 *    `EpisodeProgressStore` (позиция → is_watched), обе стороны: и локальный watched=true бьёт
 *    серверный false, и локальный явный unwatched=false бьёт серверный true — в том числе для
 *    отметок, снятых/поставленных ДО открытия этого экрана (история, не только текущая сессия).
 * 3. `episode.isWatched` с сервера — дефолт, если позиция вообще не встречалась локально.
 */
fun List<Episode>.mergeWatchedOverrides(
    watchedOverrides: Map<Int, Boolean>,
    localToggleOverrides: Map<Int, Boolean>,
): List<Episode> {
    if (watchedOverrides.isEmpty() && localToggleOverrides.isEmpty()) return this
    return map { episode ->
        val merged =
            localToggleOverrides[episode.position]
                ?: watchedOverrides[episode.position]
                ?: episode.isWatched
        if (merged == episode.isWatched) episode else episode.copy(isWatched = merged)
    }
}

/** Готовый мердж-список для отрисовки — см. [mergeWatchedOverrides]. */
val ReleaseDetailsUiState.displayEpisodes: List<Episode>
    get() = episodes.mergeWatchedOverrides(watchedOverrides, localToggleOverrides)

/**
 * «Верхняя любимая озвучка» тайтла — то, что шерится в deep link как `?voice={typeId}`
 * (предвыбор в карточке у получателя, без автозапуска плеера).
 *
 * Порядок выбора совпадает с порядком чипов на экране ([ReleaseEpisodesSection]
 * `VoiceTypeSelector`): сначала первый локально закреплённый тип ([localPinnedIds],
 * `LocalVoicePinStore`), затем первый серверный `VoiceType.pinned` — при нескольких кандидатах
 * в одной группе выигрывает порядок [types] (порядок серверного списка), потому что это именно
 * «верхняя» по показу озвучка, а не приоритет выбора для кнопки «Смотреть»
 * (`chooseDefaultVoiceType` в `ReleaseDetailsViewModel` — там серверный pinned выше локального,
 * решение пользователя 2026-09-24; здесь намеренно другой порядок, привязанный к UI-чипам).
 *
 * `null` — любимых нет (пустой список/ни одного пина): шерится обычная ссылка без `?voice`.
 * Намеренно чистая функция без Compose/сторов: вызывается из шеринг-хендлера, где данные для
 * лямбды собираются в момент тапа (см. `rememberShareReleaseHandler`).
 */
internal fun topFavoriteVoiceType(
    types: List<VoiceType>,
    localPinnedIds: Set<Int>,
): VoiceType? = types.firstOrNull { it.id in localPinnedIds } ?: types.firstOrNull { it.pinned }

/**
 * Тайтл легализован на территории пользователя — воспроизведение неофициальных источников
 * (озвучки/серии через встроенный плеер) блокируется, как в официальном приложении Anixart:
 * вместо флоу выбора источника остаются только баннер [ReleaseDetails.note] и список легальных
 * площадок [streamingPlatforms].
 *
 * Три независимых серверных сигнала легализации (достаточно любого):
 * 1. [ReleaseDetails.isThirdPartyPlatformsDisabled] — явный флаг сервера (в живых ответах на
 *    2026-09-23 пока не приходил вовсе, см. KDoc `ReleaseDto`, но это контрактный способ).
 * 2. [ReleaseDetails.note] — сообщение вида «Данный материал лицензирован на территории вашей
 *    страны.» приходит именно у легализованных релизов (сверено вживую 2026-09-23).
 * 3. непустой [streamingPlatforms] — сервер отдал легальные площадки для этого релиза.
 *
 * Все три сигнала гейтятся регионом: блокировка применяется ТОЛЬКО при
 * [ReleaseDetailsUiState.userRegion] == [UserRegion.RUSSIA] — регион определяется по СЕТИ
 * (geo-IP по egress-IP, VPN меняет результат естественно, см. KDoc `UserRegion`). Сервер шлёт
 * `note`/площадки по своему решению и не знает реальный регион клиента, а требование
 * правообладателя действует только на территории РФ — пользователь за VPN вне РФ должен смотреть
 * обычный флоу (решение пользователя 2026-09-26).
 *
 * Предикат намеренно fail-open в обе стороны неизвестности (решение пользователя 2026-09-26):
 * - ни один серверный сигнал не подтверждён — обычный флоу выбора источника продолжает работать
 *   (fail-closed прятал бы кнопку «Смотреть» у всех релизов при простом сбое сети);
 * - регион [UserRegion.UNKNOWN] (geo-запросы ещё идут или упали) — доступ ОТКРЫТ: закрывать его
 *   «на всякий случай» нельзя, т.к. это наказало бы пользователя за сбой сети/сервиса.
 */
val ReleaseDetailsUiState.isLicensedPlaybackBlocked: Boolean
    get() =
        (
            details?.isThirdPartyPlatformsDisabled == true ||
                !details?.note.isNullOrBlank() ||
                streamingPlatforms.isNotEmpty()
        ) &&
            userRegion == UserRegion.RUSSIA
