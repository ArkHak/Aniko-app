package com.aniko.app.feature.pairing

import com.aniko.app.mvi.BaseViewModel
import com.aniko.data.pairing.TvPairingException
import com.aniko.data.pairing.TvPairingOffer
import com.aniko.data.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock

/** Сканирование → явное подтверждение пользователем → зашифрованная передача текущей сессии. */
class PhoneTvPairingViewModel(
    private val authRepository: AuthRepository,
    private val client: TvPairingClient,
    private val clock: Clock,
) : BaseViewModel<PhoneTvPairingState, PhoneTvPairingIntent, Nothing>(initialState = PhoneTvPairingState()) {
    override suspend fun handleIntent(intent: PhoneTvPairingIntent) {
        when (intent) {
            is PhoneTvPairingIntent.QrScanned -> onQrScanned(intent.content)
            PhoneTvPairingIntent.Confirm -> confirm()
            PhoneTvPairingIntent.Rescan -> updateState { PhoneTvPairingState() }
            PhoneTvPairingIntent.CameraError -> showError(PhoneTvPairingError.UNAVAILABLE)
        }
    }

    private fun onQrScanned(content: String) {
        if (state.value.stage != PhoneTvPairingStage.SCANNING) return
        try {
            val offer = TvPairingOffer.decode(content)
            TvPairingOffer.validateExpiration(offer, clock.now().toEpochMilliseconds())
            updateState {
                PhoneTvPairingState(stage = PhoneTvPairingStage.CONFIRMATION, offer = offer)
            }
        } catch (e: TvPairingException.Expired) {
            showError(e.toPairingError())
        } catch (_: TvPairingException) {
            showError(PhoneTvPairingError.INVALID_QR)
        }
    }

    @Suppress("TooGenericExceptionCaught") // Socket/serialization/crypto ошибки мапятся в безопасный UI enum.
    private suspend fun confirm() {
        val current = state.value
        val offer = current.offer ?: return
        if (current.stage != PhoneTvPairingStage.CONFIRMATION && current.stage != PhoneTvPairingStage.ERROR) return
        updateState { copy(stage = PhoneTvPairingStage.SENDING, error = null) }
        try {
            TvPairingOffer.validateExpiration(offer, clock.now().toEpochMilliseconds())
            client.confirm(offer, authRepository.currentTvPairingCredentials())
            updateState { copy(stage = PhoneTvPairingStage.SUCCESS) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: TvPairingException) {
            updateState { copy(stage = PhoneTvPairingStage.ERROR, error = e.toPairingError()) }
        } catch (_: Exception) {
            updateState { copy(stage = PhoneTvPairingStage.ERROR, error = PhoneTvPairingError.NETWORK) }
        }
    }

    private fun showError(error: PhoneTvPairingError) {
        updateState { PhoneTvPairingState(stage = PhoneTvPairingStage.ERROR, error = error) }
    }

    override suspend fun onUnhandledIntentError(
        intent: PhoneTvPairingIntent,
        error: Exception,
    ) {
        showError(PhoneTvPairingError.UNAVAILABLE)
    }
}

private fun TvPairingException.toPairingError(): PhoneTvPairingError =
    when (this) {
        TvPairingException.InvalidOffer -> PhoneTvPairingError.INVALID_QR
        TvPairingException.Expired -> PhoneTvPairingError.EXPIRED
        TvPairingException.Unauthorized -> PhoneTvPairingError.UNAUTHORIZED
        TvPairingException.Network -> PhoneTvPairingError.NETWORK
        TvPairingException.Rejected, TvPairingException.InvalidCredentials -> PhoneTvPairingError.REJECTED
        TvPairingException.Unavailable -> PhoneTvPairingError.UNAVAILABLE
    }
