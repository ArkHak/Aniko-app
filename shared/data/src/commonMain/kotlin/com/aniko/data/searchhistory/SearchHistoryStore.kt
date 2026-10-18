package com.aniko.data.searchhistory

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Локальная история поисковых запросов Каталога (P17, волна 2).
 *
 * Тот же паттерн, что [com.aniko.data.voicepin.LocalVoicePinStore]: обычный [Settings]
 * (plaintext) — история не секретна, потеря значит лишь пустой список «Недавних». Запросы
 * хранятся JSON-массивом строк: в тексте может быть любой символ, так что разделитель-строка
 * (как у пинов озвучки) здесь не годится.
 *
 * Порядок — от свежего к старому; не больше [MAX_ENTRIES] записей. Дубликаты сравниваются без
 * учёта регистра и крайних пробелов: повторный запрос поднимается наверх в последнем написании.
 */
class SearchHistoryStore(
    private val settings: Settings,
) {
    private val entriesFlow = MutableStateFlow(read())

    /** Текущая история, от свежего запроса к старому. */
    val entries: StateFlow<List<String>> = entriesFlow.asStateFlow()

    /** Запомнить [query]: пустой (после `trim`) запрос игнорируется. */
    fun record(query: String) {
        val normalized = query.trim()
        if (normalized.isEmpty()) return
        val updated =
            (listOf(normalized) + entriesFlow.value.filterNot { it.equals(normalized, ignoreCase = true) })
                .take(MAX_ENTRIES)
        write(updated)
    }

    /** Удалить один запрос из истории (сравнение без учёта регистра). */
    fun remove(query: String) {
        write(entriesFlow.value.filterNot { it.equals(query.trim(), ignoreCase = true) })
    }

    /** Очистить историю целиком. */
    fun clear() {
        write(emptyList())
    }

    private fun read(): List<String> =
        settings
            .getStringOrNull(KEY_ENTRIES)
            ?.let { raw -> runCatching { Json.decodeFromString(SERIALIZER, raw) }.getOrNull() }
            ?.map(String::trim)
            ?.filter(String::isNotEmpty)
            ?.take(MAX_ENTRIES)
            .orEmpty()

    private fun write(updated: List<String>) {
        if (updated.isEmpty()) {
            settings.remove(KEY_ENTRIES)
        } else {
            settings.putString(KEY_ENTRIES, Json.encodeToString(SERIALIZER, updated))
        }
        entriesFlow.value = updated
    }

    /** Ключи и лимиты хранилища. */
    companion object {
        /** Сколько последних запросов хранится. */
        const val MAX_ENTRIES: Int = 10

        private const val KEY_ENTRIES = "search.history"
        private val SERIALIZER = ListSerializer(String.serializer())
    }
}
