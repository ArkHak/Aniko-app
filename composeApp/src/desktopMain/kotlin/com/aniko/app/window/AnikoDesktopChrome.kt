package com.aniko.app.window

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import com.aniko.app.feature.player.PlayerWindowCoverState
import com.aniko.player.LocalDesktopWindow
import com.aniko.ui.theme.LocalAnixColors
import com.aniko.ui.theme.anixColorScheme
import com.aniko.ui.theme.anixExtraColors
import java.awt.Frame
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowEvent

private val TitleBarHeight = 38.dp

/** Левый отступ первой кнопки от края окна — как у нативных macOS-окон. */
private val TrafficLightsStartPadding = 12.dp

/** Радиус скругления углов окна — как у современных macOS-приложений (~12pt). */
private val WindowCornerRadius = 12.dp

/** Прозрачное кольцо вокруг контента — место, куда рисуется тень окна ([WindowCornerShadow]). */
private val WindowCornerMargin = 16.dp

/** Мягкая тень вместо системной: у `transparent = true`-окна macOS не рисует свою тень. */
private val WindowCornerShadow = 16.dp

/**
 * Кастомный оконный хром для `undecorated = true` Window (P5.T6): своя draggable-полоса сверху
 * (системный заголовок `undecorated = true` убирает вместе с кнопками).
 *
 * **Скругленные углы окна (2026-10-02).** Окно открывается с `transparent = true` (см. `Main.kt`),
 * а здесь весь контент оборачивается в прозрачное кольцо-отступ ([WindowCornerMargin]) + тень
 * ([WindowCornerShadow]) + клип по `RoundedCornerShape([WindowCornerRadius])` — «современный» вид
 * закруглённого окна. Системной тени у прозрачного окна macOS нет, поэтому тень рисуется силами
 * Compose. Скругление снимается (окно снова прямоугольное, без кольца и тени), когда окно
 * максимизировано — как у нативных приложений — и пока fullscreen-видео занимает всю контентную
 * область ([com.aniko.app.feature.player.PlayerWindowCoverState]): нативные окна VLCJ-плеера
 * квадратные и доходят до нижних углов главного окна, скругление под ними выглядело бы дырами.
 * Известное ограничение: прозрачное кольцо по периметру кликов не отдаёт окну (AWT per-pixel
 * translucency) — в этой полосе окно не перетаскивается и не ресайзится.
 *
 * Полоса совмещает четыре функции:
 * 1. **Traffic lights (close/minimize/zoom) в левом верхнем углу** — стандартное расположение
 *    кнопок управления окном в macOS. До 2026-09-17 они рисовались в шапке сайдбара
 *    (по мокапу Claude Design), но вживую это выглядело чужеродно: кнопки «плавали» ниже
 *    верхнего края окна, а сама полоса была пустой. Теперь кнопки живут здесь, а шапка
 *    сайдбара (`sidebarHeader` слот) пустует.
 * 2. **Перетаскивание окна** — без `WindowDraggableArea` `undecorated`-окно не сдвинуть.
 *    Кнопки внутри полосы перетаскиванию не мешают: их `clickable` поглощает события нажатия.
 * 3. **Двойной клик разворачивает/восстанавливает окно** — стандартное поведение заголовка
 *    окна в macOS, которое при `undecorated = true` приходится реализовывать вручную:
 *    [WindowDraggableArea] сама по себе двойной клик не обрабатывает, только перетаскивание.
 * 4. **Нейтральная заливка + hairline-разделитель снизу** (2026-09-17, второй пересмотр в тот же
 *    день — см. следующий абзац про отмену более раннего цветного решения). Полоса красится в
 *    `colorScheme.background` — тот же токен, что [com.aniko.ui.theme.AppTheme] использует как
 *    базовый фон окна (её корневой `Box.background(colorScheme.background)`, см. её KDoc) — БЕЗ
 *    альфы и БЕЗ акцентного тона, так что заливка полосы буквально совпадает с фоном контента под
 *    ней и глаз не видит шва между ними. Отделяет её от контента только тонкая
 *    `HorizontalDivider()` (дефолты `DividerDefaults.Thickness`/`color = outlineVariant`) снизу —
 *    тот же приглушённый hairline-паттерн, что `VerticalDivider()` между сайдбаром и контентом в
 *    `AdaptiveScaffold.kt`. Такой связкой (полоса неотличима по заливке от контента + чёткая, но
 *    едва заметная линия снизу) размечают тайтлбар большинство современных dev-инструментов
 *    (VS Code, Linear, сам Claude Code).
 *
 * **Отмена цветного редизайна того же дня.** Первая правка 2026-09-17 (коммит `04fd884`)
 * перекрашивала полосу в тонированную `colorScheme.surface` с альфой
 * [com.aniko.ui.theme.AnixColors.glassTintAlpha] («современный цветной аниме-стиль» —
 * фиолетовый/золотой/кримзон, сэмплированные из брендовых акцентов иконки приложения). Владелец
 * продукта увидел результат вживую и явно передумал: «нет, давай вот эту полоску где топбар
 * сделаем как в приложении Claude Code например» — просьба заменить яркий акцентный вид на
 * сдержанный нейтральный, по образцу тайтлбаров современных dev-инструментов. Эта правка отменяет
 * тонированную заливку (п.4 выше) и акцентные цвета кружков (см. KDoc [TrafficLightButtons]) в
 * пользу нейтральных токенов; сама инфраструктура темизации (полоса и кнопки видят реальную тему
 * приложения через [anixColorScheme]/[anixExtraColors], а не дефолтную M3-схему — см. следующий
 * абзац) остаётся: это была реальная архитектурная починка, не часть отменённого цветного решения.
 *
 * **Тема**: полоса рисуется в `Main.kt` СНАРУЖИ `App() { AppTheme { ... } }`
 * (сиблинг, не потомок — `AppTheme` видит только своё поддерево), поэтому `MaterialTheme.
 * colorScheme`/[LocalAnixColors] в её месте иначе разрешались бы в дефолтную (не Anix) схему M3,
 * а не в реальную тему приложения. [darkTheme] прокидывается из `Main.kt` (тот же `ThemeStore`,
 * что читает `App()`) и оборачивает полосу в [MaterialTheme] + [LocalAnixColors] через
 * [anixColorScheme]/[anixExtraColors] — лёгкие, не связанные с [com.aniko.ui.theme.AppTheme]
 * функции без побочного `Box.fillMaxSize()` (сам `AppTheme` для этого не годится: его
 * background-Box без веса растянулся бы на всю оставшуюся высоту `Column`, вытеснив `content()`
 * снизу). И полоса, и кнопки внутри неё (см. KDoc [TrafficLightButtons]) действительно
 * адаптируются под обе темы — прежнее решение «фиксированные OS-цвета/без фона, тема не важна»
 * пересмотрено по прямому запросу продукта, а затем (см. абзац выше) сам стиль внутри этой
 * инфраструктуры пересмотрен ещё раз — с яркого на нейтральный.
 *
 * **Единый путь управления окном — AWT `Frame`** (2026-09-17, ревью F1): и кнопки, и двойной
 * клик работают через [LocalDesktopWindow]: close — синтетический `WINDOW_CLOSING` (попадает
 * в `onCloseRequest` окна, как и системная кнопка), minimize/zoom — `extendedState`
 * (`ComposeWindow` — наследник `JFrame`). Compose `WindowState.placement` не узнает о прямом
 * изменении `Frame`, поэтому второй «конкурирующей» системы через `WindowState` быть не должно.
 *
 * @param darkTheme текущая тема приложения (см. `ThemeStore`/`AppTheme`) — определяет, какая из
 *   пары Anix-схем красит полосу и кнопки.
 * @param content контент приложения под полосой.
 */
