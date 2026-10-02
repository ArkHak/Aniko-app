package com.aniko.data.skiptimes

import com.aniko.model.SkipSegment
import com.aniko.model.SkipSegmentKind
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Кандидат из поиска Shikimori — только поля, нужные для сопоставления (см. [pickMalId]). */
@Serializable
data class ShikimoriAnimeDto(
    /** Id Shikimori — он же MAL id (Shikimori импортирует базу MyAnimeList с теми же id). */
    val id: Int,
    /** Ромадзи/оригинальное название — сравнивается с `title_original` Anixart. */
    val name: String? = null,
    /** Дата начала показа `YYYY-MM-DD`; у анонсов бывает `null`. */
    @SerialName("aired_on") val airedOn: String? = null,
    /** Число серий; `0` — неизвестно (онгоинги). */
    val episodes: Int? = null,
)

@Serializable
private data class AniSkipResponseDto(
    val found: Boolean = false,
    val results: List<AniSkipResultDto> = emptyList(),
)

@Serializable
private data class AniSkipResultDto(
    val interval: AniSkipIntervalDto,
    @SerialName("skipType") val skipType: String,
    @SerialName("episodeLength") val episodeLength: Double? = null,
)

@Serializable
private data class AniSkipIntervalDto(
    @SerialName("startTime") val startTime: Double,
    @SerialName("endTime") val endTime: Double,
)

/**
 * Внешние источники P17.T1. Интерфейс — ради тестов репозитория (фейк без мока `HttpClient`).
 * Исключения сети пробрасываются: решение «fail-open» принимает [SkipTimesRepository].
 */
interface SkipTimesApi {
    /** Поиск тайтла в Shikimori по названию; порядок — релевантность по версии Shikimori. */
    suspend fun searchAnime(query: String): List<ShikimoriAnimeDto>

    /**
     * Таймкоды опенинга/эндинга серии [episode] тайтла [malId] из AniSkip. Пустой список — для
     * серии в базе ничего нет (AniSkip отвечает на это 404, это штатный исход, не ошибка).
     */
    suspend fun skipTimes(
        malId: Int,
        episode: Int,
    ): List<SkipSegment>
}

/**
 * [SkipTimesApi] поверх публичных `shikimori.one/api/animes` и `api.aniskip.com/v2/skip-times`.
 * Клиент — отдельный, без токена Anixart (см. `createSkipTimesHttpClient` в `shared/network`).
 */
class PublicSkipTimesApi(
    private val client: HttpClient,
) : SkipTimesApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun searchAnime(query: String): List<ShikimoriAnimeDto> {
        val body =
            client
                .get(SHIKIMORI_SEARCH_URL) {
                    parameter("search", query)
                    parameter("limit", SEARCH_LIMIT)
                }.bodyAsText()
        return json.decodeFromString<List<ShikimoriAnimeDto>>(body)
    }

    override suspend fun skipTimes(
        malId: Int,
        episode: Int,
    ): List<SkipSegment> {
        val response = fetchSkipTimes(malId, episode)?.let { json.decodeFromString<AniSkipResponseDto>(it) }
        return if (response?.found == true) response.results.mapNotNull { it.toSegment() } else emptyList()
    }

    /** Тело ответа AniSkip или `null`, если для серии таймкодов нет (404 — штатный исход). */
    private suspend fun fetchSkipTimes(
        malId: Int,
        episode: Int,
    ): String? =
        try {
            client
                .get("$ANISKIP_URL/$malId/$episode") {
                    parameter("types", "op")
                    parameter("types", "ed")
                    // 0 — «длина серии неизвестна»: AniSkip отдаёт таймкоды без фильтра по длине;
                    // правдоподобие против реальной длительности проверяет плеер.
                    parameter("episodeLength", 0)
                }.bodyAsText()
        } catch (e: ClientRequestException) {
            if (e.response.status == HttpStatusCode.NotFound) null else throw e
        }

    private fun AniSkipResultDto.toSegment(): SkipSegment? {
        val kind =
            when (skipType) {
                "op" -> SkipSegmentKind.OPENING
                "ed" -> SkipSegmentKind.ENDING
                else -> return null
            }
        val start = (interval.startTime * MILLIS_IN_SECOND).toLong().coerceAtLeast(0L)
        val end = (interval.endTime * MILLIS_IN_SECOND).toLong()
        val length = episodeLength?.takeIf { it > 0 }?.let { (it * MILLIS_IN_SECOND).toLong() }
        return if (end > start) SkipSegment(kind, start, end, length) else null
    }

    private companion object {
        const val SHIKIMORI_SEARCH_URL = "https://shikimori.one/api/animes"
        const val ANISKIP_URL = "https://api.aniskip.com/v2/skip-times"
        const val SEARCH_LIMIT = 8
        const val MILLIS_IN_SECOND = 1_000.0
    }
}
