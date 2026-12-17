package com.aniko.player

import android.annotation.SuppressLint
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Android: обычная встроенная веб-страница поверх `android.webkit.WebView`.
 *
 * `javaScriptEnabled = true` и `domStorageEnabled = true` — большинству embed-плееров
 * (Kodik/Sibnet/...) они нужны, без них плеер на странице попросту не инициализируется.
 *
 * `webViewClient` блокирует переходы на не-`http(s)` схемы (`intent://`, `market://` и т.п.) —
 * embed-страницы видеохостингов нередко содержат рекламные редиректы именно на такие схемы.
 *
 * Kodik-страница плеера (`kodikplayer.com/seria/...`) проверяет в своём JS `isIframe()` и
 * рендерит "данной страницы не существует", если её открыть как top-level документ (проверено
 * вживую) — легитимный способ встраивания (см. код `get_code_copy` на самой странице) — это
 * `<iframe src="...">` на чужом домене. Поэтому для Kodik грузим не саму ссылку, а маленькую
 * HTML-обёртку с этим iframe внутри (через `loadDataWithBaseURL`), а не `loadUrl` напрямую.
 * `baseUrl` обёртки — [referer] (`https://anixmirai.com/`, авторизованный на стороне Kodik
 * партнёрский домен) — WebView использует его как `Referer` при запросе iframe, и Kodik сам
 * генерирует по нему корректные `d_sign`/`pd_sign`/`ref_sign` (без него — `500 "Error code: ds"`,
 * тоже проверено вживую).
 *
 * [controller] (см. [rememberEmbedVideoController]) — опциональный JS-мост к `<video>` внутри
 * страницы. Ставится в `factory` до первой загрузки: `addDocumentStartJavaScript` действует
 * только на навигации, начатые после его регистрации.
 *
 * Уход `WebView` из композиции (смена озвучки/серии, выход с экрана) — окончательный: `AndroidView`
 * без `onReset` никогда не переиспользует view, повторный вход создаёт новый `WebView` через
 * `factory`. Поэтому `onRelease` не только снимает мост, но и уничтожает `WebView` ([destroyEmbed]).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
actual fun EmbedPlayerView(
    url: String,
    referer: String?,
    controller: EmbedVideoController?,
    modifier: Modifier,
) {
    val headers = referer?.let { mapOf("Referer" to it) } ?: emptyMap()
    AndroidView(
        factory = { context ->
            object : WebView(context) {
                override fun onKeyDown(
                    keyCode: Int,
                    event: KeyEvent,
                ): Boolean {
                    // На TV Back принадлежит навигации Aniko, а не внутренней истории рекламных
                    // редиректов WebView. Возврат false пропускает событие в Activity/BackHandler.
                    if (isAndroidTv() && keyCode == KeyEvent.KEYCODE_BACK) return false
                    return super.onKeyDown(keyCode, event)
                }
            }.apply {
                layoutParams =
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                // Чёрный, а не белый фон по умолчанию: до загрузки страницы хоста белый прямоугольник
                // мелькал в чёрном плеере при каждом старте серии.
                setBackgroundColor(android.graphics.Color.BLACK)
                // До активации JS-моста Android TV управляет собственным big-play хоста.
                isFocusable = true
                isFocusableInTouchMode = true
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                // Без гранта PROTECTED_MEDIA_ID WebView отклоняет запрос EME/Widevine, который
                // делает html5-плеер при инициализации видео — экран остаётся чёрным без единой
                // ошибки в логе. Оригинал (`KodikAdActivity$webChromeClient$1`) грантит его же.
                // Всё остальное (камера, микрофон, MIDI...) отклоняется: раньше выдавалось всё, что
                // запросит чужая страница (issue #109), см. [isEmbedPermissionGrantable].
                webChromeClient =
                    object : WebChromeClient() {
                        override fun onPermissionRequest(request: PermissionRequest) {
                            if (isEmbedPermissionGrantable(request.resources)) {
                                request.grant(request.resources)
                            } else {
                                request.deny()
                            }
                        }
                    }
                webViewClient =
                    object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                        ): Boolean = !isSafeEmbedUrl(request.url.toString())

                        override fun onPageFinished(
                            view: WebView?,
                            url: String?,
                        ) {
                            super.onPageFinished(view, url)
                            // При смене серии ранний post из AndroidView.update ещё может проиграть
                            // гонку закрытию Compose-пикера. После загрузки документа фокус нужен
                            // именно WebView: иначе пульт не нажимает big-play рекламного хоста.
                            if (isAndroidTv()) view?.let { webView -> webView.post { webView.requestFocus() } }
                        }

                        // Главный фрейм embed-страницы не загрузился (403 Sibnet вне РФ, 404, 5xx) —
                        // вместо сырой страницы ошибки хоста экран покажет своё сообщение.
                        override fun onReceivedHttpError(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                            errorResponse: android.webkit.WebResourceResponse,
                        ) {
                            if (request.isForMainFrame && errorResponse.statusCode >= HTTP_ERROR_MIN) {
                                controller?.reportEngineProblem(PlaybackEngineProblem.SourceUnavailable)
                            }
                        }

                        override fun onReceivedError(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                            error: android.webkit.WebResourceError,
                        ) {
                            // ERROR_UNKNOWN — это net::ERR_ABORTED: наша же отмена загрузки (смена
                            // серии/уход с экрана), не провал источника.
                            if (request.isForMainFrame && error.errorCode != ERROR_UNKNOWN) {
                                controller?.reportEngineProblem(PlaybackEngineProblem.SourceUnavailable)
                            }
                        }
                    }
                controller?.attach(this)
                loadEmbed(url, referer, headers)
                if (isAndroidTv()) post { requestFocus() }
            }
        },
        update = { webView ->
            if (webView.tag != url && isSafeEmbedUrl(url)) {
                webView.loadEmbed(url, referer, headers)
                if (isAndroidTv()) webView.post { webView.requestFocus() }
            }
        },
        onRelease = { webView ->
            // Порядок важен: мост (WebMessageListener + document-start скрипт) снимаем ДО уничтожения —
            // после `destroy()` любые вызовы на этом WebView недопустимы. `detach()` идемпотентен.
            controller?.detach()
            webView.destroyEmbed()
        },
        modifier = modifier.fillMaxSize(),
    )
}

