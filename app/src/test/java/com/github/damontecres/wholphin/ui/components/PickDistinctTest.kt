package com.github.damontecres.wholphin.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Genre art: each genre takes a title no earlier genre has, where it can. */
class PickDistinctTest {
    @Test
    fun skipsTitlesAlreadyUsed() {
        val picks = pickDistinct(listOf(listOf("a", "b"), listOf("a", "c"), listOf("b", "c", "d"))) { it }
        assertEquals(listOf("a", "c", "b"), picks)
    }

    @Test
    fun genreWithOneTitleKeepsIt() {
        // Comedy (first) could take the only documentary; it takes another title instead
        val picks = pickDistinct(listOf(listOf("nathan", "friends", "simpsons"), listOf("nathan"))) { it }
        assertEquals(listOf("friends", "nathan"), picks)
    }

    @Test
    fun fallsBackToFirstWhenAllUsed() {
        val picks = pickDistinct(listOf(listOf("a"), listOf("a"))) { it }
        assertEquals(listOf("a", "a"), picks)
    }

    @Test
    fun emptyListGivesNull() {
        val picks = pickDistinct(listOf(emptyList(), listOf("a"))) { it }
        assertEquals(listOf(null, "a"), picks)
    }
}
