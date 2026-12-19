package com.github.damontecres.wholphin.ui.glass.home

import com.github.damontecres.wholphin.ui.glass.product.appleRating
import org.junit.Assert.assertEquals
import org.junit.Test

class RatingLabelTest {
    @Test
    fun countryPrefixIsDropped() {
        assertEquals("12A", ratingLabel("GB-12A"))
        assertEquals("15", ratingLabel("GB-15"))
        assertEquals("R", ratingLabel("US-R"))
    }

    @Test
    fun tvRatingsKeepTheirPrefix() {
        assertEquals("TV-14", ratingLabel("TV-14"))
        assertEquals("TV-MA", ratingLabel("TV-MA"))
        assertEquals("NC-17", ratingLabel("NC-17"))
    }

    @Test
    fun plainRatingsStay() {
        assertEquals("PG-13", ratingLabel("PG-13"))
        assertEquals("U", ratingLabel("U"))
        assertEquals("15", ratingLabel(" 15 "))
    }

    @Test
    fun nothingToShowIsBlank() {
        assertEquals("", ratingLabel(""))
        assertEquals("", ratingLabel("   "))
        assertEquals("", ratingLabel("GB-"))
        assertEquals("", ratingLabel("GB- "))
    }

    @Test
    fun informationRowsUseTheSameRule() {
        assertEquals("12A", "GB-12A".appleRating())
        assertEquals("PG-13", "PG-13".appleRating())
        assertEquals("TV-14", "TV-14".appleRating())
        assertEquals("NC-17", "NC-17".appleRating())
        assertEquals("PG-13", "US-PG-13".appleRating())
    }
}
