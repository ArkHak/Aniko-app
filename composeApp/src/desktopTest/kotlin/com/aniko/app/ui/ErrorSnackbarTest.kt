package com.aniko.app.ui

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.runComposeUiTest
import com.aniko.model.AnixError
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.RuStrings
import kotlin.test.Test

/**
 * P18.T21: `…Effect.ShowError` экранов раньше выбрасывались (хост снекбаров был приватным).
 * Теперь ошибка уходит в общий хост приложения с текстом из i18n, а не техническим `message`.
 */
@OptIn(ExperimentalTestApi::class)
class ErrorSnackbarTest {
    @Test
    fun errorIsShownInAppSnackbarWithLocalizedText() =
        runComposeUiTest {
            val hostState = SnackbarHostState()
            var showError: ((AnixError) -> Unit)? = null
            setContent {
                CompositionLocalProvider(
                    LocalAppSnackbarHostState provides hostState,
                    LocalStrings provides RuStrings,
                ) {
                    showError = rememberErrorSnackbar()
                    SnackbarHost(hostState)
                }
            }

            runOnIdle { checkNotNull(showError)(AnixError.Network()) }

            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText(RuStrings.commonErrorNoConnection).fetchSemanticsNodes().isNotEmpty()
            }
        }
}
