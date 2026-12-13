package com.aniko.data.tv

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class TvGuideApiTest {
    @Test
    fun `guide parses public deep epg and sends requested range`() =
        runTest {
            var requestedPath: String? = null
            var from: String? = null
            var to: String? = null
            val engine =
                MockEngine { request ->
                    requestedPath = request.url.encodedPath
                    from = request.url.parameters["from"]
                    to = request.url.parameters["to"]
                    respond(
                        content =
                            """
                            {"programmes":[{
                              "start":"2026-12-13T12:59:27Z",
                              "end":"2026-12-13T13:23:08Z",
                              "title":"Topotoon title",
                              "subtitle":"Сезон 1, эпизод 7",
                              "ageRating":"16+",
                              "ignored":"future field"
                            }]}
                            """.trimIndent(),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val api = PublicTvGuideApi(HttpClient(engine))

            val programs = api.guide("topotoon", fromEpochSeconds = 100, toEpochSeconds = 200)

            assertEquals("/api/v1/tv/live/channels/topotoon/epg", requestedPath)
            assertEquals("100", from)
            assertEquals("200", to)
            assertEquals(1, programs.size)
            val program = programs.single()
            assertEquals(Instant.parse("2026-12-13T12:59:27Z"), program.start)
            assertEquals(Instant.parse("2026-12-13T13:23:08Z"), program.end)
            assertEquals("Topotoon title", program.title)
            assertEquals("Сезон 1, эпизод 7", program.subtitle)
            assertEquals("16+", program.ageRating)
        }
}
