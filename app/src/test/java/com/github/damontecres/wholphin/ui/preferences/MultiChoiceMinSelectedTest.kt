package com.github.damontecres.wholphin.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A multi-choice list can keep a least number of ticks (the screensaver's item types keep one). */
class MultiChoiceMinSelectedTest {
    @Test
    fun `unticking the last item is ignored with a minimum of one`() {
        val selected = mutableSetOf("Movies")
        assertFalse(toggleChoice(selected, "Movies", minSelected = 1))
        assertEquals(setOf("Movies"), selected)
    }

    @Test
    fun `unticking the last item is allowed with no minimum`() {
        val selected = mutableSetOf("Movies")
        assertTrue(toggleChoice(selected, "Movies", minSelected = 0))
        assertEquals(emptySet<String>(), selected)
    }

    @Test
    fun `unticking one of several is allowed with a minimum of one`() {
        val selected = mutableSetOf("Movies", "TV Shows")
        assertTrue(toggleChoice(selected, "Movies", minSelected = 1))
        assertEquals(setOf("TV Shows"), selected)
    }

    @Test
    fun `ticking is always allowed`() {
        val selected = mutableSetOf("Movies")
        assertTrue(toggleChoice(selected, "TV Shows", minSelected = 1))
        assertEquals(setOf("Movies", "TV Shows"), selected)
    }
}
