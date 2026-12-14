package com.aniko.data.session

import com.aniko.data.playerposition.LocalPlayerPositionStore
import com.aniko.data.playerposition.PositionKey
import com.aniko.database.store.UserDataStore
import com.russhwolf.settings.MapSettings
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserDataCleanerTest {
    private class CountingUserDataStore : UserDataStore {
        var clears = 0

        override suspend fun clearAll() {
            clears++
        }
    }

    private val settings = MapSettings()
    private val store = CountingUserDataStore()
    private var stateResets = 0
    private val cleaner = UserDataCleaner(settings, store, listOf(SessionScopedState { stateResets++ }))

    @Test
    fun claimFor_unknownOwner_wipes() =
        runTest {
            cleaner.claimFor(1)

            assertEquals(1, store.clears)
            assertEquals(1, stateResets)
        }

    @Test
    fun claimFor_sameOwnerAfterExpiredSession_keepsData() =
        runTest {
            cleaner.claimFor(1)
            // 401/403 сбрасывает только сессию — тот же пользователь входит снова со своей очередью.
            cleaner.claimFor(1)

            assertEquals(1, store.clears)
        }

    @Test
    fun claimFor_otherOwner_wipes() =
        runTest {
            cleaner.claimFor(1)
            cleaner.claimFor(2)

            assertEquals(2, store.clears)
            assertEquals(2, stateResets)
        }

    @Test
    fun clear_wipesAndForgetsOwner() =
        runTest {
            cleaner.claimFor(1)
            cleaner.clear()
            cleaner.claimFor(1)

            assertEquals(3, store.clears)
        }

    @Test
    fun positionsBelongToOneAccount() =
        runTest {
            val positions = LocalPlayerPositionStore(settings)
            val key = PositionKey(1, 2, 3)
            cleaner.claimFor(1)
            positions.save(key, 9_000)
            cleaner.claimFor(1)
            assertEquals(key, positions.recent().single().key)
            cleaner.claimFor(2)
            assertNull(positions.load(key))
            assertTrue(positions.recent().isEmpty())
            positions.save(key, 8_000)
            cleaner.clear()
            assertNull(positions.load(key))
            assertTrue(positions.recent().isEmpty())
        }
}
