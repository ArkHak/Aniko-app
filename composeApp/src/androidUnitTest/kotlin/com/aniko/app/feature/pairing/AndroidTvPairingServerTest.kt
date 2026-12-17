package com.aniko.app.feature.pairing

import com.aniko.data.api.AuthApi
import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingException
import com.aniko.data.pairing.TvPairingJson
import com.aniko.data.pairing.TvPairingOffer
import com.aniko.data.pairing.TvPairingRequest
import com.aniko.data.pairing.TvPairingResponse
import com.aniko.data.pairing.TvPairingResponseStatus
import com.aniko.data.repository.AuthRepository
import com.aniko.data.session.SecureTokenStorage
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Base64
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Instant

/** Реальные ServerSocket/Socket на JVM: проверяется весь transport, а не только crypto round-trip. */
class AndroidTvPairingServerTest {
    private val clock = MutablePairingClock()
    private val credentials = TvPairingCredentials(token = "paired-secret-token", profileId = 77L)
    private lateinit var server: AndroidTvPairingServer
    private lateinit var sessionStore: SessionStore
    private var accepted = CompletableDeferred<Unit>()
    private val client = AndroidTvPairingClient(Dispatchers.IO)

    @AfterTest
    fun tearDown() {
        if (this::server.isInitialized) server.stop()
    }

    @Test
    fun confirm_savesSessionAndStopsAgainstReplay() =
        runTest {
            val offer = startServer()

            client.confirm(offer, credentials)
            withTimeout(2_000L) { accepted.await() }

            val state = sessionStore.sessionState.value
            assertIs<SessionState.Authorized>(state)
            assertEquals(credentials.token, state.token)
            assertEquals(credentials.profileId, sessionStore.profileId())
            assertFailsWith<TvPairingException.Network> { client.confirm(offer, credentials) }
        }

    @Test
    fun wrongKey_isRejectedWithoutConsumingSession() =
        runTest {
            val offer = startServer()
            val wrongOffer = offer.copy(key = AndroidTvPairingCrypto.encode(ByteArray(TvPairingOffer.KEY_BYTES) { 9 }))

            assertFailsWith<TvPairingException.Rejected> { client.confirm(wrongOffer, credentials) }
            assertIs<SessionState.Loading>(sessionStore.sessionState.value)

            client.confirm(offer, credentials)
            assertIs<SessionState.Authorized>(sessionStore.sessionState.value)
        }

    @Test
    fun corruptedCiphertext_isRejectedAndValidRequestStillWorks() =
        runTest {
            val offer = startServer()
            val request = AndroidTvPairingCrypto.encrypt(offer, credentials)
            val encrypted = Base64.getUrlDecoder().decode(request.ciphertext)
            encrypted[0] = (encrypted[0].toInt() xor 1).toByte()
            val corrupted =
                request.copy(ciphertext = Base64.getUrlEncoder().withoutPadding().encodeToString(encrypted))

            val response: TvPairingResponse = send(offer, corrupted)
            assertEquals(TvPairingResponseStatus.INVALID_REQUEST, response.status)
            client.confirm(offer, credentials)
            assertIs<SessionState.Authorized>(sessionStore.sessionState.value)
        }

    @Test
    fun expiredOffer_isRejected() =
        runTest {
            val offer = startServer()
            clock.nowMs += TvPairingOffer.SESSION_TTL_MS

            assertFailsWith<TvPairingException.Expired> { client.confirm(offer, credentials) }
            assertIs<SessionState.Loading>(sessionStore.sessionState.value)
        }

    @Test
    fun refresh_invalidatesOldOffer() =
        runTest {
            val oldOffer = startServer()
            val newOffer = startServer()

            assertFailsWith<TvPairingException.Network> { client.confirm(oldOffer, credentials) }
            client.confirm(newOffer, credentials)
            assertIs<SessionState.Authorized>(sessionStore.sessionState.value)
        }

    @Test
    fun stop_closesListeningPort() =
        runTest {
            val offer = startServer()
            server.stop()

            assertFailsWith<TvPairingException.Network> { client.confirm(offer, credentials) }
            assertIs<SessionState.Loading>(sessionStore.sessionState.value)
        }

    private suspend fun startServer(): TvPairingOffer {
        if (this::server.isInitialized) server.stop()
        sessionStore = SessionStore(MapSettings(), InMemorySecureTokenStorage())
        val repository =
            AuthRepository(
                authApi = AuthApi(unusedHttpClient()),
                sessionStore = sessionStore,
                userDataCleaner =
                    UserDataCleaner(
                        MapSettings(),
                        object : UserDataStore {
                            override suspend fun clearAll() = Unit
                        },
                        emptyList(),
                    ),
            )
        server = AndroidTvPairingServer(repository, Dispatchers.IO, clock)
        accepted = CompletableDeferred()
        return server.start(onAccepted = { accepted.complete(Unit) }, onError = {})
    }

    private fun send(
        offer: TvPairingOffer,
        request: TvPairingRequest,
    ): TvPairingResponse =
        Socket().use { socket ->
            socket.connect(InetSocketAddress(offer.host, offer.port), TvPairingSocketCodec.TIMEOUT_MS)
            socket.soTimeout = TvPairingSocketCodec.TIMEOUT_MS
            TvPairingSocketCodec.write(
                socket.getOutputStream(),
                TvPairingJson.encodeToString(TvPairingRequest.serializer(), request),
            )
            TvPairingJson.decodeFromString(
                TvPairingResponse.serializer(),
                TvPairingSocketCodec.read(socket.getInputStream()),
            )
        }
}

private class MutablePairingClock : Clock {
    var nowMs = 1_000_000L

    override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
}

private class InMemorySecureTokenStorage : SecureTokenStorage {
    private var token: String? = null

    override suspend fun get(): String? = token

    override suspend fun set(token: String) {
        this.token = token
    }

    override suspend fun clear() {
        token = null
    }
}

private fun unusedHttpClient(): HttpClient =
    HttpClient(
        MockEngine {
            respond(
                """{"code":1}""",
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        },
    ) {
        install(ContentNegotiation) { json(AnixJson) }
    }
