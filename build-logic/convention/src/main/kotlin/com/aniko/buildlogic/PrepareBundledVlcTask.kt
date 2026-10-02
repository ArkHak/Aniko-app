package com.aniko.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * P17.T2 — готовит libVLC для встраивания в macOS-сборку Desktop (Compose `appResourcesRootDir`).
 *
 * Скачивает официальный образ VLC ([dmgUrl]) один раз в кэш ([cacheDir]), сверяет SHA-256
 * ([dmgSha256] — значение с `get.videolan.org`), монтирует образ `hdiutil` и раскладывает в
 * [outputDir] ровно то, что ищет vlcj (`OsxNativeDiscoveryStrategy`):
 * `macos-arm64/vlc/lib/{libvlc,libvlccore}.dylib` и `macos-arm64/vlc/plugins/` (путь плагинов vlcj
 * вычисляет как `<lib>/../plugins`). Подкаталог `macos-arm64` — соглашение Compose о
 * платформенных ресурсах: в приложение попадает только каталог текущей ОС/архитектуры.
 *
 * Бинарники VLC в репозиторий не коммитятся (≈80 МБ, LGPL-артефакт стороннего проекта) —
 * воспроизводимость обеспечивают закреплённые версия и контрольная сумма. Задача работает только
 * на macOS (нужен `hdiutil`); на других ОС [outputDir] остаётся пустым и приложение, как и раньше,
 * ищет системный VLC. Не `@CacheableTask`: ~80 МБ бинарников в build cache не нужны — повторный
 * запуск и так быстрый (образ берётся из [cacheDir], up-to-date по входам/выходу).
 */
abstract class PrepareBundledVlcTask : DefaultTask() {
    /** Прямая ссылка на образ VLC для macOS arm64. */
    @get:Input
    abstract val dmgUrl: Property<String>

    /** Ожидаемый SHA-256 образа (hex, нижний регистр). */
    @get:Input
    abstract val dmgSha256: Property<String>

    /** Каталог кэша скачанного образа — переживает `clean` сборочного каталога модуля. */
    @get:Input
    abstract val cacheDir: Property<String>

    /** Корень ресурсов приложения (`appResourcesRootDir`). */
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun prepare() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        if (!System.getProperty("os.name").orEmpty().startsWith("Mac")) {
            logger.lifecycle("Bundled VLC: not macOS, skipping (app falls back to system VLC)")
            return
        }
        val dmg = downloadVerified()
        val mountPoint = File(temporaryDir, "mnt").apply { mkdirs() }
        run("hdiutil", "attach", "-nobrowse", "-readonly", "-noautoopen", "-mountpoint", mountPoint.path, dmg.path)
        try {
            val macOs = File(mountPoint, "VLC.app/Contents/MacOS")
            if (!macOs.isDirectory) throw GradleException("Bundled VLC: VLC.app not found in ${dmg.name}")
            val target = File(out, "macos-arm64/vlc")
            val lib = File(target, "lib").apply { mkdirs() }
            // `cp -L`: в образе `libvlc.dylib`/`libvlccore.dylib` — симлинки на версионированные
            // файлы; vlcj ищет именно неверсионированные имена, поэтому разыменовываем.
            run("cp", "-L", File(macOs, "lib/libvlc.dylib").path, File(lib, "libvlc.dylib").path)
            run("cp", "-L", File(macOs, "lib/libvlccore.dylib").path, File(lib, "libvlccore.dylib").path)
            run("cp", "-R", File(macOs, "plugins").path, target.path)
            File(target, "NOTICE.txt").writeText(licenseNotice())
        } finally {
            run("hdiutil", "detach", "-quiet", mountPoint.path)
        }
    }

    /**
     * Уведомление LGPL-2.1+ рядом со встроенными библиотеками: что это за компонент, его лицензия
     * и где взять исходники той же версии (требование LGPL при распространении бинарников).
     */
    private fun licenseNotice(): String {
        val version = dmgUrl.get().substringAfter("/vlc/").substringBefore('/')
        return """
            |This application bundles libVLC $version and its plugins from the VLC media player
            |(https://www.videolan.org/vlc/), (c) VideoLAN and VLC authors.
            |
            |libVLC and the VLC plugins are licensed under the GNU Lesser General Public License,
            |version 2.1 or later (LGPL-2.1+): https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html
            |They are used unmodified and loaded dynamically; you may replace them with another build.
            |
            |Source code of this exact version:
            |https://get.videolan.org/vlc/$version/vlc-$version.tar.xz
            |Binaries were taken from the official build: ${dmgUrl.get()}
            |""".trimMargin()
    }

    private fun downloadVerified(): File {
        val url = dmgUrl.get()
        val dmg = File(cacheDir.get(), url.substringAfterLast('/'))
        if (!dmg.isFile || sha256(dmg) != dmgSha256.get()) {
            dmg.parentFile.mkdirs()
            logger.lifecycle("Bundled VLC: downloading $url")
            URI(url).toURL().openStream().use { input -> dmg.outputStream().use { input.copyTo(it) } }
        }
        val actual = sha256(dmg)
        if (actual != dmgSha256.get()) {
            dmg.delete()
            throw GradleException("Bundled VLC: SHA-256 mismatch for ${dmg.name}: $actual")
        }
        return dmg
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun run(vararg command: String) {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        if (!process.waitFor(COMMAND_TIMEOUT_MINUTES, TimeUnit.MINUTES) || process.exitValue() != 0) {
            throw GradleException("Bundled VLC: `${command.joinToString(" ")}` failed:\n$output")
        }
    }

    private companion object {
        const val BUFFER_SIZE = 1 shl 16
        const val COMMAND_TIMEOUT_MINUTES = 5L
    }
}
