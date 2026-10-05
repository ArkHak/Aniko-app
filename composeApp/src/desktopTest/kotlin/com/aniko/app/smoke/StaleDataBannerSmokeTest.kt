package com.aniko.app.smoke

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aniko.ui.component.AnixStaleDataBanner
import com.aniko.ui.component.formatDataAge
import com.aniko.ui.i18n.EnStrings
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.RuStrings
import com.aniko.ui.theme.AppTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Пометка «данные устарели» ([AnixStaleDataBanner]): одна озвучиваемая нода с причиной и возрастом
 * данных, кнопка «Повторить» ≥ 48dp и вызывает onRetry. Рендеры — в
 * `composeApp/build/reports/stale/` для глазной сверки обеих тем.
 */
@OptIn(ExperimentalTestApi::class)
class StaleDataBannerSmokeTest {
    @Test
    fun ageIsFormattedWithoutPlurals() {
        assertEquals("только что", formatDataAge(30.seconds, RuStrings))
        assertEquals("5 мин назад", formatDataAge(5.minutes, RuStrings))
        assertEquals("3 ч назад", formatDataAge(3.hours + 59.minutes, RuStrings))
        assertEquals("2 дн. назад", formatDataAge(2.days + 5.hours, RuStrings))
        assertEquals("3 h ago", formatDataAge(3.hours, EnStrings))
    }

    @Test
    fun lightTheme() = renderBanner(darkTheme = false, fileName = "stale_light.png")

    @Test
    fun darkTheme() = renderBanner(darkTheme = true, fileName = "stale_dark.png")

    private fun renderBanner(
        darkTheme: Boolean,
        fileName: String,
    ) = runSkikoComposeUiTest(size = Size(420f, 200f), density = Density(1f)) {
        var retries = 0
        setContent {
            AppTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalStrings provides RuStrings) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AnixStaleDataBanner(
                            visible = true,
                            reason = RuStrings.staleDataNoConnection,
                            age = 3.hours,
                            onRetry = { retries++ },
                        )
                    }
                }
            }
        }

        val announcement = "Нет сети · обновлено 3 ч назад"
        val nodes =
            onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(announcement)))
                .fetchSemanticsNodes()
        assertEquals(1, nodes.size, "reason and age are announced as one node")

        onNodeWithText(RuStrings.commonRetry).assertHeightIsAtLeast(48.dp).performClick()
        waitForIdle()
        assertEquals(1, retries)

        saveFrame(captureToImage(), fileName)
    }

    private fun saveFrame(
        frame: ImageBitmap,
        fileName: String,
    ) {
        val pixels = frame.toPixelMap().buffer
        val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, frame.width, frame.height, pixels, 0, frame.width)
        val out = File("build/reports/stale", fileName)
        out.parentFile?.mkdirs()
        ImageIO.write(image, "png", out)
    }
}
