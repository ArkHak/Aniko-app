package com.aniko.app.feature.pairing

import com.aniko.app.mvi.UiIntent
import com.aniko.app.mvi.UiState
import com.aniko.data.pairing.TvPairingOffer

data class TvQrLoginState(
    val stage: TvQrLoginStage = TvQrLoginStage.STOPPED,
    val qrCode: QrCodeMatrix? = null,
    val confirmationCode: String = "",
    val address: String = "",
    val remainingSeconds: Int = 0,
) : UiState

enum class TvQrLoginStage {
    STOPPED,
    LOADING,
    WAITING,
    EXPIRED,
    ACCEPTED,
    ERROR,
}

sealed interface TvQrLoginIntent : UiIntent {
    data object Start : TvQrLoginIntent

    data object Refresh : TvQrLoginIntent

    data object Stop : TvQrLoginIntent
}

data class PhoneTvPairingState(
    val stage: PhoneTvPairingStage = PhoneTvPairingStage.SCANNING,
    val offer: TvPairingOffer? = null,
    val error: PhoneTvPairingError? = null,
) : UiState

enum class PhoneTvPairingStage {
    SCANNING,
    CONFIRMATION,
    SENDING,
    SUCCESS,
    ERROR,
}

enum class PhoneTvPairingError {
    INVALID_QR,
    EXPIRED,
    NETWORK,
    REJECTED,
    UNAUTHORIZED,
    UNAVAILABLE,
}

sealed interface PhoneTvPairingIntent : UiIntent {
    data class QrScanned(
        val content: String,
    ) : PhoneTvPairingIntent

    data object Confirm : PhoneTvPairingIntent

    data object Rescan : PhoneTvPairingIntent

    data object CameraError : PhoneTvPairingIntent
}
