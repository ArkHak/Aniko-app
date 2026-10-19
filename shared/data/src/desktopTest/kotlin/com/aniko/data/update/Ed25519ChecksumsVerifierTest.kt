package com.aniko.data.update

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Ed25519ChecksumsVerifierTest {
    private val keys: KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val verifier = Ed25519ChecksumsVerifier(Base64.getEncoder().encodeToString(keys.public.encoded))
    private val checksums = "${"a".repeat(64)}  aniko-v0.5.0-macos.dmg\n".encodeToByteArray()

    /** Тот же формат, что пишет release-workflow: Base64 сырой подписи и перевод строки. */
    private fun signatureFile(
        data: ByteArray,
        keyPair: KeyPair = keys,
    ): ByteArray {
        val raw =
            Signature.getInstance("Ed25519").run {
                initSign(keyPair.private)
                update(data)
                sign()
            }
        return (Base64.getEncoder().encodeToString(raw) + "\n").encodeToByteArray()
    }

    @Test
    fun acceptsChecksumsSignedByReleaseKey() {
        assertTrue(verifier.isAuthentic(checksums, signatureFile(checksums)))
    }

    @Test
    fun rejectsTamperedChecksums() {
        val signature = signatureFile(checksums)
        val tampered = checksums.decodeToString().replace('a', 'b').encodeToByteArray()

        assertFalse(verifier.isAuthentic(tampered, signature))
    }

    @Test
    fun rejectsSignatureByAnotherKey() {
        val attacker = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()

        assertFalse(verifier.isAuthentic(checksums, signatureFile(checksums, attacker)))
    }

    @Test
    fun rejectsMissingOrMalformedSignature() {
        assertFalse(verifier.isAuthentic(checksums, null))
        assertFalse(verifier.isAuthentic(checksums, "not base64 !!".encodeToByteArray()))
        assertFalse(verifier.isAuthentic(checksums, ByteArray(0)))
    }

    @Test
    fun embeddedReleaseKeyIsAValidEd25519PublicKey() {
        // Ключ, зашитый в приложение, разбирается — иначе обновления на Desktop не прошли бы никогда.
        Ed25519ChecksumsVerifier()
    }
}
