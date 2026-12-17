package com.aniko.app.feature.player

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Пульт не должен превращать навигацию D-pad по кнопкам в безусловную перемотку. */
class TelevisionKeyActionTest {
    @Test
    fun mediaKeysMapToPlaybackActions() {
        assertEquals(TelevisionKeyAction.TOGGLE_PLAY_PAUSE, televisionKeyAction(Key.MediaPlayPause))
        assertEquals(TelevisionKeyAction.PLAY, televisionKeyAction(Key.MediaPlay))
        assertEquals(TelevisionKeyAction.PAUSE, televisionKeyAction(Key.MediaPause))
        assertEquals(TelevisionKeyAction.SEEK_FORWARD, televisionKeyAction(Key.MediaFastForward))
        assertEquals(TelevisionKeyAction.SEEK_BACKWARD, televisionKeyAction(Key.MediaRewind))
        assertEquals(TelevisionKeyAction.NEXT_EPISODE, televisionKeyAction(Key.MediaNext))
        assertEquals(TelevisionKeyAction.PREVIOUS_EPISODE, televisionKeyAction(Key.MediaPrevious))
    }

    @Test
    fun directionalAndCenterKeysRemainAvailableToFocusSystem() {
        assertNull(televisionKeyAction(Key.DirectionLeft))
        assertNull(televisionKeyAction(Key.DirectionRight))
        assertNull(televisionKeyAction(Key.DirectionUp))
        assertNull(televisionKeyAction(Key.DirectionDown))
        assertNull(televisionKeyAction(Key.DirectionCenter))
        assertNull(televisionKeyAction(Key.Enter))
    }
}
