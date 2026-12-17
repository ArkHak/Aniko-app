package com.aniko.app.feature.pairing

import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingException
import com.aniko.data.pairing.TvPairingJson
import com.aniko.data.pairing.TvPairingOffer
import com.aniko.data.pairing.TvPairingRequest
import com.aniko.data.pairing.TvPairingResponse
import com.aniko.data.pairing.TvPairingResponseStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** Телефон отправляет токен только после экрана подтверждения; production HTTP logger здесь не участвует. */
class AndroidTvPairingClient(
    private val ioDispatcher: CoroutineDispatcher,
) : TvPairingClient {
    @Suppress("TooGenericExceptionCaught") // Все детали socket/JSON ошибок скрываются за typed exception.
    override suspend fun confirm(
        offer: TvPairingOffer,
        credentials: TvPairingCredentials,
    ) {
        withContext(ioDispatcher) {
            try {
                val request = AndroidTvPairingCrypto.encrypt(offer, credentials)
                val response =
                    Socket().use { socket ->
                        socket.connect(
                            InetSocketAddress(offer.host, offer.port),
                            TvPairingSocketCodec.TIMEOUT_MS,
                        )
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
                if (response.status != TvPairingResponseStatus.ACCEPTED) {
                    throw when (response.status) {
                        TvPairingResponseStatus.EXPIRED -> TvPairingException.Expired
                        else -> TvPairingException.Rejected
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TvPairingException) {
                throw e
            } catch (_: IOException) {
                throw TvPairingException.Network
            } catch (_: Exception) {
                throw TvPairingException.Rejected
            }
        }
    }
}
