package com.aniko.data.playerposition

import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalPlayerPositionStoreTest {
    private val settings = MapSettings()
    private val store = LocalPlayerPositionStore(settings)
    private val first = PositionKey(1, 2, 3)

    @Test
    fun lastEpisodePerTitleSurvivesRestart() =
        runTest {
            val next = PositionKey(1, 4, 5)
            val another = PositionKey(6, 7, 8)
            store.save(first, 9_000)
            store.save(another, 5_000)
            store.save(next, 12_345, 90_000)
            val reopened = LocalPlayerPositionStore(settings)
            val recent = reopened.recent()
            assertEquals(listOf(next, another), recent.map { it.key })
            assertEquals(12_345L, recent.first().positionMs)
            assertEquals(90_000L, recent.first().durationMs)
            assertTrue(recent.first().updated > 0)
            assertEquals(9_000L, reopened.load(first))
            reopened.clear(first)
            assertEquals(recent, reopened.recent())
            reopened.clear(next)
            assertNull(reopened.load(next))
            assertEquals(another, reopened.recent().single().key)
        }

    @Test
    fun ignoresShortStartsAndRecoversFromCorruptIndex() =
        runTest {
            settings.putString("player.position.recent", "invalid")
            settings.putLong("player.position.1.2.3", 15_000)
            assertEquals(15_000L, store.load(first))
            assertTrue(store.recent().isEmpty())
            store.save(first, 12_000)
            assertEquals(first, store.recent().single().key)
            store.save(first, 4_999)
            assertTrue(store.recent().isEmpty())
        }
}
