package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.UUID

class OnePerShowTest {
    private val showA = UUID.randomUUID()
    private val showB = UUID.randomUUID()

    private fun episode(series: UUID) = BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.EPISODE, seriesId = series), true)

    private fun film() = BaseItem(BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.MOVIE), true)

    @Test
    fun keepsTheMostRecentEpisodeOfEachShow() {
        val recent = episode(showA)
        val other = episode(showB)
        val older = episode(showA)
        assertEquals(listOf(recent, other), onePerShow(listOf(recent, other, older)) { it })
    }

    @Test
    fun filmsAreAllKept() {
        val films = listOf(film(), film(), film())
        assertEquals(films, onePerShow(films) { it })
    }

    @Test
    fun nullsAreKept() {
        val e = episode(showA)
        assertEquals(listOf(e, null), onePerShow(listOf(e, null, episode(showA))) { it })
    }
}
