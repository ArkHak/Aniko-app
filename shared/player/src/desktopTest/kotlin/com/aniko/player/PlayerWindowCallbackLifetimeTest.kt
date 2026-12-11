package com.aniko.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerWindowCallbackLifetimeTest {
    @Test
    fun queuedOldWindowCallbacksCannotChangeReplacementWindow() {
        val oldWindow = PlayerWindowCallbackLifetime()
        val newWindow = PlayerWindowCallbackLifetime()
        val applied = mutableListOf<String>()
        val queue =
            listOf(
                oldWindow.guard { applied += "old attach" },
                newWindow.guard { applied += "new attach" },
                oldWindow.guard { applied += "old lower" },
            )

        oldWindow.dispose()
        queue.forEach { it() }

        assertEquals(listOf("new attach"), applied)
    }

    @Test
    fun disposingAfterAnAppliedCallbackAlsoCancelsRemainingWork() {
        val lifetime = PlayerWindowCallbackLifetime()
        var level = 0
        val attach = lifetime.guard { level = 4 }
        val lower = lifetime.guard { level = 0 }

        attach()
        lifetime.dispose()
        lower()

        assertEquals(4, level)
    }
}
