package com.aniko.app.smoke

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.aniko.app.navigation.DeepLinkDispatcher
import com.aniko.ui.testing.AnixTestTags
import kotlin.test.Test

/**
 * P18.T20: на Expanded карточка тайтла из deep link открыта полноэкранным маршрутом — у него нет
 * ящика деталей. Раньше «комментарии»/«похожие» уходили в невидимый ящик последней вкладки, и клик
 * ничего не открывал. Теперь с маршрута без ящика они открываются полноэкранно.
 */
@OptIn(ExperimentalTestApi::class)
class DrawerlessRouteSmokeTest {
    @Test
    fun commentsFromDeepLinkedTitleOpenFullScreenOnExpanded() {
        try {
            runAnikoSmokeTest(
                initialToken = "fake-token",
                koinDeclaration = forceEnglishLocale(),
                windowSize = EXPANDED_WINDOW_SIZE,
            ) {
                DeepLinkDispatcher.dispatch("aniko://release/186")
                waitUntil(timeoutMillis = WAIT_MS) { hasTag(AnixTestTags.RELEASE_DETAILS_SCREEN_ROOT) }
                waitUntil(timeoutMillis = WAIT_MS) {
                    onAllNodesWithContentDescription(COMMENTS_LINK_SUFFIX, substring = true)
                        .fetchSemanticsNodes()
                        .isNotEmpty()
                }

                onAllNodesWithContentDescription(COMMENTS_LINK_SUFFIX, substring = true)
                    .onFirst()
                    .performScrollTo()
                    .performClick()

                waitUntil(timeoutMillis = WAIT_MS) { hasTag(AnixTestTags.RELEASE_COMMENTS_SCREEN_ROOT) }
            }
        } finally {
            DeepLinkDispatcher.consume()
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.hasTag(tag: String): Boolean =
        onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        val EXPANDED_WINDOW_SIZE = Size(1400f, 900f)
        const val WAIT_MS = 5_000L

        /** `releaseCommentsTitle` (EN) — «N comments». */
        const val COMMENTS_LINK_SUFFIX = " comments"
    }
}
