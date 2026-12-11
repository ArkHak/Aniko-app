package com.aniko.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import uk.co.caprica.vlcj.player.component.CallbackMediaPlayerComponent
import java.util.UUID

/**
 * Desktop: VLCJ (`uk.co.caprica:vlcj`, libVLC-биндинг) вместо встроенного Chromium как РЕНДЕРЕРА
 * (Step 2/3 пересмотра P8.T1, см. журнал `docs/REELWAVE_PLAN.md`) — JCEF не тянет кодеки H.264/AAC
 * (`me.friwi:jcefmaven`, подтверждено `canPlayType()` внутри реальной embed-страницы), libVLC тянет
 * оба. [DesktopStreamResolver] резолвит реальный URL потока за embed-страницей чистым HTTP (Step 3
 * пересмотра, `feature/desktop-video-player`, см. её KDoc) — JCEF/headless-браузер для этого
 * больше не поднимается вовсе, поэтому этот composable запускает [DesktopVlcjPlayer] сразу, не
 * дожидаясь готовности никакого браузерного движка.
 *
 * **Тестовый режим (`aniko.playerTestMode`).** Смоук-тесты `:composeApp:desktopTest` доводят
 * композицию до `PlayerScreen` (P11.T2, `BrowseDetailPlaySmokeTest`). Настоящий
 * `CallbackMediaPlayerComponent` там не нужен — тест проверяет навигацию, а не видео. Хуже того,
 * на CI-раннере (ubuntu, без libVLC) `NativeDiscovery` vlcj уходит в бесконечный обход дерева
 * каталогов прямо на EDT: тест формально зелёный, но его поток крутится на 100% CPU вечно,
 * тестовая JVM не завершается, и CI-джоб висел до системного 6-часового таймаута (прогоны
 * 2026-09-15/17, диагностировано jstack-дампом). Поэтому под системным свойством
 * `aniko.playerTestMode=true` (ставится Test-таскам в `composeApp/build.gradle.kts`) рисуется
 * только placeholder — без нативного плеера и без сетевого резолва [DesktopStreamResolver].
 *
 * **Топология трёх слоёв** (см. отчёт задачи за разбором альтернатив, которые не сработали —
 * `CallbackMediaPlayerComponent` внутри `SwingPanel` с Compose-соседями, `EmbeddedMediaPlayerComponent`
 * — обе на этой ветке подтверждённые вживую тупики):
 * 1. Главное окно приложения (`Main.kt`) — здесь этот composable рисует только чёрный placeholder
 *    (сам видео-кадр сюда не попадает никак, ни как heavyweight-компонент, ни как что-либо ещё).
 * 2. Видео-окно — ОТДЕЛЬНЫЙ top-level `Window` (не `SwingPanel` внутри главного — см. следующий
 *    абзац), хостит ровно один Swing-компонент — [CallbackMediaPlayerComponent] — без единого
 *    Compose-соседа в том же дереве.
 * 3. Оверлей-окно — ещё один top-level `Window`, ТРАНСПАРЕНТНЫЙ, поверх видео-окна, заведён
 *    `composeApp` (`PlayerOverlayHost` desktop actual, `:shared:player` не видит `PlayerOverlay`/
 *    `CompactPlayerChrome` — граница модулей, `composeApp` зависит от `:shared:player`, не наоборот).
 *    Оба вторых окна синхронизируют границы через один и тот же [trackScreenBounds].
 *
 * **Почему видео — отдельный `Window`, а не `SwingPanel` в этом же дереве, как раньше JCEF.**
 * Живые спайки этой ветки (`661b1a2`, `f0efa47`) подтвердили: `CallbackMediaPlayerComponent`
 * активно перерисовывает себя поверх ЛЮБОГО Compose/Swing-соседа в ОДНОМ дереве компонентов —
 * `compose.interop.blending=true`, которое чинило это же для JCEF, для VLCJ не работает вообще
 * (проверено вживую с реальным frontmost-кликом). Отдельное top-level окно обходит эту проблему
 * ПОЛНОСТЬЮ, а не боком: у видео-окна нет ни одного соседа, конкурировать за z-order не с кем.
 * Это тот же принцип, что у штатного класса vlcj `AbstractJWindowOverlayComponent`
 * (см. `VlcjJWindowOverlaySpike.kt`, удалён этой веткой как исчерпавший роль чекпойнта) — тут просто
 * используется готовый Compose Desktop примитив (`Window(...)` composable — легитимно вызываемый из
 * любой точки композиции, не только из `application {}`) вместо ручного AWT/`JWindow`.
 */