/**
 * Останавливает и уничтожает [WebView], который навсегда покидает композицию.
 *
 * Без этого он не освобождался: `AndroidView` лишь отцеплял view от иерархии, а сам `WebView` оставался
 * жить. Замер по CDP на эмуляторе: после каждой смены озвучки (она пересобирает всё поддерево плеера)
 * число page-целей росло 1 → 2 → 3 → 4, старые страницы висели в `visibilityState=hidden`, а в каждой
 * продолжали работать ~23 JS-контекста рекламных фреймов (`sapfir.tv`, `weborama-tech.ru`) — то есть
 * утечка памяти плюс фоновая реклама и трафик у уже невидимого плеера.
 *
 * Порядок шагов: остановить загрузку → сменить документ на пустой (страница, её скрипты, реклама и
 * медиа выгружаются сразу, не дожидаясь асинхронного разбора рендерера) → приостановить → снять с
 * родителя (`destroy()` требует, чтобы view уже был вне иерархии) → убрать детей → `destroy()`.
 * `pauseTimers()` намеренно НЕ вызывается: он глобальный для всех `WebView` процесса.
 */
private fun WebView.destroyEmbed() {
    stopLoading()
    loadUrl(BLANK_PAGE_URL)
    onPause()
    (parent as? ViewGroup)?.removeView(this)
    removeAllViews()
    destroy()
}

private const val BLANK_PAGE_URL = "about:blank"

private const val HTTP_ERROR_MIN = 400

private fun WebView.loadEmbed(
    url: String,
    referer: String?,
    headers: Map<String, String>,
) {
    if (!isSafeEmbedUrl(url)) return
    // Для Kodik грузим не сам [url] через `loadUrl`, а HTML-обёртку через `loadDataWithBaseURL` —
    // после неё `WebView.getUrl()` возвращает `baseUrl` (referer), а не [url], поэтому сравнивать
    // с ним в `update` (как раньше) нельзя: на каждой рекомпозиции обёртка грузилась бы заново,
    // перезапуская воспроизведение. `tag` хранит именно то, что запрошено этой функцией.
    tag = url
    if (isKodikEmbedUrl(url)) {
        val baseUrl = referer ?: "https://anixmirai.com/"
        loadDataWithBaseURL(baseUrl, kodikIframeHtml(url), "text/html", "UTF-8", null)
    } else {
        loadUrl(url, headers)
    }
}
