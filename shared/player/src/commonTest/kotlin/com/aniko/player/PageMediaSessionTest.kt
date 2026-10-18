package com.aniko.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Медиасессия страницы: команда моста (JSON с экранированием) и разбор нажатий из плашки. */
class PageMediaSessionTest {
    @Test
    fun bridgeCommandCarriesEscapedJson() {
        val command =
            PageMediaSession(
                title = "Клинок \"демонов\"\\2",
                artist = "1 серия",
                artworkUrl = null,
                hasNext = true,
                hasPrevious = false,
            ).toBridgeCommand()
        assertEquals("meta:{\"t\":\"Клинок \\\"демонов\\\"\\\\2\",\"a\":\"1 серия\",\"next\":true,\"prev\":false}", command)
    }

    @Test
    fun controlCharactersAreUnicodeEscaped() {
        assertEquals("\"a\\u000ab\"", "a\nb".toJsonString())
    }

    @Test
    fun parsesOnlyKnownCommands() {
        assertEquals(PageMediaSessionCommand.NEXT, parsePageMediaSessionCommand("cmd|next"))
        assertEquals(PageMediaSessionCommand.PREVIOUS, parsePageMediaSessionCommand("cmd|prev"))
        assertNull(parsePageMediaSessionCommand("v1|1|1|0|-|1"))
    }
}
