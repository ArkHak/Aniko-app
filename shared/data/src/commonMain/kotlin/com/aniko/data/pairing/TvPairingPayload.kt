package com.aniko.data.pairing

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** JSON пригоден для небольшого length-prefixed TCP-кадра; неизвестные поля запрещены. */
val TvPairingJson: Json = Json { ignoreUnknownKeys = false }

/** Зашифрованный AES-GCM запрос телефона. Открытые поля также входят в AAD шифрования. */
@Serializable
data class TvPairingRequest(
    val version: Int,
    val sessionId: String,
    val confirmationCode: String,
    val nonce: String,
    val ciphertext: String,
)

/** Ответ не содержит токен, ключ или детали внутренней ошибки. */
@Serializable
data class TvPairingResponse(
    val status: TvPairingResponseStatus,
)

enum class TvPairingResponseStatus {
    ACCEPTED,
    INVALID_REQUEST,
    EXPIRED,
    ALREADY_USED,
    INTERNAL_ERROR,
}

/** Полезная нагрузка внутри AES-GCM. `toString` намеренно скрывает токен. */
@Serializable
data class TvPairingCredentials(
    val token: String,
    val profileId: Long,
) {
    override fun toString(): String = "TvPairingCredentials(token=<redacted>, profileId=$profileId)"
}
