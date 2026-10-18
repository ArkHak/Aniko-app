package com.aniko.data.sync

import com.aniko.database.store.ListMembershipStore
import com.aniko.model.ListMembership
import com.aniko.model.ListStatus
import com.aniko.model.ReleaseId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

/**
 * In-memory [ListMembershipStore] для тестов трека C и реактивных вкладок «Мои списки».
 *
 * Реактивен (backed by [MutableStateFlow], а не `flowOf(снимок)`) по той же причине, что и
 * `FakeReleaseCacheStore`: подписчики ([observeAll] — источник правды экрана списков, [observeStatus]
 * — `SyncQueueWorker.resolveRemovalStatus`) обязаны увидеть запись, сделанную ПОСЛЕ подписки,
 * иначе тест «переложил релиз → он переехал между вкладками» проверял бы не то поведение.
 */
class FakeListMembershipStore : ListMembershipStore {
    private val rows = MutableStateFlow<Map<ReleaseId, ListMembership>>(emptyMap())

    /** Аналог непустого `status_updated_at`/`favorite_updated_at`: значение уже известно. */
    private val knownStatus = mutableSetOf<ReleaseId>()
    private val knownFavorite = mutableSetOf<ReleaseId>()

    /** Тестовый сеттер — имитирует то, что локальный стор уже "знает" статус до вызова [drain][SyncQueueWorker.drain]. */
    fun seedStatus(
        releaseId: ReleaseId,
        status: ListStatus?,
    ) {
        knownStatus += releaseId
        update(releaseId) { it.copy(status = status) }
    }

    override fun observeStatus(releaseId: ReleaseId): Flow<ListStatus?> = rows.map { it[releaseId]?.status }

    override fun observeAll(): Flow<Map<ReleaseId, ListMembership>> = rows.asStateFlow()

    override suspend fun setStatus(
        releaseId: ReleaseId,
        status: ListStatus?,
        updatedAt: Instant,
    ) {
        knownStatus += releaseId
        update(releaseId) { it.copy(status = status) }
    }

    override fun observeFavorite(releaseId: ReleaseId): Flow<Boolean> = rows.map { it[releaseId]?.isFavorite ?: false }

    override suspend fun setFavorite(
        releaseId: ReleaseId,
        isFavorite: Boolean,
        updatedAt: Instant,
    ) {
        knownFavorite += releaseId
        update(releaseId) { it.copy(isFavorite = isFavorite) }
    }

    /**
     * Как реальный SQL `initFromServer`: заводит строку, а в существующей заполняет только
     * «неизвестные» поля — заведённые сервером с пустым значением (`status == null`,
     * `isFavorite == false`) и ещё не тронутые локальной правкой.
     */
    override suspend fun initFromServer(
        releaseId: ReleaseId,
        status: ListStatus?,
        isFavorite: Boolean,
        fetchedAt: Instant,
        authoritative: Boolean,
    ) {
        val existing = rows.value[releaseId]
        val fillStatus = (authoritative || status != null) && releaseId !in knownStatus
        val fillFavorite = (authoritative || isFavorite) && releaseId !in knownFavorite
        if (fillStatus) knownStatus += releaseId
        if (fillFavorite) knownFavorite += releaseId
        val base = existing ?: ListMembership(status, isFavorite)
        rows.value =
            rows.value + (
                releaseId to
                    base.copy(
                        status = if (fillStatus) status else base.status,
                        isFavorite = if (fillFavorite) isFavorite else base.isFavorite,
                    )
            )
    }

    override suspend fun isStatusKnown(releaseId: ReleaseId): Boolean = releaseId in knownStatus

    private fun update(
        releaseId: ReleaseId,
        block: (ListMembership) -> ListMembership,
    ) {
        rows.value = rows.value + (releaseId to block(rows.value[releaseId] ?: ListMembership()))
    }
}
