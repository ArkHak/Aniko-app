package com.aniko.app

import com.aniko.data.api.NotificationApi
import com.aniko.data.mapper.toDomain
import com.aniko.data.playerposition.LocalPlayerPositionStore
import com.aniko.data.playerposition.RecentPosition
import com.aniko.data.repository.LibraryRepository
import com.aniko.data.voicepreference.TitleVoicePreferenceStore
import com.aniko.model.AppNotificationKind
import com.aniko.model.Release
import com.aniko.network.ApiConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.context.GlobalContext

private const val ROW_LIMIT = 12
private const val FEED_TIMEOUT_MS = 6_000L

/** Отсутствующий ключ оставляет прежний ряд на ТВ, успешный пустой ответ удаляет его. */
internal suspend fun loadGlintFeeds(): Map<String, List<GlintCard>> =
    coroutineScope {
        val koin = GlobalContext.get()
        val library = koin.get<LibraryRepository>()
        val history = async { readFeed { library.history(0).items } }
        val favorites = async { readFeed { library.currentFavorites() } }
        val episodes = async { readFeed { newEpisodes() } }
        val positions = async { readFeed { koin.get<LocalPlayerPositionStore>().recent() } }
        val watched = history.await()
        val saved = favorites.await()
        val recent = positions.await()?.take(ROW_LIMIT)
        val releases = watched.orEmpty() + saved.orEmpty()
        val notifications = episodes.await()
        buildMap {
            watched?.let { put("history", it.cards()) }
            saved?.let { put("favorites", it.cards()) }
            val canUseLibrary = watched != null && saved != null
            if (notifications != null && (notifications.isNotEmpty() || canUseLibrary)) {
                put("new_episodes", notifications.ifEmpty { releases.unwatchedEpisodes() })
            }
            if (recent != null) {
                val cards = library.continueCards(recent, releases)
                if (recent.isEmpty() || cards.isNotEmpty()) put("continue", cards)
            }
        }
    }

private fun List<Release>.unwatchedEpisodes(): List<GlintCard> =
    filter { release ->
        val watched = release.lastViewEpisode
        val released = release.episodesReleased
        watched != null && released != null && released > watched
    }.sortedByDescending { it.episodeLastUpdate }.cards()

private suspend fun LibraryRepository.continueCards(
    recent: List<RecentPosition>,
    releases: List<Release>,
): List<GlintCard> {
    val ids = recent.map { it.key.releaseId }
    val cached = readFeed { observeCachedReleases(ids).first() }
    val titles = cached.orEmpty() + releases.associateBy { it.id }
    val voices = GlobalContext.get().get<TitleVoicePreferenceStore>()
    return recent.mapNotNull { item ->
        val key = item.key
        titles[key.releaseId]?.let { release ->
            val voice = voices.load(release.id)?.takeIf { it.sourceId == key.sourceId }
            val link = "aniko://release/${release.id}/episode/${key.sourceId}/${key.episodeOrdinal}"
            GlintCard(
                id = release.id.toString(),
                title = "${release.title} · ${key.episodeOrdinal}",
                poster = release.posterUrl,
                uri = link + voice?.let { "?voice=${it.typeId}" }.orEmpty(),
                updated = item.updated,
                positionMs = item.positionMs,
                durationMs = item.durationMs,
            )
        }
    }
}

private fun List<Release>.cards(): List<GlintCard> =
    distinctBy { it.id }.take(ROW_LIMIT).map {
        GlintCard(it.id.toString(), it.title, it.posterUrl, "aniko://release/${it.id}")
    }

/** Локальные правки избранного могут ещё ждать отправки на сервер. */
private suspend fun LibraryRepository.currentFavorites(): List<Release> {
    val page = favorites(0).items
    val edited = locallyEditedReleases.value
    if (edited.isEmpty()) return page
    val memberships = observeListMemberships().first()
    val added = edited.filter { memberships[it]?.isFavorite == true }.take(ROW_LIMIT)
    val cached = observeCachedReleases(added).first()
    val remaining = page.filterNot { it.id in edited && memberships[it.id]?.isFavorite == false }
    return added.mapNotNull { cached[it] } + remaining
}

/** Только уведомления о вышедших сериях. Расписание не гарантирует факт выхода. */
private suspend fun newEpisodes(): List<GlintCard> {
    val koin = GlobalContext.get()
    val episodes =
        koin.get<NotificationApi>().all(0).content.mapNotNull { dto ->
            val event = dto.toDomain()
            val id = event.releaseId?.takeIf { it > 0 }
            val title = event.releaseTitle
            if (event.kind == AppNotificationKind.EPISODE && id != null && title != null) {
                val label = listOfNotNull(title, event.episodeName).joinToString(" · ")
                val image = dto.episode?.release?.image ?: dto.release?.image
                GlintCard(id.toString(), label, image?.posterUrl(), "aniko://release/$id")
            } else {
                null
            }
        }
    return episodes.distinctBy { it.id }.take(ROW_LIMIT)
}

private fun String.posterUrl(): String? =
    when {
        isBlank() -> null
        startsWith("https://") || startsWith("http://") -> this
        else -> ApiConfig.DEFAULT_STATIC_BASE_URL.trimEnd('/') + "/" + trimStart('/')
    }

@Suppress("TooGenericExceptionCaught")
private suspend fun <T> readFeed(load: suspend () -> T): T? =
    try {
        withTimeoutOrNull(FEED_TIMEOUT_MS) { load() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
