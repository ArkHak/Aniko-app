package com.aniko.data.session

import com.aniko.data.playerposition.LocalPlayerPositionStore
import com.aniko.database.store.UserDataStore
import com.russhwolf.settings.Settings

/**
 * Состояние в памяти, привязанное к аккаунту (например, правки текущей сессии в
 * `LibraryRepository`), — сбрасывается вместе с локальной БД в [UserDataCleaner].
 */
fun interface SessionScopedState {
    /** Забывает всё, что относится к текущему аккаунту. */
    fun clearSessionState()
}

/**
 * Не даёт данным одного аккаунта пережить выход из него и попасть к следующему.
 *
 * Локальная БД — источник правды для членства в списках, прогресса и офлайн-очереди, а
 * [SessionStore] при выходе сбрасывает только токен. Без очистки следующий вошедший видел бы чужие
 * списки, а очередь синхронизации отправила бы чужие правки на сервер уже под его токеном.
 *
 * Владелец данных ([KEY_DATA_OWNER]) запоминается отдельно от `profileId` сессии, потому что
 * переживает её сброс по 401/403 ([SessionStore.onUnauthorized]): если после протухшего токена
 * входит тот же пользователь, его неотправленные офлайн-правки сохраняются.
 */
class UserDataCleaner(
    private val settings: Settings,
    private val userDataStore: UserDataStore,
    private val sessionScopedStates: List<SessionScopedState>,
    private val positions: LocalPlayerPositionStore = LocalPlayerPositionStore(settings),
) {
    /** Явный выход из аккаунта: стирает данные аккаунта и забывает владельца. */
    suspend fun clear() {
        wipe()
        settings.remove(KEY_DATA_OWNER)
    }

    /**
     * Вызывается при входе ДО сохранения токена (то есть до того, как воркер синхронизации
     * сможет дренировать очередь под новым токеном). Если данные принадлежат другому аккаунту
     * или их владелец неизвестен (установка до появления этой проверки), они стираются.
     */
    suspend fun claimFor(profileId: Long) {
        if (settings.getLongOrNull(KEY_DATA_OWNER) != profileId) wipe()
        settings.putLong(KEY_DATA_OWNER, profileId)
    }

    private suspend fun wipe() {
        positions.clearAll()
        userDataStore.clearAll()
        sessionScopedStates.forEach { it.clearSessionState() }
    }

    private companion object {
        const val KEY_DATA_OWNER = "auth.data_owner_profile_id"
    }
}
