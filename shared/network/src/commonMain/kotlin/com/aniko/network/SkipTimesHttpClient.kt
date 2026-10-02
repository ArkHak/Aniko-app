package com.aniko.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent

/**
 * Koin-qualifier отдельного `HttpClient` для таймкодов опенинга/эндинга (см. [createSkipTimesHttpClient]).
 */
const val SKIP_TIMES_HTTP_CLIENT_QUALIFIER: String = "skipTimesHttpClient"

/**
 * HTTP-клиент для P17.T1 «Пропуск опенинга/эндинга»: поиск тайтла в Shikimori (сопоставление с
 * MAL id) и таймкоды AniSkip.
 *
 * «Голый» по той же причине, что [createGeoHttpClient]/[createUpdateHttpClient]: токен сессии
 * Anixart не должен уходить на сторонние хосты. `ContentNegotiation` не ставится — ответы
 * разбираются вызывающей стороной через `Json` по `bodyAsText()`.
 *
 * `expectSuccess = true`: AniSkip отвечает 404, когда таймкодов для серии нет — это штатный
 * исход, его превращает в «пусто» вызывающая сторона. Таймауты короткие: пропуск — необязательная
 * надстройка над воспроизведением, ждать её дольше нескольких секунд незачем. User-Agent обязателен
 * для Shikimori (без него API отвечает отказом).
 */
fun createSkipTimesHttpClient(): HttpClient =
    createPlatformHttpClient {
        expectSuccess = true
        install(HttpTimeout) {
            connectTimeoutMillis = SKIP_TIMES_TIMEOUT_MILLIS
            socketTimeoutMillis = SKIP_TIMES_TIMEOUT_MILLIS
            requestTimeoutMillis = SKIP_TIMES_TIMEOUT_MILLIS
        }
        install(UserAgent) { agent = SKIP_TIMES_USER_AGENT }
    }

private const val SKIP_TIMES_TIMEOUT_MILLIS = 8_000L
private const val SKIP_TIMES_USER_AGENT = "Aniko"
