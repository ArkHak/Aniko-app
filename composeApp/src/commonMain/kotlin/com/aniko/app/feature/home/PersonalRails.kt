package com.aniko.app.feature.home

import com.aniko.model.ListStatus
import com.aniko.model.Release
import com.aniko.model.ReleaseDetails
import kotlin.coroutines.cancellation.CancellationException

/**
 * Почему пользователю показана персональная рельса Главной (P17, волна 2) — экран выбирает по
 * причине локализованный заголовок.
 */
sealed interface PersonalRailReason {
    /** «Потому что вы смотрели «[title]»» — рекомендации к недавно просмотренному тайтлу. */
    data class BecauseYouWatched(
        val title: String,
    ) : PersonalRailReason

    /** «Ещё в жанре «[genre]»» — популярное в самом частом жанре того, что пользователь смотрит. */
    data class FavoriteGenre(
        val genre: String,
    ) : PersonalRailReason
}

/** Персональная рельса: причина + тайтлы (без того, что пользователь уже смотрит). */
data class PersonalRail(
    val reason: PersonalRailReason,
    val items: List<Release>,
)

/**
 * Собирает персональные рельсы Главной из того, что пользователь смотрел ([watching] — личная
 * история просмотра от свежего к старому, см. `HomeViewModel.loadPersonalRails`).
 *
 * 1. **«Потому что вы смотрели»** — `recommended_releases` полной карточки ([detailsOf]) первого
 *    из [MAX_SEEDS] свежих тайтлов, у которого после фильтрации осталось не меньше
 *    [MIN_RAIL_SIZE] рекомендаций. `discover/recommendations` — общая лента без привязки к
 *    тайтлу, а рекомендации карточки — ровно «похожее на X», что и обещает заголовок.
 * 2. **«Ещё в жанре»** — самый частый жанр среди [watching] (при равенстве — тот, что встретился
 *    раньше, то есть у более свежего тайтла), выдача каталога по нему ([genrePicks]).
 *
 * Из обеих рельс убираются тайтлы из [watching], уже начатое/досмотренное/брошенное пользователем
 * ([isFreshForUser], замечено вживую: подборка жанра предлагала досмотренное) и дубликаты между
 * рельсами. «В планах» остаётся — это как раз то, что пользователь хочет посмотреть. Рельса — не основной
 * контент: ошибка сети или слишком короткая выдача просто её не показывают, остальные не страдают.
 */
suspend fun buildPersonalRails(
    watching: List<Release>,
    detailsOf: suspend (Int) -> ReleaseDetails,
    genrePicks: suspend (String) -> List<Release>,
): List<PersonalRail> {
    if (watching.isEmpty()) return emptyList()
    val excluded = watching.mapTo(mutableSetOf()) { it.id }

    val becauseRail =
        watching.take(MAX_SEEDS).firstNotNullOfOrNull { seed ->
            val items =
                orEmptyOnFailure { detailsOf(seed.id).recommendedReleases }
                    .filter { it.id !in excluded && it.isFreshForUser() }
                    .distinctBy { it.id }
            items
                .takeIf { it.size >= MIN_RAIL_SIZE }
                ?.let { PersonalRail(PersonalRailReason.BecauseYouWatched(seed.title), it) }
        }
    becauseRail?.items?.mapTo(excluded) { it.id }

    val genreRail =
        favoriteGenre(watching)?.let { genre ->
            val items =
                orEmptyOnFailure { genrePicks(genre) }
                    .filter { it.id !in excluded && it.isFreshForUser() }
                    .distinctBy { it.id }
            if (items.size >= MIN_RAIL_SIZE) PersonalRail(PersonalRailReason.FavoriteGenre(genre), items) else null
        }
    return listOfNotNull(becauseRail, genreRail)
}

/** Ошибка источника рельсы = пустой результат (рельса не показывается); отмена пробрасывается. */
@Suppress("TooGenericExceptionCaught", "SwallowedException") // см. KDoc: ошибка намеренно гасится
private suspend fun orEmptyOnFailure(block: suspend () -> List<Release>): List<Release> =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

/** Тайтл ещё «новый» для пользователя: не просмотрен и не в списках «Смотрю/Просмотрено/Брошено/Отложено». */
internal fun Release.isFreshForUser(): Boolean = !isViewed && myListStatus in FRESH_STATUSES

/** Самый частый жанр среди [releases]; при равенстве — встретившийся раньше. `null` — жанров нет. */
internal fun favoriteGenre(releases: List<Release>): String? {
    val counts = linkedMapOf<String, Int>()
    releases.forEach { release ->
        release.genres
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .forEach { genre -> counts[genre] = (counts[genre] ?: 0) + 1 }
    }
    return counts.entries.maxByOrNull { it.value }?.key
}

/** Статусы, при которых тайтл ещё можно предлагать: не в списках или «В планах». */
private val FRESH_STATUSES = setOf(null, ListStatus.PLANNED)

/** Сколько свежих тайтлов пробуем как источник «Потому что вы смотрели». */
private const val MAX_SEEDS = 3

/** Короче — рельса выглядит случайной и не показывается. */
internal const val MIN_RAIL_SIZE = 4
