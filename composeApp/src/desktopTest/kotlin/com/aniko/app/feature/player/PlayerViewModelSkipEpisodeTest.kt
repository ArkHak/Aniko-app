package com.aniko.app.feature.player

import androidx.lifecycle.viewModelScope
import com.aniko.app.smoke.fakeInfraModule
import com.aniko.app.smoke.fixtures.ApiFixtures
import com.aniko.data.di.dataModule
import com.aniko.data.skiptimes.ShikimoriAnimeDto
import com.aniko.data.skiptimes.SkipTimesApi
import com.aniko.data.skiptimes.SkipTimesRepository
import com.aniko.database.di.databaseModule
import com.aniko.model.SkipSegment
import com.aniko.model.SkipSegmentKind
import com.aniko.model.VideoHost
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * P17.T1 — регрессия «на Pixel 7 у „Фрирен“ нет кнопки пропуска»: Sibnet нумерует `position` с 0, и
 * серия «1 серия» (`position=0`) уходила в AniSkip как серия 0. Настоящий [PlayerViewModel] поверх
 * фикстурного API (релиз 186, Sibnet-ответ `episode/target` с `position=0`, `name="1 серия"`):
 * AniSkip должен получить серию 1, а сегменты — дойти до [PlayerUiState.skipSegments].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelSkipEpisodeTest {
    @Test
    fun sibnetZeroBasedPositionRequestsHumanEpisodeNumber() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val koin =
            startKoin {
                modules(
                    databaseModule,
                    dataModule,
                    fakeInfraModule(mapOf("episode/target/186/1/0" to { ApiFixtures.episodeTarget186Sibnet })),
                )
            }.koin
        val api = RecordingSkipTimesApi()
        val viewModel =
            PlayerViewModel(
                episodeRepository = koin.get(),
                libraryRepository = koin.get(),
                positionStore = koin.get(),
                titleVoicePreferenceStore = koin.get(),
                releaseRepository = koin.get(),
                skipTimesRepository = SkipTimesRepository(api = api, settings = MapSettings()),
            )
        try {
            viewModel.load(releaseId = 186, sourceId = 1, position = 0, host = VideoHost.SIBNET)
            val state = runBlocking { withTimeout(AWAIT_TIMEOUT_MS) { viewModel.uiState.first { it.skipSegments.isNotEmpty() } } }

            assertEquals(listOf(MAL_ID to 1), api.requests)
            assertEquals(listOf(OPENING), state.skipSegments)
        } finally {
            viewModel.viewModelScope.cancel()
            stopKoin()
            Dispatchers.resetMain()
        }
    }

    private companion object {
        const val AWAIT_TIMEOUT_MS = 5_000L
        const val MAL_ID = 4242
        val OPENING = SkipSegment(SkipSegmentKind.OPENING, 3_000, 93_000)
    }

    /** Находит любой тайтл как [MAL_ID] (подбор по названию здесь ни при чём) и пишет запросы AniSkip. */
    private class RecordingSkipTimesApi : SkipTimesApi {
        val requests = CopyOnWriteArrayList<Pair<Int, Int>>()

        override suspend fun searchAnime(query: String): List<ShikimoriAnimeDto> = listOf(ShikimoriAnimeDto(id = MAL_ID, name = query))

        override suspend fun skipTimes(
            malId: Int,
            episode: Int,
        ): List<SkipSegment> {
            requests += malId to episode
            return if (episode == 1) listOf(OPENING) else emptyList()
        }
    }
}
