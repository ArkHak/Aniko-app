package com.aniko.app.feature.television

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import com.aniko.player.isAndroidTv

/**
 * На Android TV вертикальные кнопки переносят фокус между элементами, а не двигают курсор текста.
 * События KeyDown и KeyUp потребляются вместе, чтобы TextField не обработал отпускание кнопки.
 */
@Composable
internal fun Modifier.televisionTextFieldNavigation(): Modifier {
    val television = remember { isAndroidTv() }
    if (!television) return this
    val focusManager = LocalFocusManager.current
    return onPreviewKeyEvent { event ->
        val direction = televisionTextFieldFocusDirection(event.key) ?: return@onPreviewKeyEvent false
        if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction)
        true
    }
}

/** Чистый маппинг клавиш — проверяется без Android-эмулятора. */
internal fun televisionTextFieldFocusDirection(key: Key): FocusDirection? =
    when (key) {
        Key.DirectionUp -> FocusDirection.Up
        Key.DirectionDown -> FocusDirection.Down
        else -> null
    }
