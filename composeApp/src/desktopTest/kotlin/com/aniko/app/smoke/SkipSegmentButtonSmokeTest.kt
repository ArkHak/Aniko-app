package com.aniko.app.smoke

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.aniko.app.feature.player.SkipSegmentButton
import com.aniko.model.SkipSegment
import com.aniko.model.SkipSegmentKind
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.RuStrings
import com.aniko.ui.theme.AppTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * P17.T1 — кнопка «Пропустить опенинг» поверх кадра: доступна скринридеру по своей подписи, нажатие
 * доходит до обработчика, а сама пилюля читается и на светлом, и на тёмном кадре. Рендеры
 * сбрасываются в `composeApp/build/reports/skipButton/` для глазной сверки.
 */
@OptIn(ExperimentalTestApi::class)
class SkipSegmentButtonSmokeTest {
    private val opening = SkipSegment(SkipSegmentKind.OPENING, 3_000, 93_000)

    @Test
    fun clickReachesHandlerAndButtonIsAccessible() =
        runSkikoComposeUiTest(size = Size(480f, 270f), density = Density(1f)) {
            var skipped = 0
            setContent { Scene(frame = Color.Black) { skipped++ } }

            onNodeWithContentDescription(RuStrings.playerSkipOpening).performClick()

            assertEquals(1, skipped)
            saveFrame(captureToImage(), "skip_on_dark.png")
        }

    @Test
    fun rendersOverLightFrame() =
        runSkikoComposeUiTest(size = Size(480f, 270f), density = Density(1f)) {
            setContent { Scene(frame = Color(0xFFEFF3FA)) {} }
            onNodeWithContentDescription(RuStrings.playerSkipOpening).assertExists()
            saveFrame(captureToImage(), "skip_on_light.png")
        }

    @androidx.compose.runtime.Composable
    private fun Scene(
        frame: Color,
        onSkip: () -> Unit,
    ) {
        AppTheme(darkTheme = true) {
            CompositionLocalProvider(LocalStrings provides RuStrings) {
                Box(
                    modifier = Modifier.fillMaxSize().background(frame).padding(16.dp),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    SkipSegmentButton(segment = opening, strings = RuStrings, onSkip = onSkip)
                }
            }
        }
    }

    private fun saveFrame(
        frame: ImageBitmap,
        fileName: String,
    ) {
        val pixels = frame.toPixelMap().buffer
        val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, frame.width, frame.height, pixels, 0, frame.width)
        val out = File("build/reports/skipButton", fileName)
        out.parentFile?.mkdirs()
        ImageIO.write(image, "png", out)
    }
}
