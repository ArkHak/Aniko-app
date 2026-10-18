package com.aniko.player

/**
 * Метаданные медиасессии embed-страницы (Media Session API, `navigator.mediaSession`) — то, что
 * WebKit на iOS показывает в «Сейчас играет» вместо заголовка чужой страницы («Kodik Player»).
 *
 * @property title основная строка (название тайтла).
 * @property artist вторая строка (серия).
 * @property artworkUrl постер; `null` — без обложки.
 * @property hasNext показывать «следующая» — нажатие придёт в [EmbedVideoController.onPageMediaSessionCommand].
 * @property hasPrevious показывать «предыдущая».
 */
data class PageMediaSession(
    val title: String,
    val artist: String?,
    val artworkUrl: String?,
    val hasNext: Boolean,
    val hasPrevious: Boolean,
)

/** Команды системной плашки, которые страница сама выполнить не может (смена серии — наша навигация). */
enum class PageMediaSessionCommand { NEXT, PREVIOUS }

/** Сообщение JS → Kotlin о нажатии «след./пред.» в плашке: `cmd|next` / `cmd|prev`. */
internal fun parsePageMediaSessionCommand(raw: String): PageMediaSessionCommand? =
    when (raw) {
        "$EMBED_BRIDGE_MEDIA_COMMAND_PREFIX|next" -> PageMediaSessionCommand.NEXT
        "$EMBED_BRIDGE_MEDIA_COMMAND_PREFIX|prev" -> PageMediaSessionCommand.PREVIOUS
        else -> null
    }

/** Команда моста `meta:<json>`: JSON — чтобы название с любыми символами доехало до JS целиком. */
internal fun PageMediaSession.toBridgeCommand(): String =
    buildString {
        append("meta:{\"t\":").append(title.toJsonString())
        artist?.let { append(",\"a\":").append(it.toJsonString()) }
        artworkUrl?.let { append(",\"art\":").append(it.toJsonString()) }
        append(",\"next\":").append(hasNext)
        append(",\"prev\":").append(hasPrevious)
        append('}')
    }

/** JSON-строка с экранированием кавычек, обратного слеша и управляющих символов. */
internal fun String.toJsonString(): String =
    buildString {
        append('"')
        this@toJsonString.forEach { char ->
            when {
                char == '"' -> append("\\\"")
                char == '\\' -> append("\\\\")
                char < ' ' -> append("\\u").append(char.code.toString(HEX_RADIX).padStart(UNICODE_ESCAPE_DIGITS, '0'))
                else -> append(char)
            }
        }
        append('"')
    }

private const val HEX_RADIX = 16
private const val UNICODE_ESCAPE_DIGITS = 4

internal const val EMBED_BRIDGE_MEDIA_COMMAND_PREFIX = "cmd"
