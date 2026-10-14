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
 * - найденный MAL id перепроверяется раз в [FOUND_TTL_MILLIS]: id тайтла не меняется, но
 *   сопоставление могло ошибиться, а ошибка, записанная навсегда, сама не лечится;
 * - «не найдено» хранится [NOT_FOUND_TTL_MILLIS] — у онгоингов Shikimori заводит/правит карточку
 *   позже, через неделю стоит поискать снова;
 * - любая запись, сделанная другой версией сопоставления ([MATCHER_VERSION], в том числе записи
 *   старых сборок без версии), перепроверяется сразу — правка [pickMalId] доходит до уже
 *   закэшированных тайтлов;
 * - сбой сети не персистится вовсе — следующая серия попробует ещё раз; при перепроверке
 *   найденного id сбой сети оставляет прежний id в работе.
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
        val sameMatcher = settings.getIntOrNull(matcherVersionKey(releaseId)) == MATCHER_VERSION
        val now = clock.now().toEpochMilliseconds()
        val ttl = if (stored == NOT_FOUND) NOT_FOUND_TTL_MILLIS else FOUND_TTL_MILLIS
        val isFresh = stored != null && sameMatcher && checkedAt != null && now - checkedAt < ttl
        val storedId = stored?.takeIf { it > 0 }
        return when {
            isFresh -> storedId
            originalTitle.isNullOrBlank() -> storedId
            // Запасной id при сбое сети — только своей версии сопоставления: запись другой версии
            // как раз и может быть ошибкой, ради исправления которой идёт перепроверка.
            else -> {
                val fallback = storedId?.takeIf { sameMatcher }
                lookUpMalId(releaseId, originalTitle, year, episodesTotal, now, fallback)
            }
        }
    }

    /**
     * Поиск и запись результата. Сбой сети при перепроверке уже найденного id не обнуляет его:
     * отдаётся [fallback] без записи (следующая серия перепроверит снова).
     */
    @Suppress("LongParameterList")
    private suspend fun lookUpMalId(
        releaseId: Int,
        originalTitle: String,
        year: Int?,
        episodesTotal: Int?,
        now: Long,
        fallback: Int?,
    ): Int? {
        val candidates =
            try {
                api.searchAnime(originalTitle)
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                if (fallback != null) return fallback else throw e
            }
        val found = pickMalId(candidates, originalTitle, year, episodesTotal)
        settings.putInt(malIdKey(releaseId), found ?: NOT_FOUND)
        settings.putLong(checkedAtKey(releaseId), now)
        settings.putInt(matcherVersionKey(releaseId), MATCHER_VERSION)
        return found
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
        const val FOUND_TTL_MILLIS: Long = 30L * 24 * 60 * 60 * 1000

        /**
         * Версия правил [pickMalId]. Поднимать при любой правке сопоставления: записи с другой
         * версией перепроверятся при следующем открытии серии. 1 — записи без версии (до 2026-10-14).
         */
        const val MATCHER_VERSION: Int = 2

        fun malIdKey(releaseId: Int): String = "skip.mal_id.$releaseId"

        fun checkedAtKey(releaseId: Int): String = "skip.mal_checked_at.$releaseId"

        fun matcherVersionKey(releaseId: Int): String = "skip.mal_matcher.$releaseId"
    }
}
