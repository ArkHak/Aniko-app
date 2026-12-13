package com.aniko.data.tv

import com.aniko.data.api.apiCall
import com.aniko.model.TvProgram
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

/** Общедоступная EPG-метаинформация; авторизация для неё не требуется. */
interface TvGuideApi {
    /** Программа [channelId] в полуоткрытом диапазоне UNIX-времени [fromEpochSeconds]..[toEpochSeconds]. */
    suspend fun guide(
        channelId: String,
        fromEpochSeconds: Long,
        toEpochSeconds: Long,
    ): List<TvProgram>
}

/** Клиент публичного `GET /api/v1/tv/live/channels/{id}/epg` сервиса deep. */
class PublicTvGuideApi(
    private val client: HttpClient,
) : TvGuideApi {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun guide(
        channelId: String,
        fromEpochSeconds: Long,
        toEpochSeconds: Long,
    ): List<TvProgram> =
        apiCall {
            val body =
                client
                    .get("$TV_GUIDE_URL/channels/$channelId/epg") {
                        parameter("from", fromEpochSeconds)
                        parameter("to", toEpochSeconds)
                    }.bodyAsText()
            json.decodeFromString<TvGuideResponseDto>(body).programmes.map { it.toDomain() }
        }

    private fun TvProgramDto.toDomain(): TvProgram =
        TvProgram(
            start = Instant.parse(start),
            end = Instant.parse(end),
            title = title,
            subtitle = subtitle,
            ageRating = ageRating,
        )

    private companion object {
        const val TV_GUIDE_URL = "https://api.deep-ent.ru/api/v1/tv/live"
    }
}

@Serializable
private data class TvGuideResponseDto(
    val programmes: List<TvProgramDto> = emptyList(),
)

@Serializable
private data class TvProgramDto(
    val start: String,
    val end: String,
    val title: String,
    val subtitle: String? = null,
    val ageRating: String? = null,
)
