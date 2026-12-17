package com.aniko.app.feature.pairing

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/** Один кадр: 4-byte big-endian length + UTF-8 JSON. Жёсткий лимит исключает memory exhaustion. */
internal object TvPairingSocketCodec {
    const val TIMEOUT_MS = 10_000
    private const val MAX_FRAME_BYTES = 16 * 1024
    private const val MIN_FRAME_BYTES = 2

    fun read(input: InputStream): String {
        val dataInput = DataInputStream(input)
        val length = dataInput.readInt()
        require(length in MIN_FRAME_BYTES..MAX_FRAME_BYTES) { "Invalid frame size" }
        return ByteArray(length).also(dataInput::readFully).toString(Charsets.UTF_8)
    }

    fun write(
        output: OutputStream,
        payload: String,
    ) {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        require(bytes.size in MIN_FRAME_BYTES..MAX_FRAME_BYTES) { "Invalid frame size" }
        DataOutputStream(output).apply {
            writeInt(bytes.size)
            write(bytes)
            flush()
        }
    }
}
