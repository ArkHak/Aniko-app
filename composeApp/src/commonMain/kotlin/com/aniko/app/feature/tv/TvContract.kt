package com.aniko.app.feature.tv

import com.aniko.app.mvi.UiEffect
import com.aniko.app.mvi.UiIntent
import com.aniko.app.mvi.UiState
import com.aniko.model.AnixError
import com.aniko.model.TvProgram
import kotlin.time.Instant

data class TvState(
    val programs: List<TvProgram> = emptyList(),
    val selectedDayOffset: Int = 0,
    val isGuideLoading: Boolean = false,
    val guideError: TvGuideError? = null,
    val now: Instant,
) : UiState

sealed interface TvIntent : UiIntent {
    data object Load : TvIntent

    data object Retry : TvIntent

    data class SelectDay(
        val offset: Int,
    ) : TvIntent

    data object WatchOnDeep : TvIntent
}

sealed interface TvEffect : UiEffect {
    data object OpenWatchPage : TvEffect
}

enum class TvGuideError {
    NETWORK,
    GENERIC,
}

internal fun AnixError.toTvGuideError(): TvGuideError =
    when (this) {
        is AnixError.Network -> TvGuideError.NETWORK
        else -> TvGuideError.GENERIC
    }