@Composable
actual fun EmbedPlayerView(
    url: String,
    referer: String?,
    controller: EmbedVideoController?,
    modifier: Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        if (!isPlayerTestMode() && isSingleWindowPlayer()) {
            SingleWindowVlcPlayer(url, referer, controller)
        } else if (!isPlayerTestMode()) {
            DesktopVlcjPlayer(url = url, referer = referer, controller = controller, modifier = Modifier.fillMaxSize())
        } else if (isPlayerTestVlcUnavailable()) {
            // Тестовая имитация «VLC не установлен»: в тестовом режиме настоящий плеер не создаётся
            // вовсе, поэтому ветку ошибки экрана иначе проверить нечем.
            LaunchedEffect(controller) { controller?.reportEngineProblem(PlaybackEngineProblem.VlcUnavailable) }
        }
    }
}

/**
 * `true` под системным свойством `aniko.playerTestMode=true` — см. KDoc [EmbedPlayerView].
 * Читается на каждую композицию намеренно: свойство задаётся Test-таском до старта JVM, но
 * чтение на месте не зависит от порядка загрузки классов и не требует remember.
 *
 * Публичная, потому что тем же флагом `composeApp` (`PlayerOverlayHost.desktop.kt`) отказывается
 * от отдельного top-level окна оверлея: в тестовом режиме видео-окна нет, перекрывать нечего.
 */
fun isPlayerTestMode(): Boolean = System.getProperty("aniko.playerTestMode") == "true"

/**
 * `true` под системным свойством `aniko.playerTestVlcUnavailable=true` (только вместе с
 * [isPlayerTestMode]) — тест имитирует отсутствие VLC, см. [EmbedVideoState.engineProblem].
 */
private fun isPlayerTestVlcUnavailable(): Boolean = System.getProperty("aniko.playerTestVlcUnavailable") == "true"

/**
 * Создаёт VLCJ-компонент, превращая сбой загрузки libVLC в [Result.failure].
 *
 * libVLC в `.dmg` НЕ входит: vlcj ищет системный VLC (`/Applications/VLC.app`), и без него
 * конструктор бросает `UnsatisfiedLinkError`/`NoClassDefFoundError` (повторные попытки после первой
 * неудачи — это `LinkageError`) либо `RuntimeException` самого vlcj. Все они означают одно и то же —
 * плеер создать нельзя, — поэтому превращаются в результат, а не роняют экран. Остальные ошибки
 * (например `OutOfMemoryError`) сюда не относятся и пробрасываются дальше.
 */
internal fun createMediaPlayerComponent(
    factory: () -> CallbackMediaPlayerComponent = { CallbackMediaPlayerComponent() },
): Result<CallbackMediaPlayerComponent> =
    runCatching(factory).onFailure { error ->
        if (error !is LinkageError && error !is RuntimeException) throw error
    }

/**
 * Фоновый teardown libVLC: `stop()` по сетевому потоку и `release()` компонента могут блокироваться
 * на секунды (закрытие сокета стрима), поэтому выполняются в daemon-потоке — навигация «назад»
 * отрисовывается мгновенно, не дожидаясь VLC (иначе всё это время пользователь видит последний
 * кадр главного окна — чёрный плеер). Daemon, чтобы не держать JVM при выходе из приложения.
 */
private fun CallbackMediaPlayerComponent.releaseInBackground() {
    Thread {
        runCatching { mediaPlayer().controls().stop() }
        runCatching { release() }
    }.apply {
        isDaemon = true
        name = "vlc-player-release"
        start()
    }
}

