package com.aniko.app.feature.television

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TelevisionTextFieldNavigationTest {
    @Test
    fun verticalKeysLeaveTextFieldThroughFocusSystem() {
        assertEquals(FocusDirection.Up, televisionTextFieldFocusDirection(Key.DirectionUp))
        assertEquals(FocusDirection.Down, televisionTextFieldFocusDirection(Key.DirectionDown))
    }

    @Test
    fun editingAndActivationKeysKeepTheirDefaultBehavior() {
        assertNull(televisionTextFieldFocusDirection(Key.DirectionLeft))
        assertNull(televisionTextFieldFocusDirection(Key.DirectionRight))
        assertNull(televisionTextFieldFocusDirection(Key.DirectionCenter))
        assertNull(televisionTextFieldFocusDirection(Key.Enter))
        assertNull(televisionTextFieldFocusDirection(Key.Backspace))
    }
}
