package com.aniko.app.smoke

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import com.aniko.app.navigation.DeepLinkDispatcher
import com.aniko.app.smoke.fixtures.ApiFixtures
import com.aniko.ui.testing.AnixTestTags
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * P18.T17: deep link на серию открывает карточку тайтла, и она сама доходит до плеера. Защёлка
 * «уже открывали» жила в обычном `remember` — после «назад» из плеера карточка компоновалась заново
 * и снова открывала плеер, выйти было нельзя.
 */
@OptIn(ExperimentalTestApi::class)
class EpisodeDeepLinkSmokeTest {
    @Test
    fun backFromDeepLinkedEpisodeStaysOnTitle() {
        val playerChainRoutes =
            mapOf(
                "episode/186/17" to { """{"code":0,"sources":[{"id":8,"name":"Kodik","episodes_count":12}]}""" },
                "episode/186/17/8" to { ApiFixtures.episodeList1868Kodik },
                "episode/186/8" to { ApiFixtures.episodeList1868Kodik },
                "episode/target/186/8/1" to { ApiFixtures.episodeTarget186Kodik },
            )
        try {
            runAnikoSmokeTest(
                apiRoutes = playerChainRoutes,
                initialToken = "fake-token",
                koinDeclaration = forceEnglishLocale(),
            ) { pressBack ->
                DeepLinkDispatcher.dispatch("aniko://release/186/episode/8/1")
                waitUntil(timeoutMillis = WAIT_MS) { hasTag(AnixTestTags.PLAYER_SCREEN_ROOT) }

                pressBack()
                waitUntil(timeoutMillis = WAIT_MS) {
                    hasTag(AnixTestTags.RELEASE_DETAILS_SCREEN_ROOT) && !hasTag(AnixTestTags.PLAYER_SCREEN_ROOT)
                }

                // Даём карточке время на повторный автозапуск, если защёлка снова сбросилась.
                mainClock.advanceTimeBy(SETTLE_MS)
                waitForIdle()
                assertTrue(!hasTag(AnixTestTags.PLAYER_SCREEN_ROOT), "Плеер открылся повторно после «назад»")
            }
        } finally {
            DeepLinkDispatcher.consume()
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.hasTag(tag: String): Boolean =
        onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        /** С запасом: на CI-раннере цепочка deep link → плеер (типы → источники → серии) медленнее. */
        const val WAIT_MS = 20_000L
        const val SETTLE_MS = 2_000L
    }
}
