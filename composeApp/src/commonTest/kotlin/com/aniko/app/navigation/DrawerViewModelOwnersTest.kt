package com.aniko.app.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import kotlin.reflect.KClass
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * P18.T20: ViewModel экранов ящика жили в хранилище вкладки и копились всю сессию. Теперь у
 * каждого экрана ящика своё хранилище, очищаемое, когда экран уходит из стека.
 */
class DrawerViewModelOwnersTest {
    private class ProbeViewModel : ViewModel() {
        var cleared = false

        override fun onCleared() {
            cleared = true
        }
    }

    private val factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: KClass<T>,
                extras: CreationExtras,
            ): T = ProbeViewModel() as T
        }

    private fun DrawerViewModelOwners.probe(route: DetailPaneRoute): ProbeViewModel =
        ViewModelProvider.create(ownerFor(route), factory)[ProbeViewModel::class]

    @Test
    fun routeLeavingStack_clearsItsViewModels() {
        val owners = DrawerViewModelOwners()
        val details = DetailPaneRoute.Details(RELEASE)
        val comments = DetailPaneRoute.Comments(RELEASE)
        val detailsVm = owners.probe(details)
        val commentsVm = owners.probe(comments)

        owners.retainOnly(listOf(details))

        assertTrue(commentsVm.cleared, "Комментарии ушли из стека — их ViewModel очищен")
        assertFalse(detailsVm.cleared)
        // Возврат к тайтлу из комментариев — тот же ViewModel (скролл и данные целы).
        assertSame(detailsVm, owners.probe(details))
    }

    @Test
    fun otherTitle_getsOwnViewModel() {
        val owners = DrawerViewModelOwners()
        val first = owners.probe(DetailPaneRoute.Details(RELEASE))

        val second = owners.probe(DetailPaneRoute.Details(RELEASE + 1))
        owners.retainOnly(listOf(DetailPaneRoute.Details(RELEASE + 1)))

        assertEquals(true, first.cleared)
        assertFalse(second.cleared)
    }

    private companion object {
        const val RELEASE = 7
    }
}
