package com.aniko.app.feature.home

import com.aniko.model.ListStatus
import com.aniko.model.Release
import com.aniko.model.ReleaseDetails
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Персональные рельсы Главной: выбор источника, фильтрация просмотренного, жанр, устойчивость к ошибкам. */
class PersonalRailsTest {
    private fun release(
        id: Int,
        vararg genres: String,
    ) = Release(id = id, title = "T$id", genres = genres.toList())

    private fun details(
        id: Int,
        recommended: List<Int>,
    ) = ReleaseDetails(release = release(id), recommendedReleases = recommended.map { release(it) })

    @Test
    fun noWatchingNoRails() =
        runTest {
            val rails = buildPersonalRails(emptyList(), { error("not called") }, { error("not called") })
            assertTrue(rails.isEmpty())
        }

    @Test
    fun becauseYouWatchedUsesFreshestSeedAndDropsWatched() =
        runTest {
            val watching = listOf(release(1, "драма"), release(2, "драма"))
            val rails =
                buildPersonalRails(
                    watching = watching,
                    detailsOf = { id -> details(id, listOf(2, 10, 11, 12, 13, 10)) },
                    genrePicks = { emptyList() },
                )
            val rail = rails.single()
            assertEquals(PersonalRailReason.BecauseYouWatched("T1"), rail.reason)
            assertEquals(listOf(10, 11, 12, 13), rail.items.map { it.id })
        }

    @Test
    fun failingOrShortSeedFallsBackToNextOne() =
        runTest {
            val watching = listOf(release(1), release(2), release(3))
            val rails =
                buildPersonalRails(
                    watching = watching,
                    detailsOf = { id ->
                        when (id) {
                            1 -> error("network")
                            2 -> details(2, listOf(20))
                            else -> details(3, listOf(30, 31, 32, 33))
                        }
                    },
                    genrePicks = { emptyList() },
                )
            assertEquals(PersonalRailReason.BecauseYouWatched("T3"), rails.single().reason)
        }

    @Test
    fun genreRailExcludesWatchedAndBecauseItems() =
        runTest {
            val watching = listOf(release(1, "Фэнтези", "экшен"), release(2, "фэнтези"))
            var requestedGenre: String? = null
            val rails =
                buildPersonalRails(
                    watching = watching,
                    detailsOf = { id -> details(id, listOf(10, 11, 12, 13)) },
                    genrePicks = { genre ->
                        requestedGenre = genre
                        listOf(1, 10, 40, 41, 42, 43).map { release(it) }
                    },
                )
            assertEquals("фэнтези", requestedGenre)
            val genreRail = rails[1]
            assertEquals(PersonalRailReason.FavoriteGenre("фэнтези"), genreRail.reason)
            assertEquals(listOf(40, 41, 42, 43), genreRail.items.map { it.id })
        }

    @Test
    fun genreFailureDoesNotDropOtherRail() =
        runTest {
            val rails =
                buildPersonalRails(
                    watching = listOf(release(1, "драма")),
                    detailsOf = { id -> details(id, listOf(10, 11, 12, 13)) },
                    genrePicks = { error("network") },
                )
            assertEquals(1, rails.size)
        }

    @Test
    fun favoriteGenreTieGoesToFresherTitle() {
        assertEquals("драма", favoriteGenre(listOf(release(1, "драма"), release(2, "комедия"))))
        assertNull(favoriteGenre(listOf(release(1))))
    }

    @Test
    fun startedOrFinishedTitlesAreNotSuggested() =
        runTest {
            val picks =
                listOf(
                    release(40).copy(myListStatus = ListStatus.COMPLETED),
                    release(41).copy(isViewed = true),
                    release(42).copy(myListStatus = ListStatus.PLANNED),
                    release(43),
                    release(44),
                    release(45),
                )
            val rails =
                buildPersonalRails(
                    watching = listOf(release(1, "драма")),
                    detailsOf = { error("no details") },
                    genrePicks = { picks },
                )
            assertEquals(listOf(42, 43, 44, 45), rails.single().items.map { it.id })
        }
}
