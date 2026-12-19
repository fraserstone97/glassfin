package com.github.damontecres.wholphin.ui.components

import com.github.damontecres.wholphin.data.filter.DefaultFilterOptions
import com.github.damontecres.wholphin.data.filter.FavoriteFilter
import com.github.damontecres.wholphin.data.filter.FilterValueOption
import com.github.damontecres.wholphin.data.filter.GenreFilter
import com.github.damontecres.wholphin.data.filter.PlayedFilter
import com.github.damontecres.wholphin.data.filter.StudioFilter
import com.github.damontecres.wholphin.data.filter.YearFilter
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import org.jellyfin.sdk.api.client.exception.TimeoutException
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.util.UUID

class EmptyStateMessageTest {
    @Test
    fun `active filter says No Results`() {
        val filter = GetItemsFilter(played = false, years = listOf(1999))
        val text = emptyStateText(filter, DefaultFilterOptions, "Films")
        assertEquals(EmptyStateText("No Results", "Try a different filter."), text)
    }

    @Test
    fun `no filter says the library is empty`() {
        val text = emptyStateText(GetItemsFilter(), DefaultFilterOptions, "Films")
        assertEquals("Films", text.title)
        assertEquals("Nothing in this library yet.", text.message)
    }

    @Test
    fun `filters the user cannot change do not count`() {
        // Studios aren't offered on this page, so a studio in the page's own filter isn't "on".
        val filter = GetItemsFilter(studios = listOf(UUID.randomUUID()))
        val text = emptyStateText(filter, DefaultFilterOptions, "Films")
        assertEquals("Nothing in this library yet.", text.message)
    }

    @Test
    fun `page wording replaces the library one only without a filter`() {
        val own = EmptyStateText("No Favourites", "Nothing saved.")
        assertEquals(own, emptyStateText(GetItemsFilter(), DefaultFilterOptions, "Films", own))
        assertEquals(
            "No Results",
            emptyStateText(GetItemsFilter(favorite = true), DefaultFilterOptions, "Films", own).title,
        )
    }

    @Test
    fun `sort menu ticks exactly one field and offers both directions`() {
        val options = listOf(ItemSortBy.SORT_NAME, ItemSortBy.PREMIERE_DATE, ItemSortBy.DATE_CREATED)
        val rows = sortMenuRows(options, SortAndDirection(ItemSortBy.PREMIERE_DATE, SortOrder.DESCENDING))

        val fields = rows.filterIsInstance<SortMenuRow.By>()
        assertEquals(options, fields.map { it.sort })
        assertEquals(listOf(ItemSortBy.PREMIERE_DATE), fields.filter { it.checked }.map { it.sort })

        val directions = rows.filterIsInstance<SortMenuRow.Direction>()
        assertEquals(listOf(SortOrder.ASCENDING, SortOrder.DESCENDING), directions.map { it.direction })
        assertEquals(listOf(SortOrder.DESCENDING), directions.filter { it.checked }.map { it.direction })
        // Directions come after every field.
        assertTrue(rows.indexOf(directions.first()) > rows.indexOf(fields.last()))
    }

    @Test
    fun `choosing a sort row keeps the other half of the sort`() {
        val current = SortAndDirection(ItemSortBy.SORT_NAME, SortOrder.DESCENDING)
        assertEquals(
            SortAndDirection(ItemSortBy.DATE_CREATED, SortOrder.DESCENDING),
            SortMenuRow.By(ItemSortBy.DATE_CREATED, false).applyTo(current),
        )
        assertEquals(
            SortAndDirection(ItemSortBy.SORT_NAME, SortOrder.ASCENDING),
            SortMenuRow.Direction(SortOrder.ASCENDING, false).applyTo(current),
        )
    }

    @Test
    fun `list filters tick on and off and turn off when empty`() {
        val action = UUID.randomUUID()
        val drama = UUID.randomUUID()
        val actionValue = FilterValueOption("Action", action)
        val dramaValue = FilterValueOption("Drama", drama)

        val one = toggleFilterValue(GenreFilter, GetItemsFilter(), actionValue)
        assertEquals(listOf(action), one.genres)
        assertTrue(isFilterValueSelected(GenreFilter, one, actionValue))
        assertFalse(isFilterValueSelected(GenreFilter, one, dramaValue))

        val two = toggleFilterValue(GenreFilter, one, dramaValue)
        assertEquals(listOf(action, drama), two.genres)

        val none = toggleFilterValue(GenreFilter, toggleFilterValue(GenreFilter, two, actionValue), dramaValue)
        assertNull(none.genres)

        val year = toggleFilterValue(YearFilter, GetItemsFilter(), FilterValueOption("1999", 1999))
        assertEquals(listOf(1999), year.years)
        assertNull(toggleFilterValue(YearFilter, year, FilterValueOption("1999", 1999)).years)
    }

    @Test
    fun `single choice filters take the value and read in words`() {
        val unwatched = FilterValueOption("False", null)
        val filter = toggleFilterValue(PlayedFilter, GetItemsFilter(), unwatched)
        assertEquals(false, filter.played)
        assertTrue(isFilterValueSelected(PlayedFilter, filter, unwatched))
        assertFalse(isFilterValueSelected(PlayedFilter, filter, FilterValueOption("True", null)))
        assertEquals("Unwatched", filterValueLabel(PlayedFilter, unwatched))
        assertEquals("Favourites", filterValueLabel(FavoriteFilter, FilterValueOption("True", null)))
        assertEquals("Action", filterValueLabel(StudioFilter, FilterValueOption("Action", UUID.randomUUID())))
    }

    @Test
    fun `errors show one plain line`() {
        assertEquals("No channels were found.", errorLine("No channels were found.", null))
        assertEquals("First line", errorLine("First line\nsecond line", RuntimeException("boom")))
        assertEquals(
            "Couldn't connect to the server.",
            errorLine(null, RuntimeException("wrapped", ConnectException("refused"))),
        )
        assertEquals("Couldn't connect to the server.", errorLine(" ", IOException("reset")))
        assertEquals("Couldn't connect to the server.", errorLine(null, TimeoutException("slow")))
        assertEquals("Something went wrong.", errorLine(null, IllegalStateException("bad state")))
        assertEquals("Something went wrong.", errorLine(null, null))
    }
}
