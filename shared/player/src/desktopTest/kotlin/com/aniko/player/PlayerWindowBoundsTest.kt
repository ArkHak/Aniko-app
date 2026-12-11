package com.aniko.player

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerWindowBoundsTest {
    @Test
    fun firstValidMeasurementInitialisesWindowAndInvalidTicksDoNotResizeIt() {
        val published = mutableListOf<Rect?>()
        val first = Rect(10f, 20f, 810f, 620f)
        val resized = Rect(10f, 20f, 1010f, 720f)

        publishPlayerWindowBounds(Rect.Zero, published::add)
        assertTrue(published.isEmpty())
        publishPlayerWindowBounds(first, published::add)
        publishPlayerWindowBounds(Rect(0f, 0f, Float.POSITIVE_INFINITY, 600f), published::add)
        publishPlayerWindowBounds(Rect.Zero, published::add)
        assertEquals(listOf<Rect?>(first), published)
        publishPlayerWindowBounds(resized, published::add)
        assertEquals(listOf<Rect?>(first, resized), published)
    }

    @Test
    fun transientZeroSizeCannotInitialisePlayerWindow() {
        assertFalse(Rect(10f, 20f, 10f, 400f).isUsablePlayerWindowBounds())
        assertFalse(Rect(10f, 20f, 800f, 20f).isUsablePlayerWindowBounds())
        assertFalse(Rect.Zero.isUsablePlayerWindowBounds())
    }

    @Test
    fun invalidCoordinatesCannotReachNativeWindowSizing() {
        assertFalse(Rect(Float.NaN, 0f, 800f, 600f).isUsablePlayerWindowBounds())
        assertFalse(Rect(0f, 0f, Float.POSITIVE_INFINITY, 600f).isUsablePlayerWindowBounds())
        assertFalse(Rect(800f, 0f, 0f, 600f).isUsablePlayerWindowBounds())
    }

    @Test
    fun validBoundsMayBeOnDisplayWithNegativeOrigin() {
        assertTrue(Rect(-1920f, -100f, -1120f, 500f).isUsablePlayerWindowBounds())
        assertTrue(Rect(10f, 20f, 810f, 620f).isUsablePlayerWindowBounds())
    }
}
