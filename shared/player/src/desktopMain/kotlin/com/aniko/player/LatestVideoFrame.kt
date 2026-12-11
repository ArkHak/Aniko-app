package com.aniko.player

import java.nio.ByteBuffer

/** Three owned buffers; a native frame is copied before its callback returns. */
internal class LatestVideoFrame {
    private var closed = false
    private var generation = 0L
    private var width = 0
    private var height = 0
    private var pending: ByteArray? = null
    private val free = mutableListOf<ByteArray>()
    private var dirty = false

    @Synchronized
    fun configure(
        width: Int,
        height: Int,
    ): Long {
        if (closed) return -1
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_FRAME_BYTES / RV32_BYTES_PER_PIXEL)
        generation++
        this.width = width
        this.height = height
        pending = null
        free.clear()
        repeat(SLOT_COUNT) { free += ByteArray(width * height * RV32_BYTES_PER_PIXEL) }
        dirty = false
        return generation
    }

    @Synchronized
    fun offer(
        token: Long,
        source: ByteBuffer,
        pitch: Int,
    ): Boolean {
        if (!accepts(token, source, pitch) || free.isEmpty()) return false
        val target = free.removeAt(free.lastIndex)
        val input = source.duplicate()
        for (row in 0 until height) {
            input.position(row * pitch)
            input.get(target, row * width * RV32_BYTES_PER_PIXEL, width * RV32_BYTES_PER_PIXEL)
        }
        pending?.let { free += it }
        pending = target
        dirty = true
        return true
    }

    private fun accepts(
        token: Long,
        source: ByteBuffer,
        pitch: Int,
    ): Boolean {
        val rowBytes = width * RV32_BYTES_PER_PIXEL
        val hasEnoughPixels = source.limit().toLong() >= (height - 1L) * pitch + rowBytes
        val isCurrent = !closed && token == generation
        val validSize = pitch >= rowBytes && hasEnoughPixels
        return isCurrent && validSize
    }

    /** Hands an owned slot to the renderer; it cannot be overwritten until recycled. */
    @Synchronized
    fun take(): Frame? {
        if (closed || !dirty) return null
        val frame = Frame(width, height, generation, checkNotNull(pending))
        pending = null
        dirty = false
        return frame
    }

    @Synchronized
    fun recycle(frame: Frame) {
        if (!closed && frame.generation == generation) free += frame.bytes
    }

    internal class Frame(
        val width: Int,
        val height: Int,
        val generation: Long,
        val bytes: ByteArray,
    )

    @Synchronized
    fun hasFrame(): Boolean = !closed && dirty

    @Synchronized
    fun close() {
        closed = true
        generation++
        pending = null
        free.clear()
        dirty = false
    }

    private companion object {
        const val SLOT_COUNT = 3
        const val MAX_FRAME_BYTES = 256L * 1024 * 1024
    }
}

internal const val RV32_BYTES_PER_PIXEL = 4
