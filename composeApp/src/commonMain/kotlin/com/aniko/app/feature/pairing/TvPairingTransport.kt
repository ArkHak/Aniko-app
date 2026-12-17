package com.aniko.app.feature.pairing

import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingException
import com.aniko.data.pairing.TvPairingOffer

/** Матрица QR, уже включающая белую quiet zone. Сам секретный URI в UI-state не хранится. */
data class QrCodeMatrix(
    val size: Int,
    val cells: List<Boolean>,
) {
    init {
        require(size > 0 && cells.size == size * size) { "Invalid QR matrix" }
    }

    fun isDark(
        x: Int,
        y: Int,
    ): Boolean = cells[y * size + x]
}

interface TvPairingQrGenerator {
    fun generate(content: String): QrCodeMatrix
}

/** TV открывает одноразовый локальный сервер и прекращает слушать порт при любом выходе с экрана. */
interface TvPairingServer {
    suspend fun start(
        onAccepted: () -> Unit,
        onError: (TvPairingException) -> Unit,
    ): TvPairingOffer

    fun stop()
}

interface TvPairingClient {
    suspend fun confirm(
        offer: TvPairingOffer,
        credentials: TvPairingCredentials,
    )
}

/** Desktop/iOS не создают TV pairing transport, но сохраняют общий DI-граф. */
class UnsupportedTvPairingServer : TvPairingServer {
    override suspend fun start(
        onAccepted: () -> Unit,
        onError: (TvPairingException) -> Unit,
    ): TvPairingOffer = throw TvPairingException.Unavailable

    override fun stop() = Unit
}

class UnsupportedTvPairingClient : TvPairingClient {
    override suspend fun confirm(
        offer: TvPairingOffer,
        credentials: TvPairingCredentials,
    ): Unit = throw TvPairingException.Unavailable
}

class UnsupportedTvPairingQrGenerator : TvPairingQrGenerator {
    override fun generate(content: String): QrCodeMatrix = throw TvPairingException.Unavailable
}
