package com.aniko.player

import kotlin.math.abs
import kotlin.time.TimeSource

/*
 * Чистая логика «предпочтительного качества видео по умолчанию» (настройка «Воспроизведение»).
 *
 * Живёт в `:shared:player` (а не в `composeApp`), потому что нужна сразу двум сторонам: Desktop-
 * контроллер (VLCJ) выбирает поток ДО первого кадра, а Android/iOS-мосты применяют её к меню хоста
 * ([PreferredQualityApplier]); и только здесь есть `commonTest`.
 */

// MagicNumber: это и есть доменные константы (высоты кадра стриминговых качеств) — выносить
// `1080`/`720`/… в именованные константы ради самого выноса только размножило бы шум.

/**
 * Высоты кадра (px), которые пользователь может выбрать «качеством по умолчанию» в настройках
 * (помимо «Авто» — там ничего не переопределяется). Это ровно тот набор, который знают резолверы
 * источников: `KodikDirectLinkResolver`/`AniLibriaDirectLinkResolver` ранжируют кандидатов по
 * `1080 → 720 → 480 → 360`, а хостовое меню Kodik (`.fp-quality`) отдаёт `360p/480p/720p`
 * (иногда `1080p`). Порядок — от лучшего к худшему, это же порядок чипов в настройках.
 */
@Suppress("MagicNumber")
val PREFERRED_QUALITY_HEIGHTS: List<Int> = listOf(1080, 720, 480, 360)

private val QUALITY_LABEL_REGEX = Regex("""^\s*(\d{3,4})\s*[pP]?\s*$""")

/**
 * Высота кадра из подписи качества: `"720p"`/`"720P"`/`"720"` → `720`; всё нераспознаваемое
 * (`"auto"`, `"HD"`, пустая строка) → `null`.
 */
fun qualityHeightOf(label: String): Int? =
    QUALITY_LABEL_REGEX
        .find(label)
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()

/**
 * Подбирает из [available] подпись качества под предпочтение [preferredHeight]:
 * 1. точное совпадение либо ближайшее НИЖНЕЕ (не превышаем выбор пользователя — экономия трафика
 *    и декодера важнее, чем «чуть чётче»);
 * 2. если нижних нет — ближайшее ВЕРХНЕЕ (лучше проиграть хоть как-то, чем отказаться).
 *
 * `null` — когда переопределять нечего: [preferredHeight] == `null` («Авто» — поведение хоста по
 * умолчанию), либо ни одна подпись из [available] не распознаётся ([qualityHeightOf]).
 * Возвращается подпись в том виде, как её отдал источник (`"720p"`), не нормализованная — по ней
 * дальше ищут URL/пункт меню.
 */
fun pickQualityForPreference(
    preferredHeight: Int?,
    available: Collection<String>,
): String? {
    if (preferredHeight == null) return null
    val parsed = available.mapNotNull { label -> qualityHeightOf(label)?.let { height -> label to height } }
    val chosen =
        parsed.filter { (_, height) -> height <= preferredHeight }.maxByOrNull { (_, height) -> height }
            ?: parsed.minByOrNull { (_, height) -> height }
    return chosen?.first
}

/**
 * Подпись качества, которое `<video>` РЕАЛЬНО играет сейчас: [EmbedVideoState.videoHeightPx],
 * сопоставленная с ближайшим пунктом меню хоста ([EmbedVideoState.availableQualities]); пока меню
 * неизвестно — с ближайшей стандартной высотой ([PREFERRED_QUALITY_HEIGHTS]). `null` — кадра ещё нет.
 *
 * Ближайшее, а не точное совпадение: номинальная высота считается по ширине кадра (широкоформатный
 * 720p — 1280×544 → 720), но у разных релизов встречаются и нестандартные 1280×700, 848×478.
 */
fun EmbedVideoState.measuredQualityLabel(): String? {
    val height = videoHeightPx ?: return null
    val menu = availableQualities.mapNotNull { label -> qualityHeightOf(label)?.let { label to it } }
    val candidates = menu.ifEmpty { PREFERRED_QUALITY_HEIGHTS.map { "${it}p" to it } }
    return candidates.minWithOrNull(compareBy({ (_, h) -> abs(h - height) }, { (_, h) -> h }))?.first
}

