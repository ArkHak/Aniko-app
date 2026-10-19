package com.aniko.app.a11y

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.aniko.ui.component.AnixEmptyState
import com.aniko.ui.component.AnixErrorState
import com.aniko.ui.component.ChipRow
import com.aniko.ui.i18n.EnStrings
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * P18.T6: подписанные для скринридера кнопки и чипы общих компонентов остаются нажимаемыми —
 * узел с подписью несёт `OnClick` и вызывает то же действие, что и касание. Раньше подпись
 * ставилась через `clearAndSetSemantics` в `modifier` M3-компонента, и он стирал `OnClick`
 * (регрессии ловит detekt-правило `ClearedSemanticsOnClickable`).
 */
@OptIn(ExperimentalTestApi::class)
class ScreenReaderClickActionsTest {
    @Test
    fun errorStateRetry_isClickableByScreenReader() =
        runSkikoComposeUiTest {
            var retries = 0
            setContent {
                AppTheme {
                    CompositionLocalProvider(LocalStrings provides EnStrings) {
                        AnixErrorState(message = "Boom", onRetry = { retries++ })
                    }
                }
            }

            onNodeWithContentDescription("Retry").assertHasClickAction().performSemanticsAction(SemanticsActions.OnClick)
            // Дать доиграть анимациям нажатия: иначе их корутина на Main переживает тест и роняет
            // следующий `runTest` («uncaught exceptions before the test started»).
            waitForIdle()

            assertEquals(1, retries)
        }

    @Test
    fun emptyStateAction_isClickableByScreenReader() =
        runSkikoComposeUiTest {
            var clicks = 0
            setContent {
                AppTheme { AnixEmptyState(message = "Nothing", actionLabel = "Browse", onAction = { clicks++ }) }
            }

            onNodeWithContentDescription("Browse").assertHasClickAction().performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()

            assertEquals(1, clicks)
        }

    @Test
    fun chipRowChip_isClickableByScreenReader() =
        runSkikoComposeUiTest {
            val clicked = mutableListOf<String>()
            setContent {
                AppTheme {
                    ChipRow(
                        items = listOf("TV", "Movie"),
                        isSelected = { it == "TV" },
                        label = { it },
                        onClick = { clicked += it },
                    )
                }
            }

            onNodeWithContentDescription("Movie").assertHasClickAction().performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()

            assertEquals(listOf("Movie"), clicked)
        }
}
