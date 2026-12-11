package com.aniko.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NativeResourceOwnerTest {
    @Test
    fun disposingBeforeUiCommitStillReleasesAdoptedEngine() {
        val released = mutableListOf<String>()
        val owner = NativeResourceOwner<String> { released += it }
        assertTrue(owner.adopt("engine"))
        // The state assignment has not caused a recomposition or registered an engine effect.
        owner.close()
        owner.close()
        assertEquals(listOf("engine"), released)
    }

    @Test
    fun nativeAllocationFinishingAfterDisposeIsReleasedWithoutPublication() {
        val released = mutableListOf<String>()
        val owner = NativeResourceOwner<String> { released += it }
        owner.close()
        assertFalse(owner.adopt("late engine"))
        assertEquals(listOf("late engine"), released)
    }

    @Test
    fun rejectedSecondAllocationDoesNotReplaceOrReleaseCurrentEngine() {
        val released = mutableListOf<String>()
        val owner = NativeResourceOwner<String> { released += it }
        owner.adopt("current")
        assertFalse(owner.adopt("duplicate"))
        assertEquals(listOf("duplicate"), released)
        owner.close()
        assertEquals(listOf("duplicate", "current"), released)
    }
}
