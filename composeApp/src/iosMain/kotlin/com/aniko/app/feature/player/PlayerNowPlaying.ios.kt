package com.aniko.app.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.player.EmbedVideoController
import com.aniko.player.PageMediaSession
import com.aniko.player.PageMediaSessionCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.base64EncodedStringWithOptions
import platform.Foundation.dataWithContentsOfURL

/**
 * iOS: плашку «Сейчас играет» (Пункт управления, экран блокировки) публикует сам WebKit — из
 * медиасессии embed-страницы, а не из `MPNowPlayingInfoCenter` приложения. Проверено вживую на
 * симуляторе: при выставленном `nowPlayingInfo` плашка всё равно показывала «Kodik Player» (title
 * чужой страницы) без постера и кнопок. Поэтому метаданные передаются в саму страницу через
 * JS-мост ([EmbedVideoController.setPageMediaSession] → `navigator.mediaSession`): WebKit сам рисует
 * название, серию, постер и кнопки, play/pause/перемотку выполняет страница, а «след./пред. серия»
 * возвращаются в приложение ([EmbedVideoController.onPageMediaSessionCommand]).
 */
@Composable
actual fun PlayerNowPlaying(
    metadata: NowPlayingMetadata?,
    controller: EmbedVideoController,
    onNext: (() -> Unit)?,
    onPrevious: (() -> Unit)?,
) {
    val videoState by controller.state.collectAsStateWithLifecycle()
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val eligible = metadata != null && videoState.isNowPlayingEligible()

    DisposableEffect(controller) {
        controller.onPageMediaSessionCommand = { command ->
            when (command) {
                PageMediaSessionCommand.NEXT -> currentOnNext?.invoke()
                PageMediaSessionCommand.PREVIOUS -> currentOnPrevious?.invoke()
            }
        }
        onDispose { controller.onPageMediaSessionCommand = null }
    }

    // Постер передаётся в страницу `data:`-URL'ом: по прямой ссылке WebKit грузит обложку из
    // контекста чужого фрейма (Kodik), и CDN её не отдаёт — плашка вживую показывала пустой квадрат.
    var artworkDataUrl by remember(metadata?.artworkUrl) { mutableStateOf<String?>(null) }
    LaunchedEffect(metadata?.artworkUrl) {
        artworkDataUrl = metadata?.artworkUrl?.let { url -> withContext(Dispatchers.IO) { loadArtworkDataUrl(url) } }
    }

    LaunchedEffect(controller, eligible, metadata, artworkDataUrl, onNext != null, onPrevious != null) {
        val meta = metadata?.takeIf { eligible } ?: return@LaunchedEffect
        controller.setPageMediaSession(
            PageMediaSession(
                title = meta.title,
                artist = meta.subtitle,
                artworkUrl = artworkDataUrl,
                hasNext = onNext != null,
                hasPrevious = onPrevious != null,
            ),
        )
    }
}

/** Скачивает постер и кодирует в `data:image/...;base64,` — `null` при любом сбое (плашка без обложки). */
private fun loadArtworkDataUrl(url: String): String? {
    val data = NSURL.URLWithString(url)?.let { NSData.dataWithContentsOfURL(it) } ?: return null
    val mime = if (url.substringBefore('?').endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
    return "data:$mime;base64," + data.base64EncodedStringWithOptions(0u)
}