@Composable
fun WindowScope.AnikoDesktopChrome(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val window = LocalDesktopWindow.current
    val frame = window as? Frame

    // Скругленные углы (2026-10-02): окно `transparent = true` (Main.kt), здесь контент
    // оборачивается в прозрачное кольцо-отступ + тень + клип по RoundedCornerShape. Углы
    // снимаются (окно снова прямоугольное) в двух случаях:
    // 1. окно максимизировано — как у нативных macOS-приложений;
    // 2. fullscreen-видео занимает всю контентную область ([PlayerWindowCoverState]) — нативные
    //    видео-/оверлей-окна плеера квадратные и иначе торчат из-под скруглённых нижних углов.
    var maximized by remember {
        mutableStateOf(frame != null && (frame.extendedState and Frame.MAXIMIZED_BOTH) != 0)
    }
    DisposableEffect(frame) {
        val listener =
            object : ComponentAdapter() {
                override fun componentResized(e: ComponentEvent?) {
                    maximized = frame != null && (frame.extendedState and Frame.MAXIMIZED_BOTH) != 0
                }
            }
        frame?.addComponentListener(listener)
        onDispose { frame?.removeComponentListener(listener) }
    }
    val squared = maximized || PlayerWindowCoverState.coversWindow
    val shape = if (squared) RectangleShape else RoundedCornerShape(WindowCornerRadius)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(if (squared) 0.dp else WindowCornerMargin),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .shadow(if (squared) 0.dp else WindowCornerShadow, shape)
                    // Тот же токен, что зальёт тайтлбар и контент ниже, но здесь MaterialTheme
                    // ещё дефолтный (своя тема навешивается внутри Column) — берём цвет напрямую
                    // из Anix-схемы, иначе по скруглённым углам пошёл бы шов.
                    .background(anixColorScheme(darkTheme).background, shape),
        ) {
            ChromeTitleBar(window = window, frame = frame, darkTheme = darkTheme)
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

/**
 * Draggable-полоса тайтлбара с traffic lights и hairline-разделителем снизу — вынесена из
 * [AnikoDesktopChrome] (detekt `LongMethod`), поведение не изменилось: тема полосы навешивается
 * здесь, потому что хром рисуется СНАРУЖИ `App()`/`AppTheme` (см. KDoc [AnikoDesktopChrome]).
 */
@Composable
private fun WindowScope.ChromeTitleBar(
    window: java.awt.Window?,
    frame: Frame?,
    darkTheme: Boolean,
) {
    val extraColors = anixExtraColors(darkTheme)
    MaterialTheme(colorScheme = anixColorScheme(darkTheme)) {
        CompositionLocalProvider(LocalAnixColors provides extraColors) {
            WindowDraggableArea(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(TitleBarHeight)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (frame != null) {
                                        frame.extendedState = frame.extendedState xor Frame.MAXIMIZED_BOTH
                                    }
                                },
                            )
                        },
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(TitleBarHeight)
                            .background(MaterialTheme.colorScheme.background),
                ) {
                    TrafficLightButtons(
                        onClose = { window?.dispatchEvent(WindowEvent(window, WindowEvent.WINDOW_CLOSING)) },
                        onMinimize = { frame?.extendedState = Frame.ICONIFIED },
                        onToggleMaximize = {
                            if (frame != null) {
                                frame.extendedState = frame.extendedState xor Frame.MAXIMIZED_BOTH
                            }
                        },
                        modifier =
                            Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = TrafficLightsStartPadding),
                    )
                }
            }
            HorizontalDivider()
        }
    }
}
