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
import coil3.memory.MemoryCache

/**
 * P17.T4 — «постер перелетает» из карточки в обложку экрана тайтла (shared element).
 *
 * Инфраструктура без жёстких зависимостей от навигации: [LocalSharedTransitionScope] даёт корень
 * (`SharedTransitionLayout` вокруг `NavHost`), [LocalPosterVisibilityScope] — анимационный scope
 * маршрута, внутри которого нарисован постер (на Desktop-ящике деталей scope подменяет
 * `ListDetailHost` — переходом служит выезд ящика). Вне них оба модификатора — no-op (галерея
 * компонентов, превью, тесты).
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

/**
 * id тайтла, чей постер-источник сейчас «улетает» в цель вне NavHost-перехода — Desktop-ящик
 * деталей на Expanded (волна 2 Фазы 17, `ListDetailHost`). Список при открытии ящика не покидает
 * композицию, поэтому на время полётов (открытие и закрытие) источник перепривязывается к
 * [LocalPosterCoveredScope]: bounds-анимация общего элемента ведётся ПРИХОДЯЩЕЙ стороной матча, и
 * на открытии ею была шапка ящика (её переход бежит весь слайд), а на закрытии — сама
 * карточка-источник, чей covered-переход без перепривязки остался бы settled. В покое открытого
 * ящика источник НЕ перепривязан и рисуется на месте карточки — иначе карточка-источник остаётся
 * пустой всё время, пока открыт ящик (settled-матч рисует элемент только в позиции цели).
 */
val LocalPosterCoveredId = compositionLocalOf<Int?> { null }

/**
 * Scope «уходящей» стороны для накрытого постера-источника (см. [LocalPosterCoveredId]):
 * переход с `targetState = PostExit`, пока ящик открыт, и `Visible` при его закрытии. Переход несёт
 * keep-alive анимируемое значение длительностью анимации ящика (см. `ListDetailHost`): без бегущей
 * анимации он «защёлкнулся» бы за один кадр, и обратный перелёт снапился бы мгновенно.
 */
val LocalPosterCoveredScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Последний нажатый постер тайтла: секция-источник, картинка и её ключ в памяти Coil. */
private data class PressedPoster(
    val section: String,
    val url: String?,
    val memoryCacheKey: MemoryCache.Key?,
)

/** `releaseId → последний нажатый постер` (см. KDoc файла). */
private val lastPressed = mutableStateMapOf<Int, PressedPoster>()

/**
 * Постер-источник в карточке списка. [url] запоминается вместе с секцией: экран тайтла ещё до
 * загрузки данных показывает эту же картинку обложкой ([pressedPosterUrl]) — перелёту есть куда
 * «приземлиться» уже в первом кадре, а пользователь сразу видит знакомый арт вместо пустоты.
 * [memoryCacheKey] — ключ уже загруженной картинки постера: обложка-цель рисует её синхронно,
 * пока грузит свою, крупную ([pressedPosterMemoryKey]).
 */
@Composable
fun Modifier.sharedPosterSource(
    releaseId: Int,
    url: String?,
    memoryCacheKey: MemoryCache.Key? = null,
): Modifier {
    val section = LocalPosterSection.current
    val covered = LocalPosterCoveredId.current == releaseId
    val visibilityScope =
        if (covered) LocalPosterCoveredScope.current else LocalPosterVisibilityScope.current
    return pointerInput(releaseId, section, url, memoryCacheKey) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            lastPressed[releaseId] = PressedPoster(section, url, memoryCacheKey)
        }
    }.sharedPoster(key = posterKey(section, releaseId), visibilityScope = visibilityScope)
}

/** Обложка экрана тайтла — цель перелёта. */
@Composable
fun Modifier.sharedPosterTarget(releaseId: Int): Modifier =
    sharedPoster(key = posterKey(lastPressed[releaseId]?.section ?: DEFAULT_SECTION, releaseId))

/** Картинка постера, по которому открыли тайтл [releaseId], или `null` (открыт не касанием). */
fun pressedPosterUrl(releaseId: Int): String? = lastPressed[releaseId]?.url

/**
 * Ключ в памяти Coil картинки постера, по которому открыли тайтл [releaseId], или `null` —
 * `placeholderMemoryCacheKey` обложки-цели, чтобы перелёт не начинался с заглушки загрузки.
 */
fun pressedPosterMemoryKey(releaseId: Int): MemoryCache.Key? = lastPressed[releaseId]?.memoryCacheKey

@Composable
private fun Modifier.sharedPoster(
    key: String,
    visibilityScope: AnimatedVisibilityScope? = LocalPosterVisibilityScope.current,
): Modifier {
    val transitionScope = LocalSharedTransitionScope.current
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
