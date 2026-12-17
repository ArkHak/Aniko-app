package com.aniko.app.feature.pairing

import com.aniko.data.pairing.TvPairingCredentials
import com.aniko.data.pairing.TvPairingOffer
import java.util.Base64
import javax.crypto.AEADBadTagException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

class AndroidTvPairingCryptoTest {
    private val offer =
        TvPairingOffer(
            host = "127.0.0.1",
            port = 12_345,
            sessionId = "AAAAAAAAAAAAAAAAAAAAAA",
            key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            expiresAtEpochMs = 2_000L,
            confirmationCode = "123456",
        )
    private val credentials = TvPairingCredentials(token = "secret-anixart-token", profileId = 42L)

    @Test
    fun encryptDecrypt_roundTripAndUniqueNonce() {
        val first = AndroidTvPairingCrypto.encrypt(offer, credentials)
        val second = AndroidTvPairingCrypto.encrypt(offer, credentials)

        assertEquals(credentials, AndroidTvPairingCrypto.decrypt(offer, first))
        assertNotEquals(first.nonce, second.nonce)
        assertFalse(first.ciphertext.contains(credentials.token))
    }

    @Test
    fun decrypt_rejectsWrongKeyAndModifiedRequestCode() {
        val request = AndroidTvPairingCrypto.encrypt(offer, credentials)
        val wrongKey = offer.copy(key = AndroidTvPairingCrypto.encode(ByteArray(TvPairingOffer.KEY_BYTES) { 1 }))

        assertFailsWith<AEADBadTagException> { AndroidTvPairingCrypto.decrypt(wrongKey, request) }
        assertFailsWith<AEADBadTagException> {
            AndroidTvPairingCrypto.decrypt(offer, request.copy(confirmationCode = "654321"))
        }
    }

    @Test
    fun decrypt_rejectsCorruptedCiphertext() {
        val request = AndroidTvPairingCrypto.encrypt(offer, credentials)
        val bytes = Base64.getUrlDecoder().decode(request.ciphertext)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        val corrupted = request.copy(ciphertext = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes))

        assertFailsWith<AEADBadTagException> { AndroidTvPairingCrypto.decrypt(offer, corrupted) }
    }
}
