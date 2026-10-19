package com.aniko.data.paging

import com.aniko.model.AnixError
import com.aniko.model.Paged
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * P18.T3: склейка страниц без дубликатов ключей (иначе `LazyColumn` падает с «Key … was already
 * used»), гонка `refresh()`/`loadNext()` и проброс отмены.
 */
class PaginatorTest {
    private data class Item(
        val id: Int,
        val title: String = "item $id",
    )

    private fun page(
        vararg ids: Int,
        hasNext: Boolean = true,
    ): Paged<Item> =
        Paged(
            items = ids.map { Item(it) },
            currentPage = 0,
            totalPages = if (hasNext) Int.MAX_VALUE else 1,
        )

    @Test
    fun loadNext_offsetShift_dropsItemsAlreadyOnPreviousPage() =
        runTest {
            // Тайтл добавили в список между страницами — offset-пагинация сдвинулась на один,
            // и вторая страница начинается с последнего элемента первой.
            val pages = mapOf(0 to page(1, 2, 3), 1 to page(3, 4, 5))
            val paginator = Paginator(keyOf = Item::id) { pages.getValue(it) }

            paginator.loadNext()
            paginator.loadNext()

            assertEquals(
                listOf(1, 2, 3, 4, 5),
                paginator.state.value.items
                    .map { it.id },
            )
        }

    @Test
    fun loadNext_duplicatesInsideOnePage_keepsFirstOccurrence() =
        runTest {
            val paginator =
                Paginator(keyOf = Item::id) {
                    Paged(listOf(Item(1, "first"), Item(2), Item(1, "second")), 0, 1)
                }

            paginator.loadNext()

            assertEquals(listOf(Item(1, "first"), Item(2)), paginator.state.value.items)
        }

    @Test
    fun refresh_duringLoadNext_discardsStaleAppendedPage() =
        runTest {
            val staleSecondPage = CompletableDeferred<Paged<Item>>()
            var refreshed = false
            val paginator =
                Paginator(keyOf = Item::id) { page ->
                    when {
                        page == 0 && !refreshed -> page(1, 2)
                        page == 0 -> page(10, 1, 2)
                        else -> staleSecondPage.await()
                    }
                }
            paginator.loadNext()
            val pendingAppend = launch(start = CoroutineStart.UNDISPATCHED) { paginator.loadNext() }

            // Пользователь развернул сортировку, пока грузилась вторая страница.
            refreshed = true
            paginator.refresh()
            staleSecondPage.complete(page(2, 3))
            pendingAppend.join()

            val state = paginator.state.value
            assertEquals(listOf(10, 1, 2), state.items.map { it.id })
            assertFalse(state.isLoading)
            assertFalse(state.isRefreshing)
        }

    @Test
    fun refresh_thenLoadNext_continuesFromSecondPageOfNewGeneration() =
        runTest {
            val staleSecondPage = CompletableDeferred<Paged<Item>>()
            var refreshed = false
            val paginator =
                Paginator(keyOf = Item::id) { page ->
                    when {
                        page == 0 -> page(1, 2)
                        !refreshed -> staleSecondPage.await()
                        else -> page(3, 4)
                    }
                }
            paginator.loadNext()
            val pendingAppend = launch(start = CoroutineStart.UNDISPATCHED) { paginator.loadNext() }
            refreshed = true
            paginator.refresh()
            staleSecondPage.complete(page(99))
            pendingAppend.join()

            paginator.loadNext()

            assertEquals(
                listOf(1, 2, 3, 4),
                paginator.state.value.items
                    .map { it.id },
            )
        }

    @Test
    fun loadNext_whileRefreshing_isIgnored() =
        runTest {
            val firstPage = CompletableDeferred<Paged<Item>>()
            val requested = mutableListOf<Int>()
            val paginator =
                Paginator(keyOf = Item::id) { page ->
                    requested += page
                    if (page == 0) firstPage.await() else page(3)
                }
            val refreshing = launch(start = CoroutineStart.UNDISPATCHED) { paginator.refresh() }

            paginator.loadNext()
            firstPage.complete(page(1, 2))
            refreshing.join()

            assertEquals(listOf(0), requested)
            assertEquals(
                listOf(1, 2),
                paginator.state.value.items
                    .map { it.id },
            )
        }

    @Test
    fun cancellation_isRethrown_andDoesNotLeaveLoadingFlagOrError() =
        runTest {
            val never = CompletableDeferred<Paged<Item>>()
            var cancelled = false
            val paginator =
                Paginator(keyOf = Item::id) { page ->
                    if (cancelled) page(1) else never.await()
                }
            val job =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        paginator.loadNext()
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        cancelled = true
                        throw e
                    }
                }

            job.cancelAndJoin()

            assertTrue(cancelled)
            assertFalse(paginator.state.value.isLoading)
            assertNull(paginator.state.value.error)
            // Пагинатор остаётся рабочим: следующий вызов грузит страницу заново.
            paginator.loadNext()
            assertEquals(
                listOf(1),
                paginator.state.value.items
                    .map { it.id },
            )
        }

    @Test
    fun failure_isReportedAsAnixError() =
        runTest {
            val paginator = Paginator<Item>(keyOf = Item::id) { error("boom") }

            paginator.loadNext()

            assertIs<AnixError.Unknown>(paginator.state.value.error)
            assertFalse(paginator.state.value.isLoading)
        }
}
