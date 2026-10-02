package com.aniko.data.skiptimes

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Кейсы — из живой пробы Shikimori 2026-10-02 (P17.T1), id реальные. */
class MalIdMatcherTest {
    @Test
    fun exactTitleAndYearMatches() {
        val candidates =
            listOf(
                anime(6573, "Darker than Black: Ryuusei no Gemini", "2009-10-09", 12),
                anime(7338, "Darker than Black: Kuro no Keiyakusha Gaiden", "2010-01-27", 4),
            )
        assertEquals(6573, pickMalId(candidates, "Darker than Black: Ryuusei no Gemini", 2009, 12))
    }

    @Test
    fun yearOffByOneAcrossSeasonBoundaryStillMatches() {
        val candidates = listOf(anime(61169, "Black Torch", "2026-01-05", 12))
        assertEquals(61169, pickMalId(candidates, "Black Torch", 2025, 12))
    }

    @Test
    fun sameTitleNextYearWithDifferentEpisodeCountIsRejected() {
        // Anixart: второй сезон «Mo Dao Zu Shi» записан тем же title_original (2019, 8 серий).
        val candidates = listOf(anime(37208, "Mo Dao Zu Shi", "2018-07-07", 15))
        assertNull(pickMalId(candidates, "Mo Dao Zu Shi", 2019, 8))
        assertEquals(37208, pickMalId(candidates, "Mo Dao Zu Shi", 2018, 15))
    }

    @Test
    fun yearOffByOneWithUnknownEpisodesIsAccepted() {
        val candidates = listOf(anime(61169, "Black Torch", "2026-01-05", 0))
        assertEquals(61169, pickMalId(candidates, "Black Torch", 2025, 12))
    }

    @Test
    fun yearOffByTwoIsRejected() {
        val candidates = listOf(anime(61169, "Black Torch", "2027-01-05", 12))
        assertNull(pickMalId(candidates, "Black Torch", 2025, 12))
    }

    @Test
    fun halfSignNormalizedToSlash() {
        val candidates =
            listOf(
                anime(59145, "Ranma ½ (2024)", "2024-10-06", 12),
                anime(60564, "Ranma ½ (2024) 2nd Season", "2025-10-05", 12),
            )
        assertEquals(59145, pickMalId(candidates, "Ranma 1/2 (2024)", 2024, 12))
    }

    @Test
    fun sequelWithSimilarNameIsNotPicked() {
        val candidates =
            listOf(
                anime(49709, "Fumetsu no Anata e Season 2", "2022-10-23", 20),
                anime(54703, "Fumetsu no Anata e Season 3", "2025-10-04", 22),
            )
        assertEquals(54703, pickMalId(candidates, "Fumetsu no Anata e Season 3", 2025, 22))
    }

    @Test
    fun englishTitleFallsBackToUniqueYearAndEpisodes() {
        val candidates =
            listOf(
                anime(52991, "Sousou no Frieren", "2023-09-29", 28),
                anime(56885, "Sousou no Frieren: ●● no Mahou", "2023-10-06", 24),
            )
        assertEquals(52991, pickMalId(candidates, "Frieren: Beyond Journey's End", 2023, 28))
    }

    @Test
    fun ambiguousFallbackIsRejected() {
        val candidates =
            listOf(
                anime(1, "Some Show", "2023-01-01", 12),
                anime(2, "Other Show", "2023-04-01", 12),
            )
        assertNull(pickMalId(candidates, "Completely Different", 2023, 12))
    }

    @Test
    fun fallbackNeedsKnownEpisodeCount() {
        val candidates = listOf(anime(21, "One Piece", "1999-10-20", 0))
        assertNull(pickMalId(candidates, "Ван-Пис", 1999, null))
    }

    @Test
    fun amongSeveralExactMatchesClosestYearWins() {
        val candidates =
            listOf(
                anime(10, "Hunter x Hunter", "1999-10-16", 62),
                anime(11061, "Hunter x Hunter", "2011-10-02", 148),
            )
        assertEquals(11061, pickMalId(candidates, "Hunter x Hunter", 2011, 148))
    }

    private fun anime(
        id: Int,
        name: String,
        airedOn: String?,
        episodes: Int?,
    ) = ShikimoriAnimeDto(id = id, name = name, airedOn = airedOn, episodes = episodes)
}
