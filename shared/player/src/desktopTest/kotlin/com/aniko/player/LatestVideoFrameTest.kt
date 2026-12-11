package com.aniko.player

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LatestVideoFrameTest {
    @Test
    fun nativePixelsAreCopiedWithStrideAndSourcePositionIsUntouched() {
        val frames = LatestVideoFrame()
        val token = frames.configure(1, 2)
        val source = ByteBuffer.wrap(byteArrayOf(1, 2, 3, 4, 99, 99, 99, 99, 5, 6, 7, 8))
        source.position(2)
        assertTrue(frames.offer(token, source, 8))
        source.put(0, 77)
        val frame = checkNotNull(frames.take())
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), frame.bytes)
        assertEquals(2, source.position())
    }

    @Test
    fun leasedFrameIsNeverOverwrittenWhileNewerFramesReplacePendingSlot() {
        val frames = LatestVideoFrame()
        val token = frames.configure(1, 1)
        frames.offer(token, ByteBuffer.wrap(byteArrayOf(1, 1, 1, 1)), 4)
        val leased = checkNotNull(frames.take())
        repeat(50) { index ->
            assertTrue(frames.offer(token, ByteBuffer.wrap(ByteArray(4) { index.toByte() }), 4))
        }
        assertContentEquals(byteArrayOf(1, 1, 1, 1), leased.bytes)
        assertContentEquals(ByteArray(4) { 49 }, checkNotNull(frames.take()).bytes)
        frames.recycle(leased)
    }

    @Test
    fun resolutionChangeRejectsOldCallbacksAndOldLeases() {
        val frames = LatestVideoFrame()
        val oldToken = frames.configure(1, 1)
        frames.offer(oldToken, ByteBuffer.allocate(4), 4)
        val oldFrame = checkNotNull(frames.take())
        val newToken = frames.configure(2, 1)
        frames.recycle(oldFrame)
        assertFalse(frames.offer(oldToken, ByteBuffer.allocate(4), 4))
        assertTrue(frames.offer(newToken, ByteBuffer.allocate(8), 8))
        assertEquals(8, checkNotNull(frames.take()).bytes.size)
    }

    @Test
    fun disposalRejectsLateNativeCallbacksAndFormatChanges() {
        val frames = LatestVideoFrame()
        val token = frames.configure(1, 1)
        frames.close()
        assertFalse(frames.offer(token, ByteBuffer.allocate(4), 4))
        assertEquals(-1L, frames.configure(1, 1))
        assertNull(frames.take())
    }

    @Test
    fun shortStrideAndShortNativeBufferAreRejected() {
        val frames = LatestVideoFrame()
        val token = frames.configure(2, 2)
        assertFalse(frames.offer(token, ByteBuffer.allocate(16), 4))
        assertFalse(frames.offer(token, ByteBuffer.allocate(15), 8))
        assertFalse(frames.hasFrame())
    }
}
