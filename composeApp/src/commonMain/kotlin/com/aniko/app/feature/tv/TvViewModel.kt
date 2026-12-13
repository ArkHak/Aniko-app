package com.aniko.app.feature.tv

import androidx.lifecycle.viewModelScope
import com.aniko.app.mvi.BaseViewModel
import com.aniko.data.tv.TvGuideApi
import com.aniko.model.AnixError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** Загружает публичную EPG Topotoon на выбранный локальный день, не затрагивая видеопоток. */
class TvViewModel(
    private val guideApi: TvGuideApi,
    private val clock: Clock,
) : BaseViewModel<TvState, TvIntent, TvEffect>(initialState = TvState(now = clock.now())) {
    private var started = false
    private var guideJob: Job? = null

    override suspend fun handleIntent(intent: TvIntent) {
        when (intent) {
            TvIntent.Load -> loadOnce()
            TvIntent.Retry -> loadGuide()
            is TvIntent.SelectDay -> selectDay(intent.offset)
            TvIntent.WatchOnDeep -> emitEffect(TvEffect.OpenWatchPage)
        }
    }

    private fun loadOnce() {
        if (started) return
        started = true
        loadGuide()
    }

    private fun selectDay(offset: Int) {
        if (offset !in SUPPORTED_DAY_OFFSETS || offset == state.value.selectedDayOffset) return
        updateState { copy(selectedDayOffset = offset) }
        loadGuide()
    }

    @Suppress("TooGenericExceptionCaught") // Внешняя сеть/сериализация → типизированная ошибка экрана.
    private fun loadGuide() {
        guideJob?.cancel()
        val dayOffset = state.value.selectedDayOffset
        guideJob =
            viewModelScope.launch {
                updateState {
                    copy(
                        programs = emptyList(),
                        isGuideLoading = true,
                        guideError = null,
                        now = clock.now(),
                    )
                }
                try {
                    val timeZone = TimeZone.currentSystemDefault()
                    val today = clock.now().toLocalDateTime(timeZone).date
                    val selectedDay = today.plus(dayOffset, DateTimeUnit.DAY)
                    val from = selectedDay.atStartOfDayIn(timeZone).epochSeconds
                    val to = selectedDay.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).epochSeconds
                    val programs = guideApi.guide(TOPOTOON_CHANNEL_ID, from, to)
                    updateState {
                        copy(
                            programs = programs,
                            isGuideLoading = false,
                            guideError = null,
                            now = clock.now(),
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val error = (e as? AnixError)?.toTvGuideError() ?: TvGuideError.GENERIC
                    updateState { copy(isGuideLoading = false, guideError = error, now = clock.now()) }
                }
            }
    }

    private companion object {
        const val TOPOTOON_CHANNEL_ID = "topotoon"
        val SUPPORTED_DAY_OFFSETS = -1..1
    }
}
