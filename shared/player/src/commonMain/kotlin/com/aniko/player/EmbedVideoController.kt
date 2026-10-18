package com.aniko.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.StateFlow

/**
 * Снимок `<video>`, живущего внутри чужой embed-страницы.
 *
 * Это НЕ [PlaybackState]: там — состояние нативного плеера ([PlayerController], задел на
 * будущее), здесь — то, что удалось вычитать из DOM чужой страницы через JS-мост.
 *
 * @param isVideoFound элемент `<video>` найден в подфрейме видеохоста. Пока `false`, любые
 * команды уходят в никуда, а оверлей плеера показывать нечего.
 * @param durationMs `null`, пока не пришло событие `loadedmetadata`: до него `duration`
 * у элемента равен `NaN` (подтверждено спайком). Прогресс-бар до этого момента включать нельзя.
 * @param isBuffering видео должно играть, но ждёт данных (`readyState` < HAVE_FUTURE_DATA при
 * `!paused`) — экран показывает свой индикатор загрузки вместо спиннера хоста (тот скрыт CSS).
 * @param isAdPlaying хост показывает рекламу (Kodik VAST): экран прячет свои контролы и не перехватывает
 * касания, чтобы работали кнопки «Пропустить»/«Закрыть» самой рекламы.
 */
data class EmbedVideoState(
    val isVideoFound: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTimeMs: Long = 0L,
    val durationMs: Long? = null,
    val playbackRate: Float = 1f,
    val isBuffering: Boolean = false,
    val isAdPlaying: Boolean = false,
    /** Качества, которые объявляет хост-плеер (порядок хоста), напр. `360p,480p,720p`. */
    val availableQualities: List<String> = emptyList(),
    /** Текущее качество по данным хоста, если он его показывает. */
    val currentQuality: String? = null,
    /**
     * Android/iOS: номинальная высота кадра, который `<video>` играет СЕЙЧАС (`max(videoHeight,
     * videoWidth·9/16)` — широкоформатный 720p это 1280×544), `null` — кадра ещё нет. Это правда о
     * качестве: подпись меню хоста ([currentQuality]) может говорить «720p», когда поток ниже
     * (см. [measuredQualityLabel]).
     */
    val videoHeightPx: Int? = null,
    /**
     * Desktop: цель идущей СЕЙЧАС смены качества (перезапуск потока с сохранением позиции);
     * `null` — смены нет. Пока не `null`, [currentTimeMs]/[durationMs]/[isPlaying] заморожены на
     * значениях ДО смены — UI не дёргается в 0 и позиция для «продолжить с…» не затирается.
     * На Android/iOS всегда `null`: там качество меняет сама страница хоста.
     */
    val switchingQualityTo: String? = null,
    /** Desktop: последний сбой смены качества с откатом (см. [QualitySwitchFailure]); иначе `null`. */
    val qualitySwitchFailure: QualitySwitchFailure? = null,
    /**
     * Desktop: нативный движок воспроизведения недоступен и видео не начнётся вовсе (см.
     * [PlaybackEngineProblem]); `null` — движок в порядке. На Android/iOS всегда `null`: там видео
     * играет системный WebView.
     */
    val engineProblem: PlaybackEngineProblem? = null,
)

/**
 * Почему нативный движок воспроизведения не удалось создать. Без готового текста — текст выбирает
 * экран через i18n (ViewModel и плеер про `Strings` не знают).
 */
enum class PlaybackEngineProblem {
    /**
     * Desktop: не удалось загрузить libVLC — VLC не установлен, повреждён либо его архитектура не
     * совпадает с архитектурой приложения (libVLC в `.dmg` не входит, vlcj ищет системный VLC).
     */
    VlcUnavailable,

    /**
     * Страница/поток источника не загрузились: HTTP-ошибка или сетевой сбой главного фрейма
     * embed-страницы (Android/iOS), провал резолва потока (Desktop). Живой случай 2026-10-01:
     * Sibnet отдаёт `403 Forbidden` не-российским IP (VPN), и вместо плеера была сырая белая
     * страница «403» с вечным спиннером. Экран показывает своё сообщение с «Повторить» и
     * «Сменить озвучку».
     */
    SourceUnavailable,
}

/**
 * Управление `<video>` внутри embed-страницы через JS-мост.
 *
 * Что мост даёт и чего не даёт (закрыто живой проверкой Фазы 8, не переисследовать):
 * - **даёт** play/pause, чтение и запись `currentTime` (seek), чтение `duration`,
 *   чтение и запись `playbackRate` — всё проверено вживую на реальном воспроизведении;
 * - **не даёт** качество, субтитры и аудиодорожку: это внутренний UI чужого плеера,
 *   единого DOM-контракта под ним нет (см. «находку №1» в `docs/REELWAVE_PLAN.md`).
 *
 * Платформы (пересмотрено на `feature/desktop-video-player` — Desktop больше не CUT):
 * - Android — `androidx.webkit` (`addDocumentStartJavaScript` + `addWebMessageListener`);
 * - iOS — `WKUserScript(forMainFrameOnly = false)` + `WKScriptMessageHandler`;
 * - Desktop — здесь у "моста" вообще нет JS/DOM (Step 2/3 пересмотра P8.T1): видео — родной VLCJ
 *   `MediaPlayer` (libVLC), играющий уже резолвнутый прямой поток
 *   ([com.aniko.player.DesktopStreamResolver], чистый HTTP, без браузерного движка), поэтому
 *   состояние приходит нативными событиями `MediaPlayerEventListener`
 *   (`playing`/`buffering`/`timeChanged`/...), не DOM-событиями чужой страницы — см.
 *   `EmbedVideoController.desktop.kt`.
 *
 * Создавать напрямую не нужно — есть [rememberEmbedVideoController].
 */
