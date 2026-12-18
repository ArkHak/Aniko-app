package com.aniko.app

/**
 * Android can serve a provider query before Application.onCreate has finished.
 * Publish readiness only after Koin has registered every module. A query arriving
 * earlier must return immediately and request a refresh once startup completes.
 */
internal class GlintStartup {
    private var ready = false
    private var pending = false

    @Synchronized
    private fun canRead(): Boolean {
        if (!ready) pending = true
        return ready
    }

    fun <T : Any> readIfReady(read: () -> T): T? = if (canRead()) read() else null

    @Synchronized
    fun markReady(): Boolean {
        ready = true
        val refresh = pending
        pending = false
        return refresh
    }
}
