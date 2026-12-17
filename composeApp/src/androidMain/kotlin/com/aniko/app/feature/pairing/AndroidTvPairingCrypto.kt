package com.aniko.app.feature.pairing

import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingJson
import com.aniko.data.pairing.TvPairingOffer
import com.aniko.data.pairing.TvPairingRequest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-GCM с уникальным 96-bit nonce и AAD, связывающим шифротекст с конкретным QR и кодом. */
internal object AndroidTvPairingCrypto {
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

    fun encode(bytes: ByteArray): String = encoder.encodeToString(bytes)

    fun encrypt(
        offer: TvPairingOffer,
        credentials: TvPairingCredentials,
    ): TvPairingRequest {
        val nonce = randomBytes(NONCE_BYTES)
        val plaintext = TvPairingJson.encodeToString(TvPairingCredentials.serializer(), credentials).toByteArray()
        val cipher = cipher(Cipher.ENCRYPT_MODE, decode(offer.key), nonce)
        cipher.updateAAD(aad(offer.sessionId, offer.confirmationCode, encode(nonce)))
        return TvPairingRequest(
            version = TvPairingOffer.PROTOCOL_VERSION,
            sessionId = offer.sessionId,
            confirmationCode = offer.confirmationCode,
            nonce = encode(nonce),
            ciphertext = encode(cipher.doFinal(plaintext)),
        )
    }

    fun decrypt(
        offer: TvPairingOffer,
        request: TvPairingRequest,
    ): TvPairingCredentials {
        val nonce = decode(request.nonce)
        require(nonce.size == NONCE_BYTES) { "Invalid nonce" }
        val cipher = cipher(Cipher.DECRYPT_MODE, decode(offer.key), nonce)
        cipher.updateAAD(aad(request.sessionId, request.confirmationCode, request.nonce))
        val plaintext = cipher.doFinal(decode(request.ciphertext))
        return TvPairingJson.decodeFromString(TvPairingCredentials.serializer(), plaintext.toString(Charsets.UTF_8))
    }

    fun confirmationCode(): String = String.format(java.util.Locale.ROOT, "%06d", random.nextInt(CODE_BOUND))

    private fun cipher(
        mode: Int,
        key: ByteArray,
        nonce: ByteArray,
    ): Cipher {
        require(key.size == TvPairingOffer.KEY_BYTES) { "Invalid key" }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
        }
    }

    private fun aad(
        sessionId: String,
        confirmationCode: String,
        nonce: String,
    ): ByteArray = "${TvPairingOffer.PROTOCOL_VERSION}|$sessionId|$confirmationCode|$nonce".toByteArray(Charsets.UTF_8)

    private fun decode(value: String): ByteArray = decoder.decode(value)

    private const val NONCE_BYTES = 12
    private const val TAG_BITS = 128
    private const val CODE_BOUND = 1_000_000
}
