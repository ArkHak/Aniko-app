package com.aniko.app.smoke

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.RuStrings
import com.aniko.ui.skeleton.ListSkeleton
import com.aniko.ui.skeleton.PosterGridSkeleton
import com.aniko.ui.skeleton.PosterRailSkeleton
import com.aniko.ui.theme.AppTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * P17.T3 — скелетоны: каждый контейнер — ровно ОДНА семантическая нода «Загрузка» (блоки
 * декоративные и скринридеру не видны), заглушки реально нарисованы и отличимы от фона в обеих
 * темах. Рендеры — в `composeApp/build/reports/skeleton/` для глазной сверки.
 */
@OptIn(ExperimentalTestApi::class)
class SkeletonSmokeTest {
    @Test
    fun lightTheme() = renderScene(darkTheme = false, fileName = "skeleton_light.png")

    @Test
    fun darkTheme() = renderScene(darkTheme = true, fileName = "skeleton_dark.png")

    private fun renderScene(
        darkTheme: Boolean,
        fileName: String,
    ) = runSkikoComposeUiTest(size = Size(720f, 900f), density = Density(1f)) {
        setContent { Scene(darkTheme) }

        val loadingNodes =
            onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(RuStrings.commonLoading)))
                .fetchSemanticsNodes()
        assertEquals(3, loadingNodes.size, "one «Загрузка» node per skeleton container")

        val frame = captureToImage()
        saveFrame(frame, fileName)
        assertTrue(frame.distinctColors() > MIN_DISTINCT_COLORS, "skeleton blocks are visible against the background")
    }

    @Composable
    private fun Scene(darkTheme: Boolean) {
        AppTheme(darkTheme = darkTheme) {
            CompositionLocalProvider(LocalStrings provides RuStrings) {
                Column(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    PosterRailSkeleton(posterWidth = 120.dp)
                    ListSkeleton(count = 2)
                    PosterGridSkeleton(
                        columns = GridCells.Adaptive(140.dp),
                        contentPadding = PaddingValues(16.dp),
                        modifier = Modifier.height(320.dp),
                    )
                }
            }
        }
    }

    private fun ImageBitmap.distinctColors(): Int {
        val pixels = toPixelMap().buffer
        return pixels.toHashSet().size
    }

    private fun saveFrame(
        frame: ImageBitmap,
        fileName: String,
    ) {
        val pixels = frame.toPixelMap().buffer
        val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, frame.width, frame.height, pixels, 0, frame.width)
        val out = File("build/reports/skeleton", fileName)
        out.parentFile?.mkdirs()
        ImageIO.write(image, "png", out)
    }

    private companion object {
        const val MIN_DISTINCT_COLORS = 2
    }
}
