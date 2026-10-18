package com.aniko.database.store

import app.cash.sqldelight.db.SqlDriver
import com.aniko.database.AnikoDatabase
import com.aniko.database.createTestDriver
import com.aniko.database.sync.SyncOperation
import com.aniko.database.sync.SyncOperationKind
import com.aniko.model.ListStatus
import com.aniko.model.Paged
import com.aniko.model.Release
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Очистка данных аккаунта (`UserData.sq`): всё пользовательское стёрто, кэш тайтлов сохранён. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserDataStoreTest {
    private val driver: SqlDriver = createTestDriver()
    private val database = AnikoDatabase(driver)
    private val dispatcher = UnconfinedTestDispatcher()

    private val membership = SqlDelightListMembershipStore(database, dispatcher)
    private val progress = SqlDelightEpisodeProgressStore(database, dispatcher)
    private val queue = SqlDelightSyncQueueStore(database, dispatcher)
    private val lists = SqlDelightReleaseListStore(database, dispatcher)
    private val releases = SqlDelightReleaseCacheStore(database, dispatcher)
    private val store = SqlDelightUserDataStore(database, dispatcher)

    private val now = Instant.fromEpochMilliseconds(1_000)

    @Test
    fun clearAll_removesAccountData_keepsReleaseMetadata() =
        runTest {
            releases.upsert(Release(id = 1, title = "Title"), now)
            membership.setStatus(1, ListStatus.WATCHING, now)
            membership.setFavorite(1, true, now)
            progress.setWatched(1, sourceId = 2, position = 3, isWatched = true, updatedAt = now)
            queue.enqueue(
                SyncOperation(
                    id = 0,
                    kind = SyncOperationKind.FAVORITE_SET,
                    entityKey = "favorite:1",
                    releaseId = 1,
                    boolArg = true,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            lists.replacePage("myList:1:0", Paged(listOf(1), 0, 1, 1), now)

            store.clearAll()

            assertTrue(membership.observeAll().first().isEmpty())
            assertTrue(progress.observeWatchedPositions(1, sourceId = 2).first().isEmpty())
            assertTrue(queue.observePending().first().isEmpty())
            assertNull(lists.observePage("myList:1:0").first())
            assertNull(lists.fetchedAt("myList:1:0"))
            assertNotNull(releases.observe(1).first())
            assertEquals(0L, database.syncQueueQueries.countPending().executeAsOne())
        }
}
