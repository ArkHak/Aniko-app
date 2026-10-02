package com.aniko.data.skiptimes

import com.aniko.model.SkipSegment
import com.russhwolf.settings.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * Таймкоды опенинга/эндинга серии для кнопки «Пропустить» (P17.T1).
 *
 * Цепочка: тайтл Anixart → MAL id (поиск Shikimori + строгий [pickMalId]) → AniSkip по MAL id и
 * номеру серии. Результат сопоставления персистится в [Settings] — поиск идёт один раз на тайтл,
 * а не на каждую серию:
 * - найденный MAL id хранится бессрочно (id тайтла не меняется);
 * - «не найдено» хранится [NOT_FOUND_TTL_MILLIS] — у онгоингов Shikimori заводит/правит карточку
 *   позже, через неделю стоит поискать снова;
 * - сбой сети не персистится вовсе — следующая серия попробует ещё раз.
 *
 * Таймкоды серий кэшируются только в памяти на время жизни процесса: повторное открытие той же
 * серии (смена озвучки, «С начала») не ходит в сеть.
 *
 * Fail-open: любой сбой → пустой список, кнопки просто нет; на воспроизведение это не влияет.
 */
class SkipTimesRepository(
    private val api: SkipTimesApi,
    private val settings: Settings,
    private val clock: Clock = Clock.System,
) {
    private val mutex = Mutex()
    private val segmentsCache = mutableMapOf<Pair<Int, Int>, List<SkipSegment>>()

    /**
     * Сегменты серии [episode] тайтла [releaseId]: не больше одного на вид (опенинг/эндинг),
     * по возрастанию начала. [originalTitle] — `title_original` Anixart; без него сопоставлять не с чем.
     */
    suspend fun segments(
        releaseId: Int,
        originalTitle: String?,
        year: Int?,
        episodesTotal: Int?,
        episode: Int,
    ): List<SkipSegment> =
        try {
            val malId = malId(releaseId, originalTitle, year, episodesTotal)
            if (malId == null) emptyList() else episodeSegments(malId, episode)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("SwallowedException", "TooGenericExceptionCaught") e: Exception,
        ) {
            // Fail-open (см. KDoc класса): пропуск — необязательная надстройка над плеером.
            emptyList()
        }

    private suspend fun malId(
        releaseId: Int,
        originalTitle: String?,
        year: Int?,
        episodesTotal: Int?,
    ): Int? {
        val stored = settings.getIntOrNull(malIdKey(releaseId))
        val checkedAt = settings.getLongOrNull(checkedAtKey(releaseId))
        val now = clock.now().toEpochMilliseconds()
        val notFoundIsFresh = stored == NOT_FOUND && checkedAt != null && now - checkedAt < NOT_FOUND_TTL_MILLIS
        return when {
            stored != null && stored > 0 -> stored
            notFoundIsFresh || originalTitle.isNullOrBlank() -> null
            else -> {
                val found = pickMalId(api.searchAnime(originalTitle), originalTitle, year, episodesTotal)
                settings.putInt(malIdKey(releaseId), found ?: NOT_FOUND)
                settings.putLong(checkedAtKey(releaseId), now)
                found
            }
        }
    }

    private suspend fun episodeSegments(
        malId: Int,
        episode: Int,
    ): List<SkipSegment> {
        val key = malId to episode
        mutex.withLock { segmentsCache[key] }?.let { return it }
        val segments =
            api
                .skipTimes(malId, episode)
                .groupBy { it.kind }
                .map { (_, sameKind) -> sameKind.first() }
                .sortedBy { it.startMs }
        mutex.withLock { segmentsCache[key] = segments }
        return segments
    }

    internal companion object {
        const val NOT_FOUND: Int = 0
        const val NOT_FOUND_TTL_MILLIS: Long = 7L * 24 * 60 * 60 * 1000

        fun malIdKey(releaseId: Int): String = "skip.mal_id.$releaseId"

        fun checkedAtKey(releaseId: Int): String = "skip.mal_checked_at.$releaseId"
    }
}
