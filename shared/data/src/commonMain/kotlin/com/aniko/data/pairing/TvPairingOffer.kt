package com.aniko.data.pairing

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Одноразовое приглашение, закодированное в QR на Android TV.
 *
 * Содержит только адрес локального TCP-сервера, идентификатор сессии, ключ шифрования и короткий
 * код для визуальной сверки. Токена Anixart и пароля здесь нет. Ключ существует только в памяти
 * этой сессии и никогда не записывается в хранилище или журнал.
 */
data class TvPairingOffer(
    val host: String,
    val port: Int,
    val sessionId: String,
    val key: String,
    val expiresAtEpochMs: Long,
    val confirmationCode: String,
) {
    init {
        require(isValidIpv4(host)) { "Invalid host" }
        require(port in MIN_PORT..MAX_PORT) { "Invalid port" }
        require(decodeBase64Url(sessionId).size == SESSION_ID_BYTES) { "Invalid session id" }
        require(decodeBase64Url(key).size == KEY_BYTES) { "Invalid key" }
        require(expiresAtEpochMs > 0) { "Invalid expiry" }
        require(confirmationCode.length == CONFIRMATION_CODE_LENGTH && confirmationCode.all(Char::isDigit)) {
            "Invalid confirmation code"
        }
    }

    /** Каноническая форма `aniko://tv-auth?...`; все поля состоят из URL-safe символов. */
    fun encode(): String =
        buildString {
            append(URI_PREFIX)
            append("v=")
            append(PROTOCOL_VERSION)
            append("&host=")
            append(host)
            append("&port=")
            append(port)
            append("&session=")
            append(sessionId)
            append("&key=")
            append(key)
            append("&expires=")
            append(expiresAtEpochMs)
            append("&code=")
            append(confirmationCode)
        }

    /** Не выводим session id и ключ в случайный журнал через string interpolation. */
    override fun toString(): String =
        "TvPairingOffer(host=$host, port=$port, sessionId=<redacted>, key=<redacted>, " +
            "expiresAtEpochMs=$expiresAtEpochMs, confirmationCode=$confirmationCode)"

    companion object {
        const val PROTOCOL_VERSION = 1
        const val SESSION_TTL_MS = 120_000L
        const val SESSION_ID_BYTES = 16
        const val KEY_BYTES = 32
        const val CONFIRMATION_CODE_LENGTH = 6
        private const val URI_PREFIX = "aniko://tv-auth?"
        private const val MIN_PORT = 1
        private const val MAX_PORT = 65_535

        /** Строго разбирает только канонический QR Aniko, без неизвестных/повторных параметров. */
        fun decode(value: String): TvPairingOffer {
            try {
                require(value.startsWith(URI_PREFIX)) { "Unexpected scheme" }
                val parameters = linkedMapOf<String, String>()
                value.removePrefix(URI_PREFIX).split('&').forEach { part ->
                    val separator = part.indexOf('=')
                    require(separator > 0 && separator == part.lastIndexOf('=')) { "Malformed parameter" }
                    val name = part.substring(0, separator)
                    require(parameters.put(name, part.substring(separator + 1)) == null) {
                        "Duplicate parameter"
                    }
                }
                require(parameters.keys == EXPECTED_PARAMETERS) { "Unexpected parameters" }
                require(parameters.getValue("v") == PROTOCOL_VERSION.toString()) { "Unsupported version" }
                return TvPairingOffer(
                    host = parameters.getValue("host"),
                    port = parameters.getValue("port").toInt(),
                    sessionId = parameters.getValue("session"),
                    key = parameters.getValue("key"),
                    expiresAtEpochMs = parameters.getValue("expires").toLong(),
                    confirmationCode = parameters.getValue("code"),
                )
            } catch (_: IllegalArgumentException) {
                throw TvPairingException.InvalidOffer
            }
        }

        /** QR должен быть актуален и иметь не более штатного TTL, чтобы исключить «вечные» ссылки. */
        fun validateExpiration(
            offer: TvPairingOffer,
            nowEpochMs: Long,
        ) {
            if (offer.expiresAtEpochMs <= nowEpochMs) throw TvPairingException.Expired
            if (offer.expiresAtEpochMs - nowEpochMs > SESSION_TTL_MS) throw TvPairingException.InvalidOffer
        }

        private val EXPECTED_PARAMETERS = linkedSetOf("v", "host", "port", "session", "key", "expires", "code")

        private fun isValidIpv4(host: String): Boolean {
            val octets = host.split('.')
            return octets.size == IPV4_OCTETS &&
                octets.all { octet ->
                    octet.isNotEmpty() &&
                        octet.length <= IPV4_OCTET_DIGITS &&
                        octet.all(Char::isDigit) &&
                        octet.toIntOrNull()?.let {
                            it in 0..IPV4_OCTET_MAX && it.toString() == octet
                        } == true
                }
        }

        private const val IPV4_OCTETS = 4
        private const val IPV4_OCTET_DIGITS = 3
        private const val IPV4_OCTET_MAX = 255
    }
}

@OptIn(ExperimentalEncodingApi::class)
private fun decodeBase64Url(value: String): ByteArray =
    Base64
        .UrlSafe
        .withPadding(Base64.PaddingOption.ABSENT)
        .decode(value)
