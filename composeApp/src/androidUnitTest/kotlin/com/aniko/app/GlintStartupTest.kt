package com.aniko.app

import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GlintStartupTest {
    @Test
    fun earlyQueriesSkipBothStoreLookupsAndRequestOneRefresh() {
        val startup = GlintStartup()
        repeat(3) {
            assertNull(startup.readIfReady<String> { error("SessionStore not registered yet") })
        }
        assertTrue(startup.markReady())
        assertFalse(startup.markReady())
        assertEquals("snapshot", startup.readIfReady { "snapshot" })
    }

    @Test
    fun normalLaunchDoesNotStartUnrequestedSync() {
        val startup = GlintStartup()
        assertFalse(startup.markReady())
        assertEquals("snapshot", startup.readIfReady { "snapshot" })
        assertFalse(startup.markReady())
    }

    @Test
    fun concurrentProviderAndApplicationStartupCannotLoseRefresh() {
        repeat(30) {
            val startup = GlintStartup()
            val gate = CountDownLatch(1)
            val query =
                FutureTask {
                    gate.await()
                    startup.readIfReady { true } ?: false
                }
            Thread(query).start()
            gate.countDown()
            val pending = startup.markReady()
            assertEquals(!pending, query.get())
        }
    }

    @Test
    fun subsequentReadsAlwaysUseCurrentProfile() {
        val startup = GlintStartup()
        startup.markReady()
        var owner = "profile A"
        val snapshot = { owner }
        assertEquals("profile A", startup.readIfReady(snapshot))
        owner = "profile B"
        assertEquals("profile B", startup.readIfReady(snapshot))
    }
}
