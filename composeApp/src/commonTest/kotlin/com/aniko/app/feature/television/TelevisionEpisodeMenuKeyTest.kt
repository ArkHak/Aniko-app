package com.aniko.app.feature.television

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Контекстная кнопка пульта меняет watched, не перехватывая обычную навигацию и запуск. */
class TelevisionEpisodeMenuKeyTest {
    @Test
    fun menuKeyTogglesWatchedWithoutConsumingNavigation() {
        assertTrue(isTelevisionEpisodeMenuKey(Key.Menu))
        assertFalse(isTelevisionEpisodeMenuKey(Key.DirectionCenter))
        assertFalse(isTelevisionEpisodeMenuKey(Key.Enter))
        assertFalse(isTelevisionEpisodeMenuKey(Key.DirectionLeft))
        assertFalse(isTelevisionEpisodeMenuKey(Key.DirectionRight))
    }
}
