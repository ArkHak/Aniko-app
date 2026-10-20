package com.aniko.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Реакция продового клиента ([configureAnixClient] поверх `MockEngine`) на 401/403: когда сессию
 * сбрасывать, а когда нет. P18.T23 — раньше сброс шёл на любой 401/403: страница антибота
 * ddos-guard (403 HTML) разлогинивала, а поздний ответ запроса со старым токеном стирал только что
 * выданную сессию (сверку токена делает уже `SessionStore`, здесь — что токен запроса доходит).
 */
class SessionInvalidationHttpTest {
    private val silentLogger =
        object : Logger {
            override fun log(message: String) = Unit
        }

    private class SessionInvalidatorSpy : SessionInvalidator {
        val tokens = mutableListOf<String>()

        override suspend fun onUnauthorized(requestToken: String) {
            tokens += requestToken
        }
    }

    /** Один запрос [path] с токеном [token]; ответ — [status] с телом [contentType]. */
    private suspend fun request(
        path: String,
        status: HttpStatusCode,
        contentType: ContentType,
        token: String? = TOKEN,
    ): Pair<SessionInvalidatorSpy, Int> {
        val spy = SessionInvalidatorSpy()
        var requests = 0
        val httpClient =
            HttpClient(
                MockEngine {
                    requests++
                    respond("{}", status, headersOf(HttpHeaders.ContentType, contentType.toString()))
                },
            ) {
                configureAnixClient(ApiConfig(), TokenProvider { token }, spy, AnixJson, silentLogger)
            }
        try {
            assertTrue(runCatching { httpClient.get(path) }.isFailure, "Исключение ответа пробрасывается дальше")
        } finally {
            httpClient.close()
        }
        return spy to requests
    }

    @Test
    fun http401_invalidatesWithRequestToken_withoutRetry() =
        runTest {
            val (spy, requests) = request("profile/1", HttpStatusCode.Unauthorized, ContentType.Application.Json)

            assertEquals(listOf(TOKEN), spy.tokens)
            assertEquals(1, requests, "Запрос не повторяется")
        }

    @Test
    fun http403Json_invalidates() =
        runTest {
            val (spy, _) = request("profile/1", HttpStatusCode.Forbidden, ContentType.Application.Json)

            assertEquals(listOf(TOKEN), spy.tokens)
        }

    @Test
    fun http403Html_fromDdosGuard_keepsSession() =
        runTest {
            val (spy, _) = request("profile/1", HttpStatusCode.Forbidden, ContentType.Text.Html)

            assertFalse(spy.tokens.isNotEmpty(), "Страница антибота — не протухание сессии")
        }

    @Test
    fun http401OnAuthPath_keepsSession() =
        runTest {
            val (spy, _) = request("auth/signIn", HttpStatusCode.Unauthorized, ContentType.Application.Json)

            assertEquals(emptyList(), spy.tokens)
        }

    @Test
    fun http401WithoutToken_keepsSession() =
        runTest {
            val (spy, _) = request("profile/1", HttpStatusCode.Unauthorized, ContentType.Application.Json, token = null)

            assertEquals(emptyList(), spy.tokens)
        }

    private companion object {
        const val TOKEN = "session-token-1"
    }
}
