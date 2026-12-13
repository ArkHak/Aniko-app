package com.aniko.app.smoke

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.aniko.app.feature.search.saveShot
import com.aniko.data.tv.TvGuideApi
import com.aniko.model.TvProgram
import com.aniko.ui.testing.AnixTestTags
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Instant

/** Вкладка TV показывает публичную EPG, текущий эфир и переключение на завтра. */
@OptIn(ExperimentalTestApi::class)
class TopotoonSmokeTest {
    @Test
    fun tvTabShowsTopotoonGuideAndChangesDay() {
        var requests = 0
        val guideApi =
            object : TvGuideApi {
                override suspend fun guide(
                    channelId: String,
                    fromEpochSeconds: Long,
                    toEpochSeconds: Long,
                ): List<TvProgram> {
                    requests += 1
                    return if (requests == 1) todayPrograms() else tomorrowPrograms()
                }
            }
        runAnikoSmokeTest(
            initialToken = "fake-token",
            koinDeclaration = {
                forceEnglishLocale().invoke(this)
                modules(
                    module {
                        single<TvGuideApi> { guideApi }
                        single<Clock> { FixedTopotoonClock }
                    },
                )
            },
        ) {
            onNodeWithTag(AnixTestTags.bottomNavItem("Tv")).performClick()

            onNodeWithTag(AnixTestTags.TV_SCREEN_ROOT).assertIsDisplayed()
            waitUntil(timeoutMillis = WAIT_FOR_GUIDE_MS) {
                onAllNodesWithText("Current Topotoon Show").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("On air").assertIsDisplayed()
            onNodeWithText("Season 1, episode 7").assertIsDisplayed()
            saveShot(captureToImage(), "topotoon_guide_current_en")

            onNodeWithText("Watch on deep").performScrollTo().assertHasClickAction()
            onNodeWithText("TV Guide").assertIsDisplayed()
            saveShot(captureToImage(), "topotoon_guide_top_en")

            onNodeWithText("Tomorrow").performScrollTo().performClick()
            waitUntil(timeoutMillis = WAIT_FOR_GUIDE_MS) {
                onAllNodesWithText("Tomorrow Topotoon Show").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("Tomorrow Topotoon Show").assertIsDisplayed()
        }
    }

    private fun todayPrograms() =
        listOf(
            TvProgram(
                start = Instant.parse("2026-12-13T12:59:27Z"),
                end = Instant.parse("2026-12-13T13:23:08Z"),
                title = "Current Topotoon Show",
                subtitle = "Season 1, episode 7",
                ageRating = "16+",
            ),
            TvProgram(
                start = Instant.parse("2026-12-13T13:23:08Z"),
                end = Instant.parse("2026-12-13T13:46:52Z"),
                title = "Next Topotoon Show",
                subtitle = "Season 1, episode 8",
                ageRating = "16+",
            ),
        )

    private fun tomorrowPrograms() =
        listOf(
            TvProgram(
                start = Instant.parse("2026-12-14T13:23:08Z"),
                end = Instant.parse("2026-12-14T13:46:52Z"),
                title = "Tomorrow Topotoon Show",
                subtitle = "Season 1, episode 9",
                ageRating = "16+",
            ),
        )

    private object FixedTopotoonClock : Clock {
        override fun now(): Instant = Instant.parse("2026-12-13T13:10:00Z")
    }

    private companion object {
        const val WAIT_FOR_GUIDE_MS = 5_000L
    }
}
