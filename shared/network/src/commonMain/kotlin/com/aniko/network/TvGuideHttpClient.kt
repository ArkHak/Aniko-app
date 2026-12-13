package com.aniko.network

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent

/** Koin-qualifier клиента общедоступной телепрограммы deep. */
const val TV_GUIDE_HTTP_CLIENT_QUALIFIER: String = "tvGuideHttpClient"

/**
 * Отдельный клиент EPG deep: только публичные метаданные расписания, без токена Anixart, cookie и
 * обращений к защищённому видеопотоку. JSON разбирает вызывающая сторона через `bodyAsText()`.
 */
fun createTvGuideHttpClient(): HttpClient =
    createPlatformHttpClient {
        expectSuccess = true
        install(HttpTimeout) {
            connectTimeoutMillis = TV_GUIDE_TIMEOUT_MILLIS
            socketTimeoutMillis = TV_GUIDE_TIMEOUT_MILLIS
            requestTimeoutMillis = TV_GUIDE_TIMEOUT_MILLIS
        }
        install(UserAgent) { agent = TV_GUIDE_USER_AGENT }
    }

private const val TV_GUIDE_TIMEOUT_MILLIS = 8_000L
private const val TV_GUIDE_USER_AGENT = "Aniko-TV-Guide"
