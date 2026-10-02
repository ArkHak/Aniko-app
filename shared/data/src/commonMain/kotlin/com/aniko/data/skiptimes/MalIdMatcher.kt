package com.aniko.data.skiptimes

import kotlin.math.abs

/**
 * Выбирает MAL id тайтла Anixart среди кандидатов поиска Shikimori (P17.T1) — или `null`, если
 * уверенного совпадения нет.
 *
 * У Anixart нет MAL id (в `release/{id}` только `title_original`/`year`/`episodes_total`), а AniSkip
 * работает только по нему. Сопоставление намеренно **строгое**: ложное совпадение хуже его
 * отсутствия — кнопка «Пропустить опенинг» с таймкодами чужого тайтла перематывала бы сюжет.
 *
 * 1. Основной путь — совпадение нормализованного названия ([normalizeTitle]) с `name` кандидата
 *    при совпадающем годе. Год ±[YEAR_TOLERANCE] допускается, только если число серий НЕ
 *    противоречит (совпадает или неизвестно с одной из сторон): дата первого показа у Anixart и
 *    Shikimori расходится на границе сезонов, но у Anixart бывает и одно `title_original` на разные
 *    сезоны (проба 2026-10-02: «Mo Dao Zu Shi» — и 2018/15 серий, и 2019/8 серий) — без проверки серий
 *    второй сезон получил бы таймкоды первого. Среди нескольких подходящих — ближайший по году,
 *    затем совпадающий по числу серий.
 * 2. Запасной путь — когда название в Anixart записано иначе (английское вместо ромадзи):
 *    ровно один кандидат с ТОЧНЫМ годом и ТОЧНЫМ известным числом серий.
 */
fun pickMalId(
    candidates: List<ShikimoriAnimeDto>,
    originalTitle: String,
    year: Int?,
    episodesTotal: Int?,
): Int? {
    val target = normalizeTitle(originalTitle)
    val byTitle =
        if (target.isEmpty()) {
            emptyList()
        } else {
            candidates.filter { candidate ->
                candidate.name?.let(::normalizeTitle) == target && candidate.yearFits(year, episodesTotal)
            }
        }
    return if (byTitle.isNotEmpty()) {
        byTitle
            .minWith(
                compareBy<ShikimoriAnimeDto> { it.yearDistance(year) }
                    .thenBy { if (it.episodesMatch(episodesTotal)) 0 else 1 },
            ).id
    } else {
        uniqueByYearAndEpisodes(candidates, year, episodesTotal)
    }
}

/** Запасной путь [pickMalId]: единственный кандидат с точным годом и точным известным числом серий. */
private fun uniqueByYearAndEpisodes(
    candidates: List<ShikimoriAnimeDto>,
    year: Int?,
    episodesTotal: Int?,
): Int? =
    if (year == null || episodesTotal == null || episodesTotal <= 0) {
        null
    } else {
        candidates.singleOrNull { it.airedYear() == year && it.episodes == episodesTotal }?.id
    }

/**
 * Нормализация названия для сравнения: нижний регистр, «½» → «1/2» (Shikimori пишет «Ranma ½»,
 * Anixart — «Ranma 1/2»), затем выброс всего, кроме букв и цифр (пунктуация, пробелы, двоеточия
 * и кавычки у источников расходятся).
 */
internal fun normalizeTitle(title: String): String =
    title
        .lowercase()
        .replace("½", "1/2")
        .filter { it.isLetterOrDigit() }

private fun ShikimoriAnimeDto.airedYear(): Int? = airedOn?.take(YEAR_LENGTH)?.toIntOrNull()

/** Расстояние по году; неизвестный год с любой стороны не штрафуется (0). */
private fun ShikimoriAnimeDto.yearDistance(year: Int?): Int {
    val aired = airedYear() ?: return 0
    return if (year == null) 0 else abs(aired - year)
}

/** Год точный — или ±[YEAR_TOLERANCE] без противоречия по числу серий (см. KDoc [pickMalId]). */
private fun ShikimoriAnimeDto.yearFits(
    year: Int?,
    episodesTotal: Int?,
): Boolean =
    when (yearDistance(year)) {
        0 -> true
        in 1..YEAR_TOLERANCE -> !episodesConflict(episodesTotal)
        else -> false
    }

/** Число серий известно с обеих сторон и различается. */
private fun ShikimoriAnimeDto.episodesConflict(episodesTotal: Int?): Boolean {
    val theirs = episodes ?: 0
    val ours = episodesTotal ?: 0
    return theirs > 0 && ours > 0 && theirs != ours
}

private fun ShikimoriAnimeDto.episodesMatch(episodesTotal: Int?): Boolean =
    episodesTotal != null && episodesTotal > 0 && episodes == episodesTotal

private const val YEAR_TOLERANCE = 1
private const val YEAR_LENGTH = 4
