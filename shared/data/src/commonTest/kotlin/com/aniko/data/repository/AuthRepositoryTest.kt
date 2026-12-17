package com.aniko.data.repository

import com.aniko.data.api.AuthApi
import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingException
import com.aniko.data.session.FakeSecureTokenStorage
import com.aniko.data.session.SessionState
import com.aniko.data.session.SessionStore
import com.aniko.data.session.UserDataCleaner
import com.aniko.database.store.UserDataStore
import com.aniko.network.AnixJson
import com.russhwolf.settings.MapSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * Смена аккаунта не должна оставлять данные прошлого: очистка идёт при выходе и — для смены
 * аккаунта после протухшей сессии — при входе, причём ДО того, как сессия станет авторизованной
 * (иначе воркер синхронизации успел бы отправить чужую офлайн-очередь под новым токеном).
 */
class AuthRepositoryTest {
    private var profileId = 1L

    private val client =
        HttpClient(
            MockEngine {
                respond(
                    """{ "code": 0, "profile": { "id": $profileId, "login": "user$profileId" }, "profileToken": { "id": 1, "token": "token$profileId" } }""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        ) { install(ContentNegotiation) { json(AnixJson) } }

    private val sessionStore = SessionStore(MapSettings(), FakeSecureTokenStorage())

    /** Записывает состояние сессии в момент каждой очистки. */
    private val sessionStatesAtClear = mutableListOf<SessionState>()
    private val userDataStore =
        object : UserDataStore {
            override suspend fun clearAll() {
                sessionStatesAtClear += sessionStore.sessionState.value
            }
        }

    private val repository =
        AuthRepository(
            authApi = AuthApi(client),
            sessionStore = sessionStore,
            userDataCleaner = UserDataCleaner(MapSettings(), userDataStore, emptyList()),
        )

    @Test
    fun signOut_clearsAccountData() =
        runTest {
            repository.signIn("user1", "password")
            sessionStatesAtClear.clear()

            repository.signOut()

            assertEquals(1, sessionStatesAtClear.size)
        }

    @Test
    fun signIn_otherAccountAfterExpiredSession_clearsBeforeAuthorizing() =
        runTest {
            repository.signIn("user1", "password")
            sessionStore.onUnauthorized(requestToken = "token1")
            sessionStatesAtClear.clear()

            profileId = 2
            repository.signIn("user2", "password")

            assertEquals(1, sessionStatesAtClear.size)
            assertIs<SessionState.Unauthorized>(sessionStatesAtClear.single())
            assertIs<SessionState.Authorized>(sessionStore.sessionState.value)
        }

    @Test
    fun tvPairingCredentials_requireAuthorizedPhone() {
        assertFailsWith<TvPairingException.Unauthorized> { repository.currentTvPairingCredentials() }
    }

    @Test
    fun tvPairingCredentials_returnCurrentAuthorizedSession() =
        runTest {
            repository.signIn("user1", "password")

            val credentials = repository.currentTvPairingCredentials()

            assertEquals("token1", credentials.token)
            assertEquals(1L, credentials.profileId)
        }

    @Test
    fun acceptTvPairingCredentials_clearsPreviousAccountBeforeAuthorizing() =
        runTest {
            repository.signIn("user1", "password")
            sessionStatesAtClear.clear()

            repository.acceptTvPairingCredentials(TvPairingCredentials(token = "paired-token", profileId = 2L))

            assertEquals(1, sessionStatesAtClear.size)
            assertIs<SessionState.Authorized>(sessionStatesAtClear.single())
            assertEquals("paired-token", (sessionStore.sessionState.value as SessionState.Authorized).token)
            assertEquals(2L, sessionStore.profileId())
        }

    @Test
    fun acceptTvPairingCredentials_rejectsBlankTokenAndInvalidProfile() =
        runTest {
            assertFailsWith<TvPairingException.InvalidCredentials> {
                repository.acceptTvPairingCredentials(TvPairingCredentials(token = " ", profileId = 1L))
            }
            assertFailsWith<TvPairingException.InvalidCredentials> {
                repository.acceptTvPairingCredentials(TvPairingCredentials(token = "token", profileId = 0L))
            }
            assertIs<SessionState.Loading>(sessionStore.sessionState.value)
        }
}
