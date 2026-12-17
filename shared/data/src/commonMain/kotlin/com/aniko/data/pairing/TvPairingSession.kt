package com.aniko.data.pairing

/**
 * Состояние одного QR на TV. Проверка и [consume] вызываются последовательным socket-loop'ом;
 * успешный запрос помечается использованным только после проверки AES-GCM и сохранения сессии.
 */
class TvPairingSession(
    val offer: TvPairingOffer,
) {
    private var consumed = false

    fun validate(
        sessionId: String,
        confirmationCode: String,
        nowEpochMs: Long,
    ): TvPairingSessionValidation =
        when {
            consumed -> TvPairingSessionValidation.CONSUMED
            offer.expiresAtEpochMs <= nowEpochMs -> TvPairingSessionValidation.EXPIRED
            sessionId != offer.sessionId || confirmationCode != offer.confirmationCode ->
                TvPairingSessionValidation.INVALID
            else -> TvPairingSessionValidation.VALID
        }

    /** Одноразовость: повторный запрос с тем же правильным ключом уже не принимается. */
    fun consume(): Boolean {
        if (consumed) return false
        consumed = true
        return true
    }
}

enum class TvPairingSessionValidation {
    VALID,
    INVALID,
    EXPIRED,
    CONSUMED,
}
