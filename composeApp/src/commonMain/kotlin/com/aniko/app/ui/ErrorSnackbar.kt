package com.aniko.app.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import com.aniko.model.AnixError
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.Strings
import kotlinx.coroutines.launch

/**
 * Общий хост снекбаров приложения (тот, что под всем каркасом в `AnixSessionGate`). Экраны
 * показывают через него одноразовые ошибки `…Effect.ShowError` — раньше хост был приватным, и
 * эти эффекты молча выбрасывались (P18.T21). `null` — вне каркаса (превью, изолированные тесты
 * экранов): ошибка не показывается, как и раньше.
 */
val LocalAppSnackbarHostState = staticCompositionLocalOf<SnackbarHostState?> { null }

/**
 * Показ ошибки снекбаром общего хоста. Текст выбирает экран через i18n ([toUserMessage]),
 * ViewModel отдаёт только доменную [AnixError] (P2.T10).
 */
@Composable
fun rememberErrorSnackbar(): (AnixError) -> Unit {
    val hostState = LocalAppSnackbarHostState.current
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    return remember(hostState, strings, scope) {
        { error -> hostState?.let { host -> scope.launch { host.showSnackbar(error.toUserMessage(strings)) } } }
    }
}

/**
 * Текст ошибки для пользователя (снекбар, состояние ошибки списка). `AnixError.message` —
 * технический текст для логов, не для UI. Специфичный текст только у `Network`/`Unauthorized`,
 * остальное — нейтральное «Не удалось загрузить».
 */
fun AnixError.toUserMessage(strings: Strings): String =
    when (this) {
        is AnixError.Network -> strings.commonErrorNoConnection
        is AnixError.Unauthorized -> strings.commonErrorUnauthorized
        else -> strings.homeSectionLoadError
    }
