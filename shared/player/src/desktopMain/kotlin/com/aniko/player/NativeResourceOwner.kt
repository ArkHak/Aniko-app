package com.aniko.player

/** Owns an asynchronous native allocation before its UI state can be committed. */
internal class NativeResourceOwner<T : Any>(
    private val release: (T) -> Unit,
) {
    private var closed = false
    private var resource: T? = null

    /** A rejected late allocation is immediately released rather than published to a disposed UI. */
    fun adopt(value: T): Boolean {
        val accepted =
            synchronized(this) {
                if (closed || resource != null) {
                    false
                } else {
                    resource = value
                    true
                }
            }
        if (!accepted) release(value)
        return accepted
    }

    fun close() {
        val owned =
            synchronized(this) {
                closed = true
                resource.also { resource = null }
            }
        owned?.let(release)
    }
}
