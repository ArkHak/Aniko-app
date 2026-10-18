package com.aniko.database.store

import com.aniko.database.AnikoDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** [UserDataStore] поверх группы `clearAll` из `UserData.sq` — одна транзакция. */
class SqlDelightUserDataStore(
    private val database: AnikoDatabase,
    private val dispatcher: CoroutineDispatcher,
) : UserDataStore {
    override suspend fun clearAll() {
        withContext(dispatcher) { database.userDataQueries.clearAll() }
    }
}
