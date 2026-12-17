package com.aniko.data.pairing

/** Ошибка локальной связки телефона и Android TV. Сообщения не содержат секретов или сетевых ответов. */
sealed class TvPairingException(
    message: String,
) : Exception(message) {
    data object InvalidOffer : TvPairingException("Invalid TV pairing offer")

    data object Expired : TvPairingException("TV pairing offer has expired")

    data object Unauthorized : TvPairingException("An authorized phone session is required")

    data object InvalidCredentials : TvPairingException("Invalid TV pairing credentials")

    data object Unavailable : TvPairingException("TV pairing is unavailable on this device")

    data object Network : TvPairingException("TV pairing connection failed")

    data object Rejected : TvPairingException("TV pairing request was rejected")
}
