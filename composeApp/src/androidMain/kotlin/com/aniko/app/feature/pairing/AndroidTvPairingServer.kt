package com.aniko.app.feature.pairing

import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingException
import com.aniko.data.pairing.TvPairingJson
import com.aniko.data.pairing.TvPairingOffer
import com.aniko.data.pairing.TvPairingRequest
import com.aniko.data.pairing.TvPairingResponse
import com.aniko.data.pairing.TvPairingResponseStatus
import com.aniko.data.pairing.TvPairingSession
import com.aniko.data.pairing.TvPairingSessionValidation
import com.aniko.data.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import kotlin.time.Clock

/** Одноразовый локальный TCP-сервер TV. Не использует HTTP, NSD, location или глобальный cleartext flag. */
class AndroidTvPairingServer(
    private val authRepository: AuthRepository,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: Clock,
) : TvPairingServer {
    private val lock = Any()
    private var serverSocket: ServerSocket? = null
    private var activeSocket: Socket? = null
    private var session: TvPairingSession? = null
    private var scope: CoroutineScope? = null

    override suspend fun start(
        onAccepted: () -> Unit,
        onError: (TvPairingException) -> Unit,
    ): TvPairingOffer =
        withContext(ioDispatcher) {
            stop()
            val host = localIpv4Address() ?: throw TvPairingException.Network
            val socket =
                try {
                    ServerSocket(0, BACKLOG, InetAddress.getByName(WILDCARD_ADDRESS))
                } catch (_: IOException) {
                    throw TvPairingException.Network
                }
            val offer =
                TvPairingOffer(
                    host = host,
                    port = socket.localPort,
                    sessionId =
                        AndroidTvPairingCrypto.encode(
                            AndroidTvPairingCrypto.randomBytes(TvPairingOffer.SESSION_ID_BYTES),
                        ),
                    key = AndroidTvPairingCrypto.encode(AndroidTvPairingCrypto.randomBytes(TvPairingOffer.KEY_BYTES)),
                    expiresAtEpochMs = clock.now().toEpochMilliseconds() + TvPairingOffer.SESSION_TTL_MS,
                    confirmationCode = AndroidTvPairingCrypto.confirmationCode(),
                )
            val newSession = TvPairingSession(offer)
            val newScope = CoroutineScope(SupervisorJob() + ioDispatcher)
            synchronized(lock) {
                serverSocket = socket
                session = newSession
                scope = newScope
            }
            newScope.launch { acceptLoop(socket, newSession, onAccepted, onError) }
            offer
        }

    override fun stop() {
        val oldSocket: ServerSocket?
        val oldActiveSocket: Socket?
        val oldScope: CoroutineScope?
        synchronized(lock) {
            oldSocket = serverSocket
            oldActiveSocket = activeSocket
            oldScope = scope
            serverSocket = null
            activeSocket = null
            session = null
            scope = null
        }
        oldActiveSocket.closeQuietly()
        oldSocket.closeQuietly()
        oldScope?.cancel()
    }

    @Suppress("TooGenericExceptionCaught") // Падение accept-loop превращается в экран ошибки без секретов в логах.
    private suspend fun acceptLoop(
        socket: ServerSocket,
        currentSession: TvPairingSession,
        onAccepted: () -> Unit,
        onError: (TvPairingException) -> Unit,
    ) {
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                val client = socket.accept()
                synchronized(lock) {
                    if (serverSocket === socket) activeSocket = client
                }
                val accepted = handleClientSafely(client, currentSession)
                client.closeQuietly()
                synchronized(lock) {
                    if (activeSocket === client) activeSocket = null
                }
                if (accepted && isCurrent(socket, currentSession)) {
                    stop()
                    onAccepted()
                    return
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (isCurrent(socket, currentSession)) onError(TvPairingException.Network)
        }
    }

    @Suppress("TooGenericExceptionCaught") // Один повреждённый/оборванный клиент не должен останавливать QR-сессию.
    private suspend fun handleClientSafely(
        client: Socket,
        currentSession: TvPairingSession,
    ): Boolean =
        try {
            client.soTimeout = TvPairingSocketCodec.TIMEOUT_MS
            handleClient(client, currentSession)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }

    private suspend fun handleClient(
        client: Socket,
        currentSession: TvPairingSession,
    ): Boolean {
        val request = readRequest(client)
        val status =
            if (request == null || request.version != TvPairingOffer.PROTOCOL_VERSION) {
                TvPairingResponseStatus.INVALID_REQUEST
            } else {
                processRequest(request, currentSession)
            }
        respond(client, status)
        return status == TvPairingResponseStatus.ACCEPTED
    }

    private suspend fun processRequest(
        request: TvPairingRequest,
        currentSession: TvPairingSession,
    ): TvPairingResponseStatus =
        when (
            val validationStatus =
                currentSession.validationStatus(request, clock.now().toEpochMilliseconds())
        ) {
            null -> {
                val credentials = decryptRequest(request, currentSession)
                if (credentials == null) {
                    TvPairingResponseStatus.INVALID_REQUEST
                } else {
                    acceptAndConsume(credentials, currentSession)
                }
            }

            else -> validationStatus
        }

    private suspend fun acceptAndConsume(
        credentials: TvPairingCredentials,
        currentSession: TvPairingSession,
    ): TvPairingResponseStatus =
        when (val status = acceptCredentials(credentials)) {
            TvPairingResponseStatus.ACCEPTED ->
                if (currentSession.consume()) {
                    TvPairingResponseStatus.ACCEPTED
                } else {
                    TvPairingResponseStatus.ALREADY_USED
                }

            else -> status
        }

    @Suppress("TooGenericExceptionCaught") // Отказ хранилища превращается в безопасный статус протокола.
    private suspend fun acceptCredentials(
        credentials: TvPairingCredentials,
    ): TvPairingResponseStatus =
        try {
            currentCoroutineContext().ensureActive()
            authRepository.acceptTvPairingCredentials(credentials)
            TvPairingResponseStatus.ACCEPTED
        } catch (e: CancellationException) {
            throw e
        } catch (_: TvPairingException.InvalidCredentials) {
            TvPairingResponseStatus.INVALID_REQUEST
        } catch (_: Exception) {
            TvPairingResponseStatus.INTERNAL_ERROR
        }

    private fun isCurrent(
        socket: ServerSocket,
        currentSession: TvPairingSession,
    ): Boolean = synchronized(lock) { serverSocket === socket && session === currentSession }

    private fun localIpv4Address(): String? {
        val addresses =
            try {
                Collections
                    .list(NetworkInterface.getNetworkInterfaces())
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { Collections.list(it.inetAddresses) }
                    .filterIsInstance<Inet4Address>()
                    .filterNot { it.isLoopbackAddress }
            } catch (_: IOException) {
                emptyList()
            }
        return (addresses.firstOrNull { it.isSiteLocalAddress } ?: addresses.firstOrNull())?.hostAddress
    }

    private companion object {
        const val BACKLOG = 2
        const val WILDCARD_ADDRESS = "0.0.0.0"
    }
}

