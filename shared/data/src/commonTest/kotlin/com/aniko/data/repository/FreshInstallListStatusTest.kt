package com.aniko.data.repository

import com.aniko.data.api.FilterApi
import com.aniko.data.api.ReleaseApi
import com.aniko.data.api.ReleaseStreamingPlatformApi
import com.aniko.data.api.ScheduleApi
import com.aniko.data.api.SearchApi
import com.aniko.data.cache.FakeClock
import com.aniko.data.cache.FakeReleaseCacheStore
import com.aniko.data.cache.FakeReleaseListStore
import com.aniko.data.sync.FakeListMembershipStore
import com.aniko.model.ListStatus
import com.aniko.network.AnixJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * Регрессия гонки статуса списка на чистой базе (найдено вживую 2026-10-15): расписание не знает
 * статуса пользователя (`profile_list_status: null`) и первым заводит строку членства, а карточка
 * релиза позже приносит настоящий статус. Раньше `initFromServer` был `INSERT OR IGNORE`, и карточка
 * тайтла из «Смотрю» показывала «В список», пока не откроешь «Мои списки».
 */
class FreshInstallListStatusTest {
    private val releaseId = 8013036

    private fun releaseJson(profileListStatus: String): String =
        """
        {
            "id": $releaseId,
            "title_ru": "Чёрный факел",
            "title_original": "Black Torch",
            "image": "https://s.anixmirai.com/poster/torch.jpg",
            "description": null,
            "year": "2026",
            "episodes_total": 12,
            "episodes_released": 3,
            "grade": 7.5,
            "status": { "id": 1, "name": "Онгоинг" },
            "genres": "Экшен",
            "profile_list_status": $profileListStatus,
            "is_favorite": false
        }
        """.trimIndent()

    private var releaseStatusJson = "${ListStatus.WATCHING.apiValue}"
    private val releaseRequests = mutableListOf<String>()

    private val client =
        HttpClient(
            MockEngine { request ->
                val body =
                    when (request.url.encodedPath) {
                        "/schedule" ->
                            """
                            {
                                "code": 0,
                                "monday": [${releaseJson("null")}],
                                "tuesday": [], "wednesday": [], "thursday": [],
                                "friday": [], "saturday": [], "sunday": []
                            }
                            """.trimIndent()
                        "/release/$releaseId" -> {
                            releaseRequests += request.url.encodedPath
                            """{ "code": 0, "release": ${releaseJson(releaseStatusJson)} }"""
                        }
                        else -> error("Unexpected path: ${request.url.encodedPath}")
                    }
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ) { install(ContentNegotiation) { json(AnixJson) } }

    private val clock = FakeClock(Instant.fromEpochMilliseconds(0))
    private val releaseCacheStore = FakeReleaseCacheStore()
    private val releaseListStore = FakeReleaseListStore()
    private val membership = FakeListMembershipStore()

    private val scheduleRepository =
        ScheduleRepository(ScheduleApi(client), releaseCacheStore, releaseListStore, membership, clock)

    private val releaseRepository =
        ReleaseRepository(
            releaseApi = ReleaseApi(client),
            searchApi = SearchApi(client),
            filterApi = FilterApi(client),
            releaseStreamingPlatformApi = ReleaseStreamingPlatformApi(client),
            releaseCacheStore = releaseCacheStore,
            releaseListStore = releaseListStore,
            listMembershipStore = membership,
            clock = clock,
        )

    @Test
    fun scheduleWithoutStatus_thenReleaseCard_showsServerStatus() =
        runTest {
            scheduleRepository.observeSchedule().toList()
            assertEquals(null, membership.observeStatus(releaseId).first())

            // Кэш релиза свежий (расписание только что его положило) — карточка всё равно обязана
            // сходить в сеть: статус пользователя в кэше неизвестен (найдено вживую на iOS).
            releaseRepository.observeRelease(releaseId).toList()

            assertEquals(1, releaseRequests.size)
            assertEquals(ListStatus.WATCHING, membership.observeStatus(releaseId).first())
        }

    @Test
    fun releaseCard_serverSaysNotInList_isRememberedAndNotRefetchedWhileFresh() =
        runTest {
            releaseStatusJson = "null"
            scheduleRepository.observeSchedule().toList()

            releaseRepository.observeRelease(releaseId).toList()
            releaseRepository.observeRelease(releaseId).toList()

            // Пустой ответ карточки — тоже знание («ни в одном списке»): второй показ берёт кэш.
            assertEquals(1, releaseRequests.size)
            assertEquals(true, membership.isStatusKnown(releaseId))
            assertEquals(null, membership.observeStatus(releaseId).first())
        }

    @Test
    fun releaseCard_localEditPending_isNotOverwrittenByCard() =
        runTest {
            scheduleRepository.observeSchedule().toList()
            membership.setStatus(releaseId, ListStatus.PLANNED, Instant.fromEpochMilliseconds(1))

            releaseRepository.observeRelease(releaseId).toList()

            // Статус известен (локальная правка) — карточка при свежем кэше в сеть не идёт и не
            // перетирает правку.
            assertEquals(0, releaseRequests.size)
            assertEquals(ListStatus.PLANNED, membership.observeStatus(releaseId).first())
        }
}