/**
 * Играет [resolved] напрямую, без контроллера. `:http-referrer=` — media-опция libVLC (модуль
 * access/http) для ФИНАЛЬНОГО запроса потока самим libVLC. Берётся `resolved.referer`, а НЕ внешний
 * `referer` [DesktopVlcjPlayer] — они могут не совпадать (Kodik: партнёрский Referer нужен только
 * чтобы получить страницу, а CDN-хост потока ждёт свой собственный, см. KDoc
 * [DesktopStreamResolver.Resolved.referer] за разбором). Явное ветвление вместо vararg-спреда из
 * пустого/одноэлементного массива — так проще читается (и не ловит detekt `SpreadOperator`).
 */
private fun CallbackMediaPlayerComponent.playResolved(resolved: DesktopStreamResolver.Resolved) {
    val media = mediaPlayer().media()
    val streamReferer = resolved.referer
    if (streamReferer != null) {
        media.play(resolved.streamUrl, ":http-referrer=$streamReferer")
    } else {
        media.play(resolved.streamUrl)
    }
}

/**
 * Создаёт [CallbackMediaPlayerComponent] асинхронно и НЕ на EDT (фикс фриза 0.3.0, 2026-10-02):
 * конструктор поднимает `MediaPlayerFactory` → `NativeDiscovery` — обход файловой системы в
 * поисках libVLC, который на этой же проблеме уже крутил CI на 100% CPU (см. KDoc
 * [EmbedPlayerView]); на реальных машинах это блокировало UI на каждый вход в плеер. Пока идёт
 * создание, возвращается `null` — [DesktopVlcjPlayer] рисует чёрный placeholder, как при обычной
 * буферизации. Сбой создания (VLC не установлен) превращается в [EmbedVideoState.engineProblem] —
 * экран покажет объяснение с действием «Скачать VLC» (см. `PlayerScreen`).
 */
@Composable
private fun rememberMediaPlayerComponent(controller: EmbedVideoController?): CallbackMediaPlayerComponent? {
    var creation by remember { mutableStateOf<Result<CallbackMediaPlayerComponent>?>(null) }
    // InjectDispatcher: внедрять диспетчер некуда (composable, не Koin) — см. attach() в
    // EmbedVideoController, там тот же паттерн с @Suppress.
    @Suppress("InjectDispatcher")
    LaunchedEffect(Unit) {
        // Создание не прерывается (нативный вызов): ушли с экрана раньше — готовый компонент
        // освобождается, а не утекает вместе с нативным плеером (P18.T14).
        val created = withContext(Dispatchers.IO + NonCancellable) { createMediaPlayerComponent() }
        if (isActive) {
            creation = created
        } else {
            created.getOrNull()?.releaseInBackground()
        }
    }
    val result = creation ?: return null
    val component = result.getOrNull()
    if (component == null) {
        LaunchedEffect(result) { controller?.reportEngineProblem(PlaybackEngineProblem.VlcUnavailable) }
    }
    return component
}

/**
 * Владеет [CallbackMediaPlayerComponent] на время жизни композиции этого узла — переживает смену
 * [url]/[referer] (переключение аудиодорожки не должно пересоздавать плеер/видео-окно), тот же
 * принцип, что раньше был у `DesktopEmbedSession` с `CefBrowser`.
 *
 * Placeholder в основном дереве composition — ТОЛЬКО ради [trackScreenBounds] (главное окно должно
 * знать, где реально сейчас видео-область, чтобы синхронизировать видео-окно и, через
 * `composeApp`, оверлей-окно) — сам он ничего не рисует поверх фона.
 */
