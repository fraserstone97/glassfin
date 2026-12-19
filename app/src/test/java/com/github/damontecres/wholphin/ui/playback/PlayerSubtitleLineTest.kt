package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.ui.playback.overlay.playerSubtitleLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The line above the player's title shows ratings as the product pages do. */
class PlayerSubtitleLineTest {
    private fun film(
        year: Int?,
        rating: String?,
    ) = playerSubtitleLine(isEpisode = false, season = null, episode = null, name = "Film", year = year, rating = rating)

    @Test
    fun aCountryPrefixIsDropped() {
        assertEquals("2016 · 15", film(2016, "GB-15"))
        assertEquals("2016 · 12A", film(2016, "GB-12A"))
    }

    @Test
    fun aRatingLeftEmptyIsLeftOut() {
        assertEquals("2016", film(2016, "GB-"))
        assertEquals("2016", film(2016, ""))
        assertEquals("2016", film(2016, null))
    }

    @Test
    fun usRatingsStayWhole() {
        assertEquals("2016 · PG-13", film(2016, "PG-13"))
        assertEquals("2016 · TV-14", film(2016, "TV-14"))
        assertEquals("2016 · R", film(2016, "R"))
    }

    @Test
    fun noYearOrRating() {
        assertEquals("15", film(null, "GB-15"))
        assertNull(film(null, null))
        assertNull(film(null, "GB-"))
    }

    @Test
    fun episodesShowSeasonEpisodeAndName() {
        assertEquals(
            "S1, E2 · Deuce",
            playerSubtitleLine(isEpisode = true, season = 1, episode = 2, name = "Deuce", year = 2016, rating = "GB-15"),
        )
        assertEquals(
            "E2",
            playerSubtitleLine(isEpisode = true, season = null, episode = 2, name = null, year = null, rating = null),
        )
    }
}
