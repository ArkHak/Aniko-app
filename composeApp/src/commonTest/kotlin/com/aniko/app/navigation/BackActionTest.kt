package com.aniko.app.navigation

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * P18.T18: Desktop `⌘[` на корне снимал стартовый маршрут (пустое окно), а поверх плеера/настроек
 * закрывал невидимый ящик вкладки под ними. [resolveBackAction] получает «есть ли экраны в ящике»
 * только для маршрута-хоста ящика — для плеера/настроек это всегда `false`.
 */
class BackActionTest {
    @Test
    fun openDrawerOnTabHostIsClosedFirst() {
        assertEquals(
            BackAction.PopPane,
            resolveBackAction(isTwoPane = true, hostPaneHasEntries = true, hasPreviousRoute = true),
        )
    }

    @Test
    fun routeAboveTabIsPoppedWhenItHasNoDrawer() {
        // Плеер поверх вкладки с открытым ящиком: у плеера ящика нет — снимается сам плеер.
        assertEquals(
            BackAction.PopRoute,
            resolveBackAction(isTwoPane = true, hostPaneHasEntries = false, hasPreviousRoute = true),
        )
    }

    @Test
    fun rootWithoutDrawerIsNotPopped() {
        assertEquals(
            BackAction.Unhandled,
            resolveBackAction(isTwoPane = true, hostPaneHasEntries = false, hasPreviousRoute = false),
        )
        assertEquals(
            BackAction.Unhandled,
            resolveBackAction(isTwoPane = false, hostPaneHasEntries = false, hasPreviousRoute = false),
        )
    }

    @Test
    fun compactIgnoresDrawerState() {
        assertEquals(
            BackAction.PopRoute,
            resolveBackAction(isTwoPane = false, hostPaneHasEntries = true, hasPreviousRoute = true),
        )
    }
}
