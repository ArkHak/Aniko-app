package com.aniko.ui.transition

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * P17.T4 — «постер перелетает» из карточки в обложку экрана тайтла (shared element).
 *
 * Инфраструктура без жёстких зависимостей от навигации: [LocalSharedTransitionScope] даёт корень
 * (`SharedTransitionLayout` вокруг `NavHost`), [LocalPosterVisibilityScope] — анимационный scope
 * маршрута, внутри которого нарисован постер. Вне них оба модификатора — no-op (галерея
 * компонентов, превью, тесты, Desktop-шторка без NavHost-перехода).
 *
 * **Ключ = секция + id тайтла.** Один тайтл может одновременно стоять в двух рельсах Главной;
 * одинаковые ключи у двух источников дали бы перелёт не из той карточки. Секцию задаёт
 * [LocalPosterSection] (рельса/секция экрана), а то, из какой секции пользователь открыл тайтл,
 * запоминается по последнему касанию карточки ([sharedPosterSource] слушает нажатие на
 * `Initial`-проходе, не мешая клику). Цель ([sharedPosterTarget]) берёт секцию из этой памяти;
 * если тайтл открыт не касанием (клавиатура, диплинк) — ключа-пары нет и перехода просто не будет.
 */
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** Анимационный scope маршрута (`AnimatedContentScope` destination'а `NavHost`). */
val LocalPosterVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Секция экрана, в которой нарисован постер-источник (см. KDoc файла). */
val LocalPosterSection = compositionLocalOf { DEFAULT_SECTION }

/** Последний нажатый постер тайтла: секция-источник и картинка. */
private data class PressedPoster(
    val section: String,
    val url: String?,
)

/** `releaseId → последний нажатый постер` (см. KDoc файла). */
private val lastPressed = mutableStateMapOf<Int, PressedPoster>()

/**
 * Постер-источник в карточке списка. [url] запоминается вместе с секцией: экран тайтла ещё до
 * загрузки данных показывает эту же картинку обложкой ([pressedPosterUrl]) — перелёту есть куда
 * «приземлиться» уже в первом кадре, а пользователь сразу видит знакомый арт вместо пустоты.
 */
@Composable
fun Modifier.sharedPosterSource(
    releaseId: Int,
    url: String?,
): Modifier {
    val section = LocalPosterSection.current
    return pointerInput(releaseId, section, url) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            lastPressed[releaseId] = PressedPoster(section, url)
        }
    }.sharedPoster(key = posterKey(section, releaseId))
}

/** Обложка экрана тайтла — цель перелёта. */
@Composable
fun Modifier.sharedPosterTarget(releaseId: Int): Modifier =
    sharedPoster(key = posterKey(lastPressed[releaseId]?.section ?: DEFAULT_SECTION, releaseId))

/** Картинка постера, по которому открыли тайтл [releaseId], или `null` (открыт не касанием). */
fun pressedPosterUrl(releaseId: Int): String? = lastPressed[releaseId]?.url

@Composable
private fun Modifier.sharedPoster(key: String): Modifier {
    val transitionScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalPosterVisibilityScope.current
    return if (transitionScope == null || visibilityScope == null) {
        this
    } else {
        with(transitionScope) {
            this@sharedPoster.sharedElement(
                sharedContentState = rememberSharedContentState(key),
                animatedVisibilityScope = visibilityScope,
            )
        }
    }
}

private fun posterKey(
    section: String,
    releaseId: Int,
): String = "poster/$section/$releaseId"

private const val DEFAULT_SECTION = "list"
