package com.aniko.app.feature.release

import androidx.lifecycle.viewModelScope
import com.aniko.app.smoke.fakeInfraModule
import com.aniko.data.di.dataModule
import com.aniko.database.di.databaseModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * P18.T19: быстрое переключение озвучки на карточке тайтла. Ответ `episode/186/17` (первая
 * озвучка) приходит с задержкой, вторая выбрана сразу — поздний ответ первой не должен перетереть
 * список источников второй (раньше загрузка не отменялась и результат не сверялся с выбором).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReleaseDetailsVoiceSwitchRaceTest {
    private val routes: Map<String, () -> String> =
        mapOf(
            "episode/186/$SLOW_TYPE" to {
                Thread.sleep(SLOW_RESPONSE_MS)
                """{"code":0,"sources":[{"id":$SLOW_SOURCE,"name":"Kodik","episodes_count":12}]}"""
            },
            "episode/186/$FAST_TYPE" to {
                """{"code":0,"sources":[{"id":$FAST_SOURCE,"name":"Sibnet","episodes_count":12}]}"""
            },
        )

    @Test
    fun lateResponseOfPreviousVoiceDoesNotOverwriteSources() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val koin = startKoin { modules(databaseModule, dataModule, fakeInfraModule(routes)) }.koin
        val viewModel =
            ReleaseDetailsViewModel(
                releaseRepository = koin.get(),
                episodeRepository = koin.get(),
                libraryRepository = koin.get(),
                commentRepository = koin.get(),
                titleVoicePreferenceStore = koin.get(),
                localVoicePinStore = koin.get(),
                geoRegionStore = koin.get(),
            )
        try {
            viewModel.load(RELEASE)
            await(viewModel) { it.voiceTypes.isNotEmpty() && !it.isEpisodesStepLoading }

            viewModel.selectVoiceType(SLOW_TYPE)
            viewModel.selectVoiceType(FAST_TYPE)
            await(viewModel) { it.sources.any { source -> source.id == FAST_SOURCE } }
            // Ждём, пока прежняя загрузка (если её не отменили) успеет записать свой ответ.
            runBlocking { delay(SLOW_RESPONSE_MS * 2) }

            val state = viewModel.uiState.value
            assertEquals(FAST_TYPE, state.selectedTypeId)
            assertEquals(listOf(FAST_SOURCE), state.sources.map { it.id })
        } finally {
            viewModel.viewModelScope.cancel()
            stopKoin()
            Dispatchers.resetMain()
        }
    }

    private fun await(
        viewModel: ReleaseDetailsViewModel,
        predicate: (ReleaseDetailsUiState) -> Boolean,
    ) = runBlocking { withTimeout(AWAIT_TIMEOUT_MS) { viewModel.uiState.first(predicate) } }

    private companion object {
        const val RELEASE = 186
        const val SLOW_TYPE = 17
        const val FAST_TYPE = 1
        const val SLOW_SOURCE = 8
        const val FAST_SOURCE = 9
        const val SLOW_RESPONSE_MS = 800L
        const val AWAIT_TIMEOUT_MS = 10_000L
    }
}
