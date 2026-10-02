package com.aniko.player

import uk.co.caprica.vlcj.factory.discovery.provider.DiscoveryDirectoryProvider
import java.io.File

/**
 * P17.T2 — источник libVLC, встроенного в сборку приложения (`composeApp`: задача
 * `prepareBundledVlc` → ресурсы `vlc/lib` + `vlc/plugins`).
 *
 * vlcj находит провайдер через `ServiceLoader` (`META-INF/services`) и опрашивает провайдеров по
 * убыванию [priority]: встроенная копия идёт раньше всех стандартных (у них приоритет < 0) —
 * пользователю не нужно ставить VLC.app, а установленный VLC другой версии не подменяет
 * проверенную. Если встроенной копии нет (запуск из IDE/`gradle run` без ресурсов, не macOS),
 * провайдер неактивен ([supported] = `false`) и поиск идёт как раньше — по системному VLC.
 *
 * Каталог ресурсов Compose передаёт системным свойством `compose.application.resources.dir`;
 * плагины vlcj берёт из `<lib>/../plugins` (`OsxNativeDiscoveryStrategy`).
 */
class BundledVlcDirectoryProvider : DiscoveryDirectoryProvider {
    override fun priority(): Int = PRIORITY

    override fun directories(): Array<String> = bundledLibDir()?.let { arrayOf(it.path) } ?: emptyArray()

    override fun supported(): Boolean = bundledLibDir() != null

    private fun bundledLibDir(): File? {
        val resources = System.getProperty(RESOURCES_DIR_PROPERTY) ?: return null
        return File(resources, "vlc/lib").takeIf { File(it, "libvlc.dylib").isFile }
    }

    private companion object {
        const val RESOURCES_DIR_PROPERTY = "compose.application.resources.dir"

        /** Выше всех стандартных провайдеров vlcj (`DiscoveryProviderPriority`: максимум — 1). */
        const val PRIORITY = 10
    }
}
