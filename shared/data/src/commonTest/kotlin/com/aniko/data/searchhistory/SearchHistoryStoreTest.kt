package com.aniko.data.searchhistory

import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** История поиска: порядок, дедупликация, лимит, персистентность и устойчивость к мусору. */
class SearchHistoryStoreTest {
    @Test
    fun emptyByDefault() {
        assertTrue(SearchHistoryStore(MapSettings()).entries.value.isEmpty())
    }

    @Test
    fun newestFirstAndPersisted() {
        val settings = MapSettings()
        val store = SearchHistoryStore(settings)

        store.record("Фрирен")
        store.record("  Magic, Battle  ")

        assertEquals(listOf("Magic, Battle", "Фрирен"), store.entries.value)
        // Новый инстанс на тех же Settings — как перезапуск приложения.
        assertEquals(listOf("Magic, Battle", "Фрирен"), SearchHistoryStore(settings).entries.value)
    }

    @Test
    fun blankQueryIsIgnored() {
        val store = SearchHistoryStore(MapSettings())
        store.record("   ")
        assertTrue(store.entries.value.isEmpty())
    }

    @Test
    fun repeatedQueryMovesToTopIgnoringCase() {
        val store = SearchHistoryStore(MapSettings())
        store.record("naruto")
        store.record("bleach")
        store.record("Naruto")

        assertEquals(listOf("Naruto", "bleach"), store.entries.value)
    }

    @Test
    fun keepsOnlyMaxEntries() {
        val store = SearchHistoryStore(MapSettings())
        repeat(SearchHistoryStore.MAX_ENTRIES + 3) { store.record("q$it") }

        assertEquals(SearchHistoryStore.MAX_ENTRIES, store.entries.value.size)
        assertEquals("q12", store.entries.value.first())
    }

    @Test
    fun removeAndClear() {
        val settings = MapSettings()
        val store = SearchHistoryStore(settings)
        store.record("a")
        store.record("b")

        store.remove("A")
        assertEquals(listOf("b"), store.entries.value)

        store.clear()
        assertTrue(store.entries.value.isEmpty())
        assertNull(settings.getStringOrNull("search.history"))
    }

    @Test
    fun corruptedValueReadsAsEmpty() {
        val settings = MapSettings().apply { putString("search.history", "not json") }
        assertTrue(SearchHistoryStore(settings).entries.value.isEmpty())
    }
}