@Suppress("TooManyFunctions") // одна платформенная граница: дробить — плодить expect-классы
expect class EmbedVideoController() {
    /**
     * `false` — платформа без работающего JS-моста (например, системный WebView без нужных
     * фич `androidx.webkit` на Android). UI обязан проверять это перед отрисовкой оверлея: при
     * `false` состояние навсегда останется дефолтным, а команды ничего не сделают. На Desktop
     * это статическая (не runtime) `true` — механизм моста есть всегда; см. KDoc actual-класса.
     */
    val isSupported: Boolean

    /** Состояние видео. Обновляется от DOM-событий элемента, а не от резолва промисов. */
    val state: StateFlow<EmbedVideoState>

    /**
     * Сообщает контроллеру, какой embed-URL сейчас грузится: от него берётся домен, по которому
     * фильтруются сообщения из фреймов (в странице их много, включая рекламные). Сбрасывает
     * [state] и забывает предыдущий видео-фрейм.
     */
    fun setExpectedSource(embedUrl: String)

    fun play()

    fun pause()

    fun togglePlayPause()

    /** Абсолютный seek. Значение клампится в JS: отрицательное превратится в 0. */
    fun seekTo(positionMs: Long)

    /** Относительный seek (для тап-зон «−10с / +10с»); [deltaMs] может быть отрицательной. */
    fun seekBy(deltaMs: Long)

    /** Скорость воспроизведения, 1.0 — обычная. Фактический результат придёт событием `ratechange`. */
    fun setPlaybackRate(rate: Float)

    /**
     * Просит плеер переключить качество видео (P16-фикс 2026-09-09). Поддерживается
     * там, где хост даёт клиентское переключение (Kodik/flowplayer — его quality-dropdown);
     * на хостах без такого UI (Sibnet/VideoJS без плагина уровней) — безопасный no-op.
     * [quality] — отображаемое имя («720p»/«480p»). На Desktop (`feature/desktop-video-player`,
     * этой же веткой) CUT снят: там нет dropdown хоста вообще — переключение делает сам
     * контроллер, перезапуская уже резолвнутый прямой поток выбранного качества
     * ([DesktopStreamResolver.Resolved.qualityStreams]), см. KDoc actual-реализации.
     */
    fun setQuality(quality: String)

    /**
     * Предпочтительное качество по умолчанию из настроек («Воспроизведение»): высота кадра в px
     * (`1080`/`720`/`480`/`360`) либо `null` — «Авто», ничего не переопределять (поведение хоста).
     * Применяется ОДИН раз на источник, при старте воспроизведения, и только к тому, что реально
     * есть у источника: точное совпадение, иначе ближайшее нижнее, иначе ближайшее верхнее
     * ([pickQualityForPreference]). Ручной выбор через [setQuality] действует на текущую серию и
     * настройку НЕ перезаписывает; смена настройки посреди серии текущий поток не трогает.
     * Desktop — выбирает поток до первого кадра; Android/iOS — переключает меню хоста, как только
     * мост увидел `<video>` и список качеств ([PreferredQualityApplier]).
     */
    fun setPreferredQuality(heightPx: Int?)

    /**
     * Медиасессия страницы для системной плашки «Сейчас играет» (P17, волна 2). Нужна на iOS:
     * WebKit публикует в Now Playing сессию embed-страницы (заголовок вида «Kodik Player»), а не
     * `MPNowPlayingInfoCenter` приложения, — поэтому метаданные передаются в саму страницу
     * (`navigator.mediaSession`). Android (WebView без Media Session API — там своя `MediaSession`
     * приложения) и Desktop — no-op. `null` — не переопределять сессию страницы.
     */
    fun setPageMediaSession(session: PageMediaSession?)

    /** Нажатия «след./пред.» в плашке медиасессии страницы (см. [setPageMediaSession]). */
    var onPageMediaSessionCommand: ((PageMediaSessionCommand) -> Unit)?

    /** Снимает мост с WebView. Вызывается из [rememberEmbedVideoController], вручную не нужен. */
    fun release()
}

/**
 * Контроллер, привязанный к жизненному циклу композиции.
 *
 * Инстанс намеренно НЕ пересоздаётся при смене [embedUrl] (`remember` без ключа): мост на
 * Android ставится один раз в `AndroidView.factory` — до первой загрузки страницы, иначе
 * `addDocumentStartJavaScript` уже не успеет отработать, — а на iOS вообще прописывается
 * в `WKWebViewConfiguration` до создания `WKWebView`. Смена серии меняет только ожидаемый
 * домен через [EmbedVideoController.setExpectedSource].
 *
 * [preferredQualityHeight] — «качество по умолчанию» из настроек, см.
 * [EmbedVideoController.setPreferredQuality].
 *
 * Результат передаётся в [EmbedPlayerView] параметром `controller`.
 */
@Composable
fun rememberEmbedVideoController(
    embedUrl: String,
    preferredQualityHeight: Int? = null,
): EmbedVideoController {
    val controller = remember { EmbedVideoController() }
    // Предпочтение ставим ДО первой загрузки (а не в SideEffect/LaunchedEffect): Desktop выбирает
    // поток по нему сразу после резолва, а Android/iOS — при первом сообщении моста.
    remember(controller, preferredQualityHeight) {
        controller.setPreferredQuality(preferredQualityHeight)
        preferredQualityHeight
    }
    // Намеренно в `remember`, а не в `SideEffect`/`LaunchedEffect`: смена ожидаемого домена
    // должна произойти ДО того, как `AndroidView.update`/`WKWebView` начнут грузить новый URL,
    // иначе первые сообщения новой страницы отфильтруются по домену предыдущей.
    remember(controller, embedUrl) {
        controller.setExpectedSource(embedUrl)
        embedUrl
    }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
