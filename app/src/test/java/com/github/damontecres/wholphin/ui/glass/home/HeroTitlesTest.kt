package com.github.damontecres.wholphin.ui.glass.home

import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

class HeroTitlesTest {
    private fun item(
        name: String,
        type: BaseItemKind,
        added: String,
        lastMediaAdded: String? = null,
        art: Boolean = true,
        seriesId: UUID? = null,
        id: UUID = UUID.randomUUID(),
    ) = BaseItemDto(
        id = id,
        name = name,
        type = type,
        dateCreated = LocalDateTime.parse(added),
        dateLastMediaAdded = lastMediaAdded?.let { LocalDateTime.parse(it) },
        imageTags = if (art) mapOf(ImageType.LOGO to "logo") else emptyMap(),
        backdropImageTags = if (art) listOf("backdrop") else emptyList(),
        seriesId = seriesId,
    )

    @Test
    fun filmsAndShowsMixNewestFirst() {
        val films =
            listOf(
                item("Film A", BaseItemKind.MOVIE, "2026-12-04T10:00"),
                item("Film B", BaseItemKind.MOVIE, "2026-11-30T10:00"),
            )
        // A show sorts by its newest episode, not when the show itself was added.
        val shows =
            listOf(
                item("Show C", BaseItemKind.SERIES, "2026-12-04T11:00", lastMediaAdded = "2026-12-01T10:00"),
                item("Show D", BaseItemKind.SERIES, "2026-10-01T10:00", lastMediaAdded = "2026-12-05T10:00"),
            )
        assertEquals(
            listOf("Show D", "Film A", "Show C", "Film B"),
            heroTitles(films + shows, emptyMap()).map { it.name },
        )
    }

    @Test
    fun everyTitleIsKeptNotJustAFew() {
        val films = (1..25).map { item("Film $it", BaseItemKind.MOVIE, "2026-11-%02dT10:00".format(it)) }
        assertEquals(25, heroTitles(films, emptyMap()).size)
    }

    @Test
    fun anEpisodeStandsForItsShowOnce() {
        val showId = UUID.randomUUID()
        val show = item("Show E", BaseItemKind.SERIES, "2026-10-01T10:00", lastMediaAdded = "2026-12-02T10:00", id = showId)
        val latest =
            listOf(
                item("E1", BaseItemKind.EPISODE, "2026-12-02T10:00", seriesId = showId),
                item("S2", BaseItemKind.SEASON, "2026-12-02T09:00", seriesId = showId),
                item("Film F", BaseItemKind.MOVIE, "2026-12-03T10:00"),
            )
        assertEquals(listOf("Film F", "Show E"), heroTitles(latest, mapOf(showId to show)).map { it.name })
    }

    @Test
    fun titlesWithoutLogoOrBackdropAreLeftOut() {
        val latest =
            listOf(
                item("No art", BaseItemKind.MOVIE, "2026-12-04T10:00", art = false),
                item("Art", BaseItemKind.MOVIE, "2026-12-03T10:00"),
            )
        assertEquals(listOf("Art"), heroTitles(latest, emptyMap()).map { it.name })
    }

    @Test
    fun dotsMoveAlongWithTheTitles() {
        // Eight or fewer titles: every dot, no window.
        assertEquals(0, dotWindowStart(6, 5, 0))
        // Forward through 20 titles: the window waits until the active dot reaches the 7th place.
        var start = 0
        val starts =
            (0 until 20).map { active ->
                start = dotWindowStart(20, active, start)
                start
            }
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 12), starts)
        starts.forEachIndexed { active, s -> assert(active in s until s + MAX_DOTS) }
        // Wrapping from the last title to the first resets the window.
        assertEquals(0, dotWindowStart(20, 0, 12))
        // Going back from the first title to the last shows the end of the list.
        assertEquals(12, dotWindowStart(20, 19, 0))
        // Back one step from the window's 2nd place moves it back by one.
        assertEquals(4, dotWindowStart(20, 5, 5))
    }
}
