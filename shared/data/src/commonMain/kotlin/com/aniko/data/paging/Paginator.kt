package com.aniko.data.paging

import com.aniko.model.AnixError
import com.aniko.model.Paged
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Состояние постраничного списка. */
data class PagingState<T>(
    val items: List<T> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val endReached: Boolean = false,
    val error: AnixError? = null,
) {
    val isEmpty: Boolean get() = items.isEmpty() && !isLoading && !isRefreshing
}

/**
 * Минимальный пагинатор поверх `PageableResponse`.
 *
 * Room/Paging3 в MVP сознательно не используются (см. план), поэтому список
 * держится в памяти, а источник страниц передаётся лямбдой [fetch].
 * Нумерация страниц у Anixart начинается с 0.
 *
 * [keyOf] — тот же ключ, что у элемента в `LazyColumn`/`LazyGrid` экрана (P18.T3): страницы
 * склеиваются без повторов этого ключа. У offset-пагинации Anixart страницы «плывут», когда
 * список меняется между запросами (тайтл добавили в «Смотрю» и листают дальше) — без
 * дедупликации повторившийся элемент ронял Lazy-список (`Key … was already used`).
 *
 * Каждый [refresh] начинает новое поколение: результат загрузки, начатой в прошлом поколении
 * (например, [loadNext], ещё летящий в момент разворота сортировки), отбрасывается, а [loadNext]
 * во время [refresh] игнорируется. Отмена корутины пробрасывается, а не превращается в ошибку
 * списка — флаги загрузки при этом сбрасываются, и пагинатор остаётся рабочим.
 */
class Paginator<T>(
    private val firstPage: Int = 0,
    private val keyOf: (T) -> Any,
    private val fetch: suspend (page: Int) -> Paged<T>,
) {
    private val mutex = Mutex()
    private var nextPage = firstPage
    private var generation = 0L

    private val _state = MutableStateFlow(PagingState<T>())
    val state: StateFlow<PagingState<T>> = _state.asStateFlow()

    /**
     * Загружает следующую страницу. Повторные вызовы во время загрузки или [refresh]
     * игнорируются.
     */
    suspend fun loadNext() {
        val request =
            mutex.withLock {
                val current = _state.value
                if (current.isLoading || current.isRefreshing || current.endReached) return
                _state.value = current.copy(isLoading = true, error = null)
                PageRequest(nextPage, generation)
            }
        runPageLoad(request, append = true)
    }

    /** Сбрасывает список и загружает первую страницу заново. */
    suspend fun refresh() {
        val request =
            mutex.withLock {
                if (_state.value.isRefreshing) return
                generation++
                nextPage = firstPage
                _state.value =
                    _state.value.copy(isLoading = false, isRefreshing = true, endReached = false, error = null)
                PageRequest(firstPage, generation)
            }
        runPageLoad(request, append = false)
    }

    // `TooGenericExceptionCaught`: источник страниц бросает произвольный `AnixError`-наследник или
    // сбой сериализации — любая не-отмена становится ошибкой списка, как раньше с `runCatching`.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun runPageLoad(
        request: PageRequest,
        append: Boolean,
    ) {
        try {
            val paged = fetch(request.page)
            updateIfCurrent(request) { applyPage(request, paged, append) }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                updateIfCurrent(request) { copy(isLoading = false, isRefreshing = false) }
            }
            throw e
        } catch (e: Exception) {
            updateIfCurrent(request) {
                copy(isLoading = false, isRefreshing = false, error = e as? AnixError ?: AnixError.Unknown(e))
            }
        }
    }

    /** Применяет [transform] к состоянию, только если [request] не устарел из-за [refresh]. */
    private suspend fun updateIfCurrent(
        request: PageRequest,
        transform: PagingState<T>.() -> PagingState<T>,
    ) {
        mutex.withLock {
            if (request.generation == generation) _state.value = _state.value.transform()
        }
    }

    private fun PagingState<T>.applyPage(
        request: PageRequest,
        paged: Paged<T>,
        append: Boolean,
    ): PagingState<T> {
        // Следующая страница считается от ЗАПРОШЕННОЙ страницы (`request.page`), а не от
        // `paged.currentPage` — сервер эхом отдаёт `current_page: 0` у листингов релизов
        // независимо от того, какая страница была реально запрошена (см. KDoc
        // `Paged.hasNextPage`), из-за чего пагинатор раньше зацикливался на второй странице
        // (`0 + 1 = 1`) вместо продвижения дальше.
        nextPage = request.page + 1
        val previous = if (append) items else emptyList()
        val seenKeys = previous.mapTo(HashSet(), keyOf)
        return PagingState(
            items = previous + paged.items.filter { seenKeys.add(keyOf(it)) },
            isLoading = false,
            isRefreshing = false,
            endReached = !paged.hasNextPage,
            error = null,
        )
    }

    private data class PageRequest(
        val page: Int,
        val generation: Long,
    )
}
