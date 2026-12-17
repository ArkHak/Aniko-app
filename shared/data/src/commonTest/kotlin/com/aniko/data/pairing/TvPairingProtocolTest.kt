package com.aniko.data.pairing

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class TvPairingOfferTest {
    private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
    private val now = 1_000_000L
    private val offer =
        TvPairingOffer(
            host = "192.168.1.20",
            port = 43_217,
            sessionId = base64.encode(ByteArray(TvPairingOffer.SESSION_ID_BYTES) { it.toByte() }),
            key = base64.encode(ByteArray(TvPairingOffer.KEY_BYTES) { (it + 1).toByte() }),
            expiresAtEpochMs = now + TvPairingOffer.SESSION_TTL_MS,
            confirmationCode = "042731",
        )

    @Test
    fun encodeDecode_roundTripPreservesOffer() {
        val decoded = TvPairingOffer.decode(offer.encode())

        assertEquals(offer, decoded)
    }

    @Test
    fun decode_rejectsMalformedAndUnknownInput() {
        val malformed =
            listOf(
                "",
                "https://example.com",
                offer.encode().replace("aniko://tv-auth", "aniko://other"),
                offer.encode() + "&unexpected=1",
                offer.encode().replace("v=1", "v=2"),
                offer.encode().replace("host=192.168.1.20", "host=999.168.1.20"),
                offer.encode().replace("port=43217", "port=0"),
                offer.encode().replace("code=042731", "code=12345"),
                offer.encode().replace("session=", "session=not*base64*"),
                offer.encode() + "&code=042731",
            )

        malformed.forEach { value ->
            assertFailsWith<TvPairingException.InvalidOffer>(value) { TvPairingOffer.decode(value) }
        }
    }

    @Test
    fun validateExpiration_rejectsExpiredAndUnboundedOffers() {
        assertFailsWith<TvPairingException.Expired> {
            TvPairingOffer.validateExpiration(offer, nowEpochMs = offer.expiresAtEpochMs)
        }
        assertFailsWith<TvPairingException.InvalidOffer> {
            TvPairingOffer.validateExpiration(offer.copy(expiresAtEpochMs = now + 1 + TvPairingOffer.SESSION_TTL_MS), now)
        }
    }

    @Test
    fun toString_doesNotExposeSessionOrKey() {
        val rendered = offer.toString()

        assertFalse(rendered.contains(offer.sessionId))
        assertFalse(rendered.contains(offer.key))
    }
}

class TvPairingSessionTest {
    private val offer =
        TvPairingOffer(
            host = "10.0.0.2",
            port = 10_000,
            sessionId = "AAAAAAAAAAAAAAAAAAAAAA",
            key = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            expiresAtEpochMs = 2_000L,
            confirmationCode = "123456",
        )

    @Test
    fun validate_checksIdentityCodeAndExpiry() {
        val session = TvPairingSession(offer)

        assertEquals(
            TvPairingSessionValidation.INVALID,
            session.validate("wrong", offer.confirmationCode, nowEpochMs = 1_000L),
        )
        assertEquals(
            TvPairingSessionValidation.INVALID,
            session.validate(offer.sessionId, "000000", nowEpochMs = 1_000L),
        )
        assertEquals(
            TvPairingSessionValidation.EXPIRED,
            session.validate(offer.sessionId, offer.confirmationCode, nowEpochMs = 2_000L),
        )
        assertEquals(
            TvPairingSessionValidation.VALID,
            session.validate(offer.sessionId, offer.confirmationCode, nowEpochMs = 1_999L),
        )
    }

    @Test
    fun consume_acceptsOnlyOnce() {
        val session = TvPairingSession(offer)

        assertTrue(session.consume())
        assertFalse(session.consume())
        assertEquals(
            TvPairingSessionValidation.CONSUMED,
            session.validate(offer.sessionId, offer.confirmationCode, nowEpochMs = 1_000L),
        )
    }
}

class TvPairingCredentialsTest {
    @Test
    fun toString_doesNotExposeToken() {
        val credentials = TvPairingCredentials(token = "very-secret-token", profileId = 42L)

        assertFalse(credentials.toString().contains(credentials.token))
    }
}
