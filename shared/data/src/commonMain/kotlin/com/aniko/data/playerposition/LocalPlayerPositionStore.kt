package com.aniko.data.playerposition

import com.russhwolf.settings.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock

/**
 * Ключ для сохранённой позиции плеера.
 *
 * Позиция привязана к конкретному выпуску, источнику и серии — один и тот же ordinal серии
 * в разных источниках может вести на разные фрагменты, поэтому ключ включает все три
 * компонента.
 */
@Serializable
data class PositionKey(
    val releaseId: Int,
    val sourceId: Int,
    val episodeOrdinal: Int,
)

/** Точка продолжения просмотра. Позиция, длительность и время записи заданы в миллисекундах. */
@Serializable
data class RecentPosition(
    val key: PositionKey,
    val positionMs: Long,
    val durationMs: Long,
    val updated: Long,
)

/** Точки продолжения по сериям и ограниченный список последних незавершённых тайтлов. */
class LocalPlayerPositionStore(
    private val settings: Settings,
    private val clock: Clock = Clock.System,
) {
    private val mutex = Mutex()

    /** Запоминает позицию серии и поднимает тайтл наверх списка продолжения. */
    suspend fun save(
        key: PositionKey,
        positionMs: Long,
        durationMs: Long? = null,
    ) {
        mutex.withLock {
            settings.putLong(key.toSettingsKey(), positionMs)
            if (positionMs >= MIN_POSITION_MS) {
                val entry = RecentPosition(key, positionMs, durationMs ?: 0L, clock.now().toEpochMilliseconds())
                val others = readIndex().filterNot { it.key.releaseId == key.releaseId }
                writeIndex((listOf(entry) + others).take(MAX_RECENT))
            } else {
                removeFromIndex(key)
            }
        }
    }

    /** Позиция в миллисекундах, в том числе из версий без индекса. */
    suspend fun load(key: PositionKey): Long? = settings.getLongOrNull(key.toSettingsKey())

    /** Последние незавершённые тайтлы, от свежих к старым. */
    suspend fun recent(): List<RecentPosition> = mutex.withLock { readIndex() }

    /** Убирает досмотренную или сброшенную серию, сохраняя остальные точки продолжения. */
    suspend fun clear(key: PositionKey) {
        mutex.withLock {
            settings.remove(key.toSettingsKey())
            removeFromIndex(key)
        }
    }

    /** Очищает позиции текущего аккаунта при выходе или смене пользователя. */
    internal suspend fun clearAll() {
        mutex.withLock {
            settings.keys.filter { it.startsWith(PREFIX) }.forEach(settings::remove)
        }
    }

    private fun removeFromIndex(key: PositionKey) {
        val entries = readIndex()
        if (entries.any { it.key == key }) writeIndex(entries.filterNot { it.key == key })
    }

    private fun readIndex(): List<RecentPosition> {
        val raw = settings.getStringOrNull(INDEX) ?: return emptyList()
        return runCatching { Json.decodeFromString<List<RecentPosition>>(raw) }.getOrDefault(emptyList())
    }

    private fun writeIndex(entries: List<RecentPosition>) {
        settings.putString(INDEX, Json.encodeToString(entries))
    }

    private fun PositionKey.toSettingsKey(): String = "$PREFIX$releaseId.$sourceId.$episodeOrdinal"

    private companion object {
        const val PREFIX = "player.position."
        const val INDEX = "${PREFIX}recent"
        const val MAX_RECENT = 30
        const val MIN_POSITION_MS = 5_000L
    }
}
