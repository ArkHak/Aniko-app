package com.aniko.app.feature.pairing

import androidx.lifecycle.viewModelScope
import com.aniko.app.mvi.BaseViewModel
import com.aniko.data.pairing.TvPairingOffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/** Управляет короткоживущим QR и гарантирует остановку сервера при сворачивании/уходе с экрана. */
class TvQrLoginViewModel(
    private val server: TvPairingServer,
    private val qrGenerator: TvPairingQrGenerator,
    private val clock: Clock,
) : BaseViewModel<TvQrLoginState, TvQrLoginIntent, Nothing>(initialState = TvQrLoginState()) {
    private val operationMutex = Mutex()
    private var timerJob: Job? = null
    private var generation = 0L

    override suspend fun handleIntent(intent: TvQrLoginIntent) {
        operationMutex.withLock {
            when (intent) {
                TvQrLoginIntent.Start, TvQrLoginIntent.Refresh -> start()
                TvQrLoginIntent.Stop -> stop()
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // Любой отказ локального сервера/QR показывается как typed error.
    private suspend fun start() {
        val currentGeneration = ++generation
        timerJob?.cancel()
        server.stop()
        updateState { TvQrLoginState(stage = TvQrLoginStage.LOADING) }
        try {
            val offer =
                server.start(
                    onAccepted = {
                        viewModelScope.launch {
                            if (generation == currentGeneration) {
                                timerJob?.cancel()
                                updateState { copy(stage = TvQrLoginStage.ACCEPTED) }
                                server.stop()
                            }
                        }
                    },
                    onError = {
                        viewModelScope.launch {
                            if (generation == currentGeneration) {
                                timerJob?.cancel()
                                updateState { TvQrLoginState(stage = TvQrLoginStage.ERROR) }
                            }
                        }
                    },
                )
            val qrCode = qrGenerator.generate(offer.encode())
            updateState {
                TvQrLoginState(
                    stage = TvQrLoginStage.WAITING,
                    qrCode = qrCode,
                    confirmationCode = offer.confirmationCode,
                    address = "${offer.host}:${offer.port}",
                    remainingSeconds = secondsUntil(offer.expiresAtEpochMs),
                )
            }
            startTimer(currentGeneration, offer.expiresAtEpochMs)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            server.stop()
            updateState { TvQrLoginState(stage = TvQrLoginStage.ERROR) }
        }
    }

    private fun startTimer(
        currentGeneration: Long,
        expiresAtEpochMs: Long,
    ) {
        timerJob =
            viewModelScope.launch {
                while (generation == currentGeneration) {
                    val remaining = secondsUntil(expiresAtEpochMs)
                    updateState { copy(remainingSeconds = remaining) }
                    if (remaining <= 0) {
                        server.stop()
                        updateState { TvQrLoginState(stage = TvQrLoginStage.EXPIRED) }
                        break
                    }
                    delay(TIMER_TICK_MS)
                }
            }
    }

    private fun secondsUntil(expiresAtEpochMs: Long): Int =
        ((expiresAtEpochMs - clock.now().toEpochMilliseconds() + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND)
            .coerceIn(0L, TvPairingOffer.SESSION_TTL_MS / MILLIS_PER_SECOND)
            .toInt()

    private fun stop() {
        generation++
        timerJob?.cancel()
        server.stop()
        updateState { TvQrLoginState() }
    }

    override fun onCleared() {
        generation++
        timerJob?.cancel()
        server.stop()
        super.onCleared()
    }

    private companion object {
        const val TIMER_TICK_MS = 1_000L
        const val MILLIS_PER_SECOND = 1_000L
    }
}
