package com.aniko.data.skiptimes

import com.aniko.model.SkipSegment
import com.aniko.model.SkipSegmentKind
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class SkipTimesRepositoryTest {
    @Test
    fun resolvesMalIdOnceAndCachesIt() =
        runTest {
            val api = FakeApi()
            val repo = SkipTimesRepository(api, MapSettings(), FixedClock(NOW_MS))

            assertEquals(listOf(OP), repo.segments(RELEASE_ID, TITLE, 2023, 28, episode = 1))
            assertEquals(listOf(OP), repo.segments(RELEASE_ID, TITLE, 2023, 28, episode = 2))

            assertEquals(1, api.searchCalls)
            assertEquals(listOf(MAL_ID to 1, MAL_ID to 2), api.skipCalls)
        }

    @Test
    fun episodeSegmentsAreCachedInMemory() =
        runTest {
            val api = FakeApi()
            val repo = SkipTimesRepository(api, MapSettings(), FixedClock(NOW_MS))

            repo.segments(RELEASE_ID, TITLE, 2023, 28, episode = 1)
            repo.segments(RELEASE_ID, TITLE, 2023, 28, episode = 1)

            assertEquals(1, api.skipCalls.size)
        }

    @Test
    fun notFoundIsRememberedForTtlThenRetried() =
        runTest {
            val settings = MapSettings()
            val api = FakeApi(candidates = emptyList())

            SkipTimesRepository(api, settings, FixedClock(NOW_MS)).segments(RELEASE_ID, TITLE, 2023, 28, 1)
            SkipTimesRepository(api, settings, FixedClock(NOW_MS + 1_000)).segments(RELEASE_ID, TITLE, 2023, 28, 1)
            assertEquals(1, api.searchCalls)

            val afterTtl = NOW_MS + SkipTimesRepository.NOT_FOUND_TTL_MILLIS + 1
            SkipTimesRepository(api, settings, FixedClock(afterTtl)).segments(RELEASE_ID, TITLE, 2023, 28, 1)
            assertEquals(2, api.searchCalls)
        }

    @Test
    fun foundIdIsRevalidatedAfterTtl() =
        runTest {
            val settings = MapSettings()
            val api = FakeApi()

            SkipTimesRepository(api, settings, FixedClock(NOW_MS)).segments(RELEASE_ID, TITLE, 2023, 28, 1)
            val beforeTtl = NOW_MS + SkipTimesRepository.FOUND_TTL_MILLIS - 1
            SkipTimesRepository(api, settings, FixedClock(beforeTtl)).segments(RELEASE_ID, TITLE, 2023, 28, 2)
            assertEquals(1, api.searchCalls)

            val afterTtl = NOW_MS + SkipTimesRepository.FOUND_TTL_MILLIS + 1
            SkipTimesRepository(api, settings, FixedClock(afterTtl)).segments(RELEASE_ID, TITLE, 2023, 28, 3)
            assertEquals(2, api.searchCalls)
        }

    @Test
    fun legacyEntryWithoutMatcherVersionIsRevalidatedImmediately() =
        runTest {
            // Запись старой сборки: неверный id, без версии сопоставления, проверен «только что».
            val settings = MapSettings()
            settings.putInt(SkipTimesRepository.malIdKey(RELEASE_ID), WRONG_MAL_ID)
            settings.putLong(SkipTimesRepository.checkedAtKey(RELEASE_ID), NOW_MS)
            val api = FakeApi()

            SkipTimesRepository(api, settings, FixedClock(NOW_MS + 1_000)).segments(RELEASE_ID, TITLE, 2023, 28, 1)

            assertEquals(1, api.searchCalls)
            assertEquals(listOf(MAL_ID to 1), api.skipCalls)
            assertEquals(MAL_ID, settings.getIntOrNull(SkipTimesRepository.malIdKey(RELEASE_ID)))
            assertEquals(
                SkipTimesRepository.MATCHER_VERSION,
                settings.getIntOrNull(SkipTimesRepository.matcherVersionKey(RELEASE_ID)),
            )
        }

    @Test
    fun networkFailureDuringRevalidationKeepsStoredId() =
        runTest {
            val settings = MapSettings()
            SkipTimesRepository(FakeApi(), settings, FixedClock(NOW_MS)).segments(RELEASE_ID, TITLE, 2023, 28, 1)
            val failing = FakeApi(searchFails = true)

            val afterTtl = NOW_MS + SkipTimesRepository.FOUND_TTL_MILLIS + 1
            val result = SkipTimesRepository(failing, settings, FixedClock(afterTtl)).segments(RELEASE_ID, TITLE, 2023, 28, 1)

            assertEquals(listOf(OP), result)
            assertEquals(listOf(MAL_ID to 1), failing.skipCalls)
            // Прежняя отметка проверки не сдвинута — следующая серия попробует перепроверить снова.
            assertEquals(NOW_MS, settings.getLongOrNull(SkipTimesRepository.checkedAtKey(RELEASE_ID)))
        }

    @Test
    fun networkFailureDuringRevalidationDoesNotUseLegacyId() =
        runTest {
            val settings = MapSettings()
            settings.putInt(SkipTimesRepository.malIdKey(RELEASE_ID), WRONG_MAL_ID)
            settings.putLong(SkipTimesRepository.checkedAtKey(RELEASE_ID), NOW_MS)
            val failing = FakeApi(searchFails = true)

            val result = SkipTimesRepository(failing, settings, FixedClock(NOW_MS + 1_000)).segments(RELEASE_ID, TITLE, 2023, 28, 1)

            assertTrue(result.isEmpty())
            assertTrue(failing.skipCalls.isEmpty())
            assertEquals(WRONG_MAL_ID, settings.getIntOrNull(SkipTimesRepository.malIdKey(RELEASE_ID)))
        }

    @Test
    fun networkFailureIsFailOpenAndNotPersisted() =
        runTest {
            val settings = MapSettings()
            val failing = FakeApi(searchFails = true)

            val result = SkipTimesRepository(failing, settings, FixedClock(NOW_MS)).segments(RELEASE_ID, TITLE, 2023, 28, 1)

            assertTrue(result.isEmpty())
            assertTrue(settings.keys.isEmpty())
        }

    @Test
    fun missingOriginalTitleSkipsLookup() =
        runTest {
            val api = FakeApi()
            val result = SkipTimesRepository(api, MapSettings(), FixedClock(NOW_MS)).segments(RELEASE_ID, null, 2023, 28, 1)

            assertTrue(result.isEmpty())
            assertEquals(0, api.searchCalls)
        }

    @Test
    fun keepsOneSegmentPerKindSortedByStart() =
        runTest {
            val duplicateOp = OP.copy(startMs = 5_000, endMs = 95_000)
            val api = FakeApi(segments = listOf(ED, OP, duplicateOp))
            val result = SkipTimesRepository(api, MapSettings(), FixedClock(NOW_MS)).segments(RELEASE_ID, TITLE, 2023, 28, 1)

            assertEquals(listOf(OP, ED), result)
        }

    @Test
    fun publicApiParsesAniSkipResponse() =
        runTest {
            val body =
                """
                {"found":true,"results":[
                  {"interval":{"startTime":3.2,"endTime":93.0},"skipType":"op","skipId":"a","episodeLength":1500.1},
                  {"interval":{"startTime":1417.0,"endTime":1507.5},"skipType":"ed","skipId":"b","episodeLength":1500.1},
                  {"interval":{"startTime":10.0,"endTime":20.0},"skipType":"recap","skipId":"c","episodeLength":1500.1}
                ],"message":"Successfully found skip times","statusCode":200}
                """.trimIndent()
            val api = PublicSkipTimesApi(client(HttpStatusCode.OK, body))

            assertEquals(
                listOf(
                    SkipSegment(SkipSegmentKind.OPENING, 3_200, 93_000, 1_500_100),
                    SkipSegment(SkipSegmentKind.ENDING, 1_417_000, 1_507_500, 1_500_100),
                ),
                api.skipTimes(MAL_ID, 1),
            )
        }

    @Test
    fun publicApiTreats404AsNoSkipTimes() =
        runTest {
            val body = """{"found":false,"results":[],"message":"No episode found","statusCode":404}"""
            val api = PublicSkipTimesApi(client(HttpStatusCode.NotFound, body))

            assertTrue(api.skipTimes(MAL_ID, 1).isEmpty())
        }

    private fun client(
        status: HttpStatusCode,
        body: String,
    ) = HttpClient(
        MockEngine { respond(body, status, headersOf("Content-Type", "application/json")) },
    ) { expectSuccess = true }

    private class FakeApi(
        private val candidates: List<ShikimoriAnimeDto> = listOf(ShikimoriAnimeDto(MAL_ID, TITLE, "2023-09-29", 28)),
        private val segments: List<SkipSegment> = listOf(OP),
        private val searchFails: Boolean = false,
    ) : SkipTimesApi {
        var searchCalls = 0
        val skipCalls = mutableListOf<Pair<Int, Int>>()

        override suspend fun searchAnime(query: String): List<ShikimoriAnimeDto> {
            searchCalls++
            if (searchFails) error("network down")
            return candidates
        }

        override suspend fun skipTimes(
            malId: Int,
            episode: Int,
        ): List<SkipSegment> {
            skipCalls += malId to episode
            return segments
        }
    }

    private class FixedClock(
        private val nowMs: Long,
    ) : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
    }

    private companion object {
        const val RELEASE_ID = 186
        const val MAL_ID = 52991
        const val WRONG_MAL_ID = 56885
        const val TITLE = "Sousou no Frieren"
        const val NOW_MS = 1_800_000_000_000L
        val OP = SkipSegment(SkipSegmentKind.OPENING, 3_000, 93_000)
        val ED = SkipSegment(SkipSegmentKind.ENDING, 1_417_000, 1_507_000)
    }
}
