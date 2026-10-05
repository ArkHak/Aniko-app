package com.aniko.app.feature.release

import com.aniko.model.Episode
import com.aniko.model.EpisodeSource
import com.aniko.model.VideoHost
import com.aniko.model.VoiceType
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Фолбэк кнопки "Смотреть" ([findFirstPlayable] + [playbackVoiceOrder]): предпочтённая озвучка без
 * серий не должна молча блокировать старт — сначала следующий источник той же озвучки, затем
 * следующая озвучка в порядке пикера. Регрессия 2026-10-02 (релиз 19081): запиненная озвучка с
 * единственным Kodik отдала `episodes: []`, и "Смотреть" ничего не делало.
 */
class FindFirstPlayableTest {
    private val anilibria = VoiceType(id = 1, name = "Anilibria")
    private val anidub = VoiceType(id = 2, name = "AniDUB")
    private val shiza = VoiceType(id = 3, name = "SHIZA Project")
    private val kodik34 = VoiceType(id = 34, name = "Kodik voice")
    private val types = listOf(anilibria, anidub, shiza, kodik34)

    private val oneEpisode = listOf(Episode(position = 1, name = "Episode 1"))

    private fun source(id: Int) = EpisodeSource(id = id, name = "src$id", host = VideoHost.KODIK)

    /** Источники по озвучке и серии по id источника; всё, чего нет в [episodes], — пустой список. */
    private fun find(
        voiceOrder: List<VoiceType>,
        sources: Map<Int, List<EpisodeSource>>,
        episodes: Map<Int, List<Episode>>,
        preferredSourceIds: (VoiceType) -> List<Int> = { emptyList() },
    ): PlayableSelection? =
        runBlocking {
            findFirstPlayable(
                voiceOrder = voiceOrder,
                loadSources = { sources[it.id].orEmpty() },
                preferredSourceIds = preferredSourceIds,
                loadEpisodes = { _, source -> episodes[source.id].orEmpty() },
            )
        }

    @Test
    fun emptyPreferredSource_fallsBackToNextSourceOfSameVoice() {
        val result =
            find(
                voiceOrder = listOf(anidub, shiza),
                sources = mapOf(2 to listOf(source(10), source(11)), 3 to listOf(source(20))),
                episodes = mapOf(11 to oneEpisode, 20 to oneEpisode),
                preferredSourceIds = { if (it.id == 2) listOf(10) else emptyList() },
            )
        assertEquals(anidub.id, result?.type?.id)
        assertEquals(11, result?.source?.id)
    }

    @Test
    fun emptyPreferredVoice_fallsBackToNextVoiceInPickerOrder() {
        // Сценарий 19081: озвучка 34 (локальный пин) → единственный источник 49 без серий.
        // Порядок пикера после неё: серверный pinned (SHIZA) раньше остальных.
        val serverPinned = types.map { it.copy(pinned = it.id == shiza.id) }
        val order = playbackVoiceOrder(serverPinned, kodik34, localPinnedIds = setOf(kodik34.id))
        assertEquals(listOf(34, 3, 1, 2), order.map { it.id })

        val result =
            find(
                voiceOrder = order,
                sources = mapOf(34 to listOf(source(49)), 3 to listOf(source(30)), 1 to listOf(source(5))),
                episodes = mapOf(30 to oneEpisode, 5 to oneEpisode),
            )
        assertEquals(shiza.id, result?.type?.id)
        assertEquals(30, result?.source?.id)
        assertEquals(listOf(30), result?.sources?.map { it.id })
    }

    @Test
    fun zeroCountSourcesAreTriedLast() {
        val result =
            find(
                voiceOrder = listOf(anilibria),
                sources = mapOf(1 to listOf(source(7).copy(episodesCount = 0), source(8))),
                episodes = mapOf(7 to oneEpisode, 8 to oneEpisode),
            )
        assertEquals(8, result?.source?.id)
    }

    @Test
    fun nothingPlayable_returnsNull() {
        assertNull(
            find(
                voiceOrder = types,
                sources = mapOf(1 to listOf(source(5)), 34 to listOf(source(49))),
                episodes = emptyMap(),
            ),
        )
    }

    @Test
    fun playbackVoiceOrder_preferredFirstWithoutDuplicates() {
        val order = playbackVoiceOrder(types, anidub, localPinnedIds = setOf(shiza.id))
        assertEquals(listOf(2, 3, 1, 34), order.map { it.id })
    }
}
