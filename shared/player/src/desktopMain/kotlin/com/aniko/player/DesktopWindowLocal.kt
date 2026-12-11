package com.aniko.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.toSize
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent

/**
 * `java.awt.Window` хоста текущей композиции (Step 2/3, `feature/desktop-video-player`).
 *
 * Нужен ровно для одной вещи — [trackScreenBounds]: `LayoutCoordinates.positionOnScreen()`
 * (публичный API `androidx.compose.ui.layout`) даёт абсолютные экранные координаты узла в
 * МОМЕНТ вызова, но не сообщает, когда их надо пересчитать заново из-за того, что пользователь
 * подвинул/зарезайзил САМО окно — `onGloballyPositioned` реагирует только на изменения layout
 * внутри дерева композиции, не на перемещение хост-окна на экране (внутренний layout при этом
 * не меняется вовсе). Официальный `androidx.compose.ui.window.LocalWindow` решал бы это же, но
 * объявлен `internal` в модуле `compose-ui` — недоступен отсюда; этот файл — наш паблик-аналог,
 * заводимый явно в `Main.kt` (`CompositionLocalProvider(LocalDesktopWindow provides window)`
 * внутри `Window { ... }`, где `window: ComposeWindow` даёт `FrameWindowScope`).
 *
 * `null` по умолчанию — композиции без явного провайдера (тесты, превью) получают выключенный
 * трекинг, а не краш.
 */
val LocalDesktopWindow = compositionLocalOf<Window?> { null }

/**
 * Абсолютные экранные баунды узла, на который навешен модификатор — переиспользуется и видео-окном
 * VLCJ ([EmbedPlayerView] desktop), и оверлей-окном `composeApp` (`PlayerOverlayHost` desktop actual):
 * оба вторых top-level `Window` обязаны отслеживать положение того же самого места в главном окне
 * (см. KDoc обоих мест использования).
 *
 * Пересчитывается по ДВУМ независимым триггерам — этим двум место в проекте и понадобилось, а не
 * одному только `onGloballyPositioned`, которого хватает Android/iOS, но не Desktop с отдельным
 * top-level окном (см. KDoc [LocalDesktopWindow]):
 * - `onGloballyPositioned` — смена размера/позиции УЗЛА внутри дерева композиции (анимация
 *   `videoHeight` compact↔fullscreen, P13);
 * - `ComponentListener` на [LocalDesktopWindow] — пользователь подвинул/зарезайзил само окно
 *   приложения, при этом внутренний layout не поменялся вовсе.
 *
 * `onBoundsChanged(null)`, если хост-окно ещё не известно ([LocalDesktopWindow] `null`) или узел
 * уже вышел из композиции ([LayoutCoordinates.isAttached] `false`) — оба места, потребляющие
 * бaунды, обязаны в этом случае прятать свои top-level окна, а не показывать их с устаревшими
 * координатами.
 */
@Composable
fun Modifier.trackScreenBounds(onBoundsChanged: (Rect?) -> Unit): Modifier {
    val hostWindow = LocalDesktopWindow.current
    val tracker = remember(hostWindow) { BoundsTracker() }
    val latestOnBoundsChanged by rememberUpdatedState(onBoundsChanged)

    DisposableEffect(hostWindow) {
        val window = hostWindow
        if (window == null) {
            latestOnBoundsChanged(null)
            onDispose {
                tracker.coordinates = null
                latestOnBoundsChanged(null)
            }
        } else {
            val listener =
                object : ComponentAdapter() {
                    override fun componentMoved(e: ComponentEvent) = tracker.publish(latestOnBoundsChanged)

                    override fun componentResized(e: ComponentEvent) = tracker.publish(latestOnBoundsChanged)
                }
            window.addComponentListener(listener)
            onDispose {
                window.removeComponentListener(listener)
                tracker.coordinates = null
                latestOnBoundsChanged(null)
            }
        }
    }

    return onGloballyPositioned { coordinates ->
        if (hostWindow == null) {
            latestOnBoundsChanged(null)
        } else {
            tracker.coordinates = coordinates
            tracker.publish(latestOnBoundsChanged)
        }
    }
}

/** Хранит последние известные [LayoutCoordinates] между вызовами `onGloballyPositioned` и
 *  `ComponentListener` — см. KDoc [trackScreenBounds]. Обычный `remember`, не `mutableStateOf`:
 *  публикация идёт императивным колбэком, а не через рекомпозицию, лишний snapshot-стейт не нужен. */
private class BoundsTracker {
    var coordinates: LayoutCoordinates? = null

    fun publish(onBoundsChanged: (Rect?) -> Unit) {
        val c = coordinates
        if (c == null || !c.isAttached) {
            onBoundsChanged(null)
            return
        }
        val origin = c.positionOnScreen()
        val size = c.size.toSize()
        // NaN — штатный «unspecified»-сентинел Offset/Size, и macOS его реально отдаёт из
        // positionOnScreen() в моменты не до конца реализованного peer / смены конфигурации
        // дисплеев (живой кейс 2026-10-05: публикация таких баунд роняла позиционирование
        // Compose-окна с IllegalArgumentException «Cannot round NaN value», после которого
        // окно плеера оставалось на экране «замороженным» — мёртвая композиция, пустое AX-дерево,
        // сплошной прямоугольник поверх видео). Пропускаем кадр — потребители держат последние
        // валидные баунды, окно просто не двигается этим тиком. Нулевой размер при переходах
        // тоже не должен создавать нативное окно: его первая Skia-поверхность вырождается.
        publishPlayerWindowBounds(Rect(origin, size), onBoundsChanged)
    }
}

/**
 * Only finite, positive bounds can initialise a native video or overlay surface.
 * Transient zero-size layouts during navigation must not create a degenerate first frame.
 */
internal fun Rect.isUsablePlayerWindowBounds(): Boolean =
    left.isFinite() &&
        top.isFinite() &&
        right.isFinite() &&
        bottom.isFinite() &&
        width.isFinite() &&
        height.isFinite() &&
        width > 0f &&
        height > 0f

/** Publishes valid measurements, preserving the last valid window bounds during transient layout ticks. */
internal fun publishPlayerWindowBounds(
    bounds: Rect,
    onBoundsChanged: (Rect?) -> Unit,
) {
    if (bounds.isUsablePlayerWindowBounds()) onBoundsChanged(bounds)
}