private fun respond(
    client: Socket,
    status: TvPairingResponseStatus,
) {
    TvPairingSocketCodec.write(
        client.getOutputStream(),
        TvPairingJson.encodeToString(TvPairingResponse.serializer(), TvPairingResponse(status)),
    )
}

private fun TvPairingSession.validationStatus(
    request: TvPairingRequest,
    nowEpochMs: Long,
): TvPairingResponseStatus? =
    when (validate(request.sessionId, request.confirmationCode, nowEpochMs)) {
        TvPairingSessionValidation.CONSUMED -> TvPairingResponseStatus.ALREADY_USED
        TvPairingSessionValidation.EXPIRED -> TvPairingResponseStatus.EXPIRED
        TvPairingSessionValidation.INVALID -> TvPairingResponseStatus.INVALID_REQUEST
        TvPairingSessionValidation.VALID -> null
    }

@Suppress("TooGenericExceptionCaught") // Повреждённый запрос получает общий отказ без секретов.
private fun readRequest(client: Socket): TvPairingRequest? =
    try {
        TvPairingJson.decodeFromString(
            TvPairingRequest.serializer(),
            TvPairingSocketCodec.read(client.getInputStream()),
        )
    } catch (_: Exception) {
        null
    }

@Suppress("TooGenericExceptionCaught") // Ошибки расшифровки не раскрываются удалённой стороне.
private fun decryptRequest(
    request: TvPairingRequest,
    currentSession: TvPairingSession,
): TvPairingCredentials? =
    try {
        AndroidTvPairingCrypto.decrypt(currentSession.offer, request)
    } catch (_: Exception) {
        null
    }

private fun Closeable?.closeQuietly() {
    try {
        this?.close()
    } catch (_: IOException) {
        // Отмена/закрытие сокета идемпотентны; ошибка закрытия не содержит полезного действия для UI.
    }
}