/**
 * Применение предпочтения к хостовому меню качества (Android/iOS, где качеством рулит страница
 * embed-плеера, а не мы): один раз на источник, с проверкой результата по реальному кадру.
 *
 * Когда: видео найдено, меню качеств непустое, метаданные пришли и НЕ идёт реклама хоста. Живой баг
 * 2026-10-06 (iOS): клик по пункту меню, сделанный во время прероллa Kodik или до готовности потока,
 * менял только подпись меню («720p» на табе), а после рекламы хост пересобирал источник в своём
 * качестве по умолчанию — картинка оставалась ниже выбранной, пользователь переключал руками.
 *
 * Проверка — только по реальному кадру ([measuredQualityLabel]), не по подписи меню хоста: та
 * показывает «720p» и тогда, когда кадр 640×360. Пока кадра нет — решение откладывается. Через
 * [VERIFY_DELAY_MS] после клика качество кадра сверяется с целью; не совпало — клик повторяется,
 * всего не больше [MAX_ATTEMPTS] раз, дальше честно сдаёмся (экран покажет реальное качество).
 *
 * Ручной выбор пользователя ([onManualSelection]) снимает автоприменение до конца серии: настройка не
 * перебивает выбор в плеере. Смена настройки посреди серии текущий поток тоже не трогает.
 *
 * Не потокобезопасен — вызывается только из колбэка моста (главный поток платформы).
 *
 * @param nowMs монотонные часы в мс (подменяются в тестах).
 */
internal class PreferredQualityApplier(
    private val nowMs: () -> Long = monotonicNowMs(),
) {
    private var preferredHeight: Int? = null
    private var done = false
    private var target: String? = null
    private var attempts = 0
    private var lastAttemptAtMs = 0L

    /** Задаёт предпочтение; не сбрасывает прогресс (смена настройки посреди серии не должна перебивать её). */
    fun setPreferred(heightPx: Int?) {
        preferredHeight = heightPx
    }

    /** Новый источник (серия/озвучка) — предпочтение снова нужно применить. */
    fun reset() {
        done = false
        target = null
        attempts = 0
        lastAttemptAtMs = 0L
    }

    /** Пользователь сам выбрал качество в плеере — до конца серии настройку не применяем. */
    fun onManualSelection() {
        done = true
    }

    /**
     * По очередному [state] моста возвращает подпись качества, на которое надо (пере)ключить меню
     * хоста, либо `null` — ничего делать не нужно (не готовы / «Авто» / уже применено и подтверждено).
     */
    fun onState(state: EmbedVideoState): String? {
        val height = preferredHeight
        if (height == null || !isReady(state)) return null
        val goal = target ?: pickQualityForPreference(height, state.availableQualities)
        target = goal
        // Только реальный кадр: подпись меню хоста врёт (живой лог iOS 2026-10-06: меню «720p»,
        // кадр 640×360). Пока кадра нет — ждём, ничего не решая.
        val actual = state.measuredQualityLabel()
        return if (goal == null || actual == null) {
            // Ни одна подпись меню не распознана — переключать не на что, больше не переспрашиваем.
            done = goal == null
            null
        } else {
            decide(goal, actual)
        }
    }

    private fun isReady(state: EmbedVideoState): Boolean =
        !done &&
            state.isVideoFound &&
            !state.isAdPlaying &&
            state.durationMs != null &&
            state.availableQualities.isNotEmpty()

    private fun decide(
        goal: String,
        actual: String,
    ): String? {
        val waitingForSwitch = attempts > 0 && nowMs() - lastAttemptAtMs < VERIFY_DELAY_MS
        return when {
            waitingForSwitch -> null
            actual.equals(goal, ignoreCase = true) || attempts >= MAX_ATTEMPTS -> {
                done = true
                null
            }
            else -> {
                attempts++
                lastAttemptAtMs = nowMs()
                goal
            }
        }
    }

    private companion object {
        /** Сколько ждать перезапуска потока хостом, прежде чем сверить реальное качество с целью. */
        const val VERIFY_DELAY_MS = 5_000L

        /** Сколько раз кликать по пункту меню, если качество так и не встало. */
        const val MAX_ATTEMPTS = 3
    }
}

private fun monotonicNowMs(): () -> Long {
    val start = TimeSource.Monotonic.markNow()
    return { start.elapsedNow().inWholeMilliseconds }
}
