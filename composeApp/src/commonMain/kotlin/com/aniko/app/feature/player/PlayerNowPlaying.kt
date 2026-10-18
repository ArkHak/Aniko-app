@file:Suppress("MatchingDeclarationName") // главное в файле — expect `PlayerNowPlaying`, а не модель метаданных

package com.aniko.app.feature.player

import androidx.compose.runtime.Composable
import com.aniko.player.EmbedVideoController
import com.aniko.player.EmbedVideoState

/**
 * Что показать в системной плашке «Сейчас играет» (P17, волна 2): шторка/экран блокировки
 * Android, Пункт управления и экран блокировки iOS.
 *
 * @property title название тайтла — основная строка плашки.
 * @property subtitle серия («3 серия») — вторая строка; `null` — без неё.
 * @property artworkUrl постер тайтла; `null` или сбой загрузки — плашка без обложки.
 */
data class NowPlayingMetadata(
    val title: String,
    val subtitle: String?,
    val artworkUrl: String?,
)

/**
 * Системная медиасессия плеера (P17, волна 2) — `MediaSession` на Android, медиасессия
 * embed-страницы (`navigator.mediaSession`, её публикует WebKit) на iOS.
 *
 * Зачем своя: видео играет в чужой embed-странице внутри `WebView`/`WKWebView`, и сами веб-движки
 * системе о нём не сообщают как надо (WebView на Android Media Session API не поддерживает вовсе,
 * WebKit на iOS показывает заголовок чужой страницы). Поэтому сессию ведёт приложение поверх
 * JS-моста: метаданные — из [metadata], позиция/пауза/скорость — из
 * [EmbedVideoController.state], а команды системы (play/pause, перемотка, ±10 с, след./пред. серия)
 * уходят обратно в [controller] и в [onNext]/[onPrevious].
 *
 * Сессия живёт, пока плеер в композиции и `<video>` найдено; уход с экрана её снимает (плашка
 * исчезает). Desktop — no-op: окно плеера macOS-приложения в «Сейчас играет» не публикуется
 * (нужны блоки Objective-C для команд — отдельная задача).
 *
 * @param metadata `null` — пока нечего показать (тайтл ещё грузится), сессия не публикуется.
 * @param onNext переход на следующую серию; `null` — кнопки «далее» нет.
 * @param onPrevious переход на предыдущую серию; `null` — кнопки «назад» нет.
 */
@Composable
expect fun PlayerNowPlaying(
    metadata: NowPlayingMetadata?,
    controller: EmbedVideoController,
    onNext: (() -> Unit)?,
    onPrevious: (() -> Unit)?,
)

/** Шаг перемотки системными кнопками ±, как у PiP-действий и двойного тапа. */
internal const val NOW_PLAYING_SEEK_STEP_MS = 10_000L

/** Сессию стоит публиковать: видео найдено и не идёт реклама хоста. */
internal fun EmbedVideoState.isNowPlayingEligible(): Boolean = isVideoFound && !isAdPlaying