@Composable
private fun DesktopVlcjPlayer(
    url: String,
    referer: String?,
    controller: EmbedVideoController?,
    modifier: Modifier,
) {
    val windowTitle = remember { "Aniko video surface ${UUID.randomUUID()}" }
    var bounds by remember { mutableStateOf<Rect?>(null) }
    Box(modifier = modifier.trackScreenBounds { bounds = it })

    val mediaPlayerComponent = rememberMediaPlayerComponent(controller) ?: return
    DisposableEffect(mediaPlayerComponent) {
        controller?.attach(mediaPlayerComponent.mediaPlayer())
        onDispose {
            controller?.detach()
            // Teardown libVLC по сетевому потоку блокируется на секунды — синхронный stop/release
            // на UI-потоке давал продолжительный чёрный экран после «назад» (последний кадр
            // главного окна — чёрный плеер). `detach` остаётся синхронным — он лёгкий (снимает
            // listener и гасит scope контроллера, см. `EmbedVideoController.desktop.kt`).
            mediaPlayerComponent.releaseInBackground()
        }
    }

    // Резолв — один раз на КАЖДУЮ смену url/referer (аудиодорожка/эпизод), не при каждой
    // рекомпозиции: `LaunchedEffect(url, referer)` перезапускается только когда реально сменился
    // адрес — тот же принцип, что раньше был у `LaunchedEffect(url, referer)` в JCEF-версии.
    LaunchedEffect(url, referer) {
        controller?.setExpectedSource(url)
        val resolved = DesktopStreamResolver.resolve(url, referer)
        if (resolved != null) {
            if (controller != null) {
                // Контроллер сам выберет поток по «качеству по умолчанию» из настроек (или умолчанию
                // резолвера), запомнит качества/referer для смены качества и запустит воспроизведение —
                // см. KDoc [EmbedVideoController.startResolvedStream].
                controller.startResolvedStream(resolved)
            } else {
                // Без контроллера (превью/тесты) — играем умолчание резолвера как есть.
                mediaPlayerComponent.playResolved(resolved)
            }
        } else {
            // Резолв не нашёл поток (мёртвая ссылка/403 вне РФ/неподдерживаемый хост/таймаут сети):
            // экран покажет «источник недоступен» с «Повторить»/«Сменить озвучку» вместо вечного
            // спиннера (раньше — молчаливая деградация до одной кнопки «назад»).
            controller?.reportEngineProblem(PlaybackEngineProblem.SourceUnavailable)
        }
    }

    val currentBounds = bounds
    if (currentBounds != null) {
        val density = LocalDensity.current
        // `remember { ... }` БЕЗ ключа, инициализированный УЖЕ верным размером/позицией из первого
        // известного `currentBounds` — та же живая находка, что и в `PlayerOverlayHost.desktop.kt`
        // (см. её KDoc за полным разбором): `remember { WindowState() }` (дефолт 800×600) +
        // последующая мутация в `LaunchedEffect` создавали вырожденный первый кадр AWT-окна, Skia-
        // поверхность которого затем никогда не переинициализировалась под реальный размер — окно
        // оставалось на экране, но не презентовало ни одного валидного кадра (сплошной чёрный,
        // подтверждено даже с хардкодным непрозрачным фоном вместо контента). Конструирование
        // `WindowState` сразу с верными значениями убирает сам вырожденный первый кадр.
        val windowState =
            remember {
                with(density) {
                    WindowState(
                        position = WindowPosition(currentBounds.left.toDp(), currentBounds.top.toDp()),
                        size = DpSize(currentBounds.width.toDp(), currentBounds.height.toDp()),
                    )
                }
            }
        // Последующие изменения границ (анимация `videoHeight` compact↔fullscreen, P13) — окно уже
        // существует, `windowState.size`/`.position` мутируются как обычно.
        LaunchedEffect(currentBounds) {
            with(density) {
                windowState.position = WindowPosition(currentBounds.left.toDp(), currentBounds.top.toDp())
                windowState.size = DpSize(currentBounds.width.toDp(), currentBounds.height.toDp())
            }
        }
        Window(
            onCloseRequest = {},
            state = windowState,
            // Уникальный заголовок (не виден у undecorated-окна) — по нему находится NSWindow.
            title = windowTitle,
            undecorated = true,
            resizable = false,
            // Видео не должно перехватывать клавиатурный фокус у главного окна — иначе
            // `PlayerKeyboardShortcuts.desktop.kt` (слушает на главном окне) перестал бы получать
            // space/←→/↑↓ после того, как это окно однажды стало бы активным.
            focusable = false,
            alwaysOnTop = true,
        ) {
            // Нижние углы видео-окна — по скруглению главного окна (fullscreen-режим плеера).
            ClipToOwnerWindowCorners(window)
            // Системный fullscreen главного окна (зелёная кнопка) — видео едет на его Space.
            AllowMacFullScreenSpace(window, windowTitle)
            SwingPanel(modifier = Modifier.fillMaxSize(), factory = { mediaPlayerComponent })
        }
    }
}
