package com.aniko.data.update

/**
 * Подлинность `SHA256SUMS.txt` релиза (P18.T28).
 *
 * Контрольные суммы из того же релиза защищают только от порчи при загрузке: подменивший релиз
 * (скомпрометированный GitHub-аккаунт или CI) подменит и их. Поэтому там, где подлинность установщика
 * больше ничем не гарантирована (Desktop: `.dmg` без нотаризации ставится скриптом), суммы сверяются
 * с подписью `SHA256SUMS.txt.sig`, сделанной закрытым ключом, которого в репозитории нет.
 *
 * Платформа сама решает, нужна ли проверка: на Android подлинность обеспечивает подпись APK
 * (система не ставит обновление, подписанное другим ключом) — там [NotRequired].
 */
fun interface ReleaseChecksumsVerifier {
    /**
     * @param checksums байты `SHA256SUMS.txt` ровно в том виде, в каком они скачаны.
     * @param signature содержимое `SHA256SUMS.txt.sig` или `null`, если в релизе его нет.
     * @return `true`, если суммам можно доверять.
     */
    fun isAuthentic(
        checksums: ByteArray,
        signature: ByteArray?,
    ): Boolean

    companion object {
        /** Проверка не нужна: подлинность установщика обеспечивает сама платформа. */
        val NotRequired = ReleaseChecksumsVerifier { _, _ -> true }
    }
}
