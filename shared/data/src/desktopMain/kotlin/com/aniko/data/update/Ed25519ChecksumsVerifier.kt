package com.aniko.data.update

import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Проверка подписи `SHA256SUMS.txt` ключом Ed25519 (P18.T28) — Desktop, где установщик ставится
 * скриптом без нотаризации Apple и ничто другое его подлинность не гарантирует.
 *
 * `SHA256SUMS.txt.sig` — подпись Ed25519 (64 байта) в Base64; её создаёт release-workflow закрытым
 * ключом из секрета репозитория (`openssl pkeyutl -sign -rawin`, см. `.github/workflows/release.yml`).
 * Нет подписи, она не в Base64 или не сходится — суммам не доверяем: строго начиная с 0.5.0, где
 * проверка появилась (более старые версии её не делают и обновляются как раньше).
 *
 * @param publicKeyBase64 открытый ключ в X.509 `SubjectPublicKeyInfo` (DER, Base64).
 */
class Ed25519ChecksumsVerifier(
    publicKeyBase64: String = RELEASE_PUBLIC_KEY,
) : ReleaseChecksumsVerifier {
    private val publicKey: PublicKey =
        KeyFactory
            .getInstance(ALGORITHM)
            .generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64)))

    override fun isAuthentic(
        checksums: ByteArray,
        signature: ByteArray?,
    ): Boolean {
        val rawSignature = signature?.let(::decodeSignature) ?: return false
        return try {
            Signature.getInstance(ALGORITHM).run {
                initVerify(publicKey)
                update(checksums)
                verify(rawSignature)
            }
        } catch (ignored: GeneralSecurityException) {
            false
        }
    }

    private fun decodeSignature(file: ByteArray): ByteArray? =
        try {
            Base64.getMimeDecoder().decode(file.decodeToString().trim())
        } catch (ignored: IllegalArgumentException) {
            null
        }

    companion object {
        private const val ALGORITHM = "Ed25519"

        /**
         * Открытый ключ подписи релизов Aniko. Закрытая пара к нему — только в секрете репозитория
         * `ANIKO_UPDATE_SIGNING_KEY`. Смена ключа = новая версия приложения с новым значением здесь:
         * установленные версии примут обновление только подписанное старым ключом.
         */
        const val RELEASE_PUBLIC_KEY = "MCowBQYDK2VwAyEAKybiddeffeCm3kt7KM/kgBOnEYEYsdyNK2bbtyTg+ho="
    }
}
