package com.aniko.app.feature.pairing

import androidx.lifecycle.viewModelScope
import com.aniko.data.api.AuthApi
import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingException
import com.aniko.data.pairing.TvPairingOffer
import com.aniko.data.repository.AuthRepository
import com.aniko.data.session.SecureTokenStorage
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

/** Сканирование никогда не отправляет credentials само; ошибки не ломают явный retry/rescan. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneTvPairingViewModelTest {
    private val viewModels = mutableListOf<PhoneTvPairingViewModel>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @AfterTest
    fun tearDown() {
        viewModels.forEach { it.viewModelScope.cancel() }
        viewModels.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun scannedOffer_waitsForExplicitConfirmation() =
        runTest {
            val client = RecordingPairingClient()
            val clock = MutablePhonePairingClock()
            val viewModel = createViewModel(client = client, clock = clock)
            val offer = testPhoneOffer(clock)

            viewModel.dispatch(PhoneTvPairingIntent.QrScanned(offer.encode()))

            assertEquals(PhoneTvPairingStage.CONFIRMATION, viewModel.state.value.stage)
            assertEquals(0, client.attempts.size)

            viewModel.dispatch(PhoneTvPairingIntent.Confirm)

            assertEquals(PhoneTvPairingStage.SUCCESS, viewModel.state.value.stage)
            assertEquals(1, client.attempts.size)
            val attempt = client.attempts.single()
            assertEquals(PHONE_TOKEN, attempt.credentials.token)
            assertEquals(PHONE_PROFILE_ID, attempt.credentials.profileId)

            viewModel.dispatch(PhoneTvPairingIntent.Confirm)
            assertEquals(1, client.attempts.size)
        }

    @Test
    fun invalidQr_canBeClearedByRescan() =
        runTest {
            val client = RecordingPairingClient()
            val viewModel = createViewModel(client = client, clock = MutablePhonePairingClock())

            viewModel.dispatch(PhoneTvPairingIntent.QrScanned("https://example.com/not-aniko"))
            assertEquals(PhoneTvPairingStage.ERROR, viewModel.state.value.stage)
            assertEquals(PhoneTvPairingError.INVALID_QR, viewModel.state.value.error)

            viewModel.dispatch(PhoneTvPairingIntent.Rescan)
            assertEquals(PhoneTvPairingStage.SCANNING, viewModel.state.value.stage)
            assertNull(viewModel.state.value.offer)
            assertNull(viewModel.state.value.error)
            assertEquals(0, client.attempts.size)
        }

    @Test
    fun networkError_retriesWithoutScanningAgain() =
        runTest {
            val client = RecordingPairingClient().apply { failures += TvPairingException.Network }
            val clock = MutablePhonePairingClock()
            val viewModel = createViewModel(client = client, clock = clock)
            val offer = testPhoneOffer(clock)
            viewModel.dispatch(PhoneTvPairingIntent.QrScanned(offer.encode()))

            viewModel.dispatch(PhoneTvPairingIntent.Confirm)

            assertEquals(PhoneTvPairingStage.ERROR, viewModel.state.value.stage)
            assertEquals(PhoneTvPairingError.NETWORK, viewModel.state.value.error)
            assertEquals(offer, viewModel.state.value.offer)

            viewModel.dispatch(PhoneTvPairingIntent.Confirm)

            assertEquals(PhoneTvPairingStage.SUCCESS, viewModel.state.value.stage)
            assertEquals(2, client.attempts.size)
            assertEquals(listOf(offer, offer), client.attempts.map { it.offer })
        }

    @Test
    fun expiredOffer_isNotSent() =
        runTest {
            val client = RecordingPairingClient()
            val clock = MutablePhonePairingClock()
            val viewModel = createViewModel(client = client, clock = clock)
            viewModel.dispatch(PhoneTvPairingIntent.QrScanned(testPhoneOffer(clock).encode()))
            clock.nowMs += TvPairingOffer.SESSION_TTL_MS

            viewModel.dispatch(PhoneTvPairingIntent.Confirm)

            assertEquals(PhoneTvPairingStage.ERROR, viewModel.state.value.stage)
            assertEquals(PhoneTvPairingError.EXPIRED, viewModel.state.value.error)
            assertEquals(0, client.attempts.size)
        }

    @Test
    fun unauthorizedPhone_doesNotCallClient() =
        runTest {
            val client = RecordingPairingClient()
            val clock = MutablePhonePairingClock()
            val viewModel = createViewModel(client = client, clock = clock, authorized = false)
            viewModel.dispatch(PhoneTvPairingIntent.QrScanned(testPhoneOffer(clock).encode()))

            viewModel.dispatch(PhoneTvPairingIntent.Confirm)

            assertEquals(PhoneTvPairingStage.ERROR, viewModel.state.value.stage)
            assertEquals(PhoneTvPairingError.UNAUTHORIZED, viewModel.state.value.error)
            assertEquals(0, client.attempts.size)
        }

    private suspend fun createViewModel(
        client: TvPairingClient,
        clock: Clock,
        authorized: Boolean = true,
    ): PhoneTvPairingViewModel {
        val sessionStore = SessionStore(MapSettings(), PhonePairingSecureTokenStorage())
        if (authorized) sessionStore.save(PHONE_TOKEN, PHONE_PROFILE_ID)
        val repository =
            AuthRepository(
                authApi = AuthApi(unusedPhoneHttpClient()),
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
        return PhoneTvPairingViewModel(repository, client, clock).also(viewModels::add)
    }

    private companion object {
        const val PHONE_TOKEN = "phone-pairing-token"
        const val PHONE_PROFILE_ID = 77L
    }
}

private class RecordingPairingClient : TvPairingClient {
    data class Attempt(
        val offer: TvPairingOffer,
        val credentials: TvPairingCredentials,
    )

    val attempts = mutableListOf<Attempt>()
    val failures = mutableListOf<TvPairingException>()

    override suspend fun confirm(
        offer: TvPairingOffer,
        credentials: TvPairingCredentials,
    ) {
        attempts += Attempt(offer, credentials)
        if (failures.isNotEmpty()) throw failures.removeAt(0)
    }
}

private class MutablePhonePairingClock : Clock {
    var nowMs = 1_000_000L

    override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
}

private fun testPhoneOffer(clock: MutablePhonePairingClock): TvPairingOffer =
    TvPairingOffer(
        host = "127.0.0.1",
        port = 12_345,
        sessionId = AndroidTvPairingCrypto.encode(ByteArray(TvPairingOffer.SESSION_ID_BYTES) { 1 }),
        key = AndroidTvPairingCrypto.encode(ByteArray(TvPairingOffer.KEY_BYTES) { 2 }),
        expiresAtEpochMs = clock.nowMs + TvPairingOffer.SESSION_TTL_MS,
        confirmationCode = "123456",
    )

private class PhonePairingSecureTokenStorage : SecureTokenStorage {
    private var token: String? = null

    override suspend fun get(): String? = token

    override suspend fun set(token: String) {
        this.token = token
    }

    override suspend fun clear() {
        token = null
    }
}

private fun unusedPhoneHttpClient(): HttpClient =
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
