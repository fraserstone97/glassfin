package com.github.damontecres.wholphin.ui.detail

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.detail.collection.collectionSummary
import com.github.damontecres.wholphin.util.QueryResult
import com.github.damontecres.wholphin.util.RequestPager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

private fun film(year: Int?) =
    BaseItem(
        BaseItemDto(
            id = UUID.randomUUID(),
            type = BaseItemKind.MOVIE,
            name = "Film",
            productionYear = year,
        ),
    )

class CollectionViewModelSpanTest {
    /**
     * A paged list that serves [years] (one film per entry) and records every index read and
     * every page fetched.
     */
    private class RecordingPager(
        scope: CoroutineScope,
        private val years: List<Int?>,
        pageSize: Int,
    ) : RequestPager<BaseItem>(scope, pageSize) {
        val indicesRead = mutableListOf<Int>()
        val pagesFetched = mutableListOf<Int>()

        override fun get(index: Int): BaseItem? {
            indicesRead += index
            return super.get(index)
        }

        override suspend fun fetchPage(
            pageNumber: Int,
            includeTotalCount: Boolean,
        ): QueryResult<BaseItem> {
            pagesFetched += pageNumber
            val start = pageNumber * pageSize
            val page = years.subList(start, minOf(years.size, start + pageSize)).map(::film)
            return QueryResult(page, years.size)
        }
    }

    @Test
    fun theBoxSetsOwnYearsWinWhenItHasBoth() {
        val films = listOf(film(1985), film(1990))
        assertEquals("1977–2019", collectionSummary(1977, 2019, listOf(films)).yearSpan)
    }

    @Test
    fun theBoxSetsOwnYearsMakeOneYearWhenTheyMatch() {
        assertEquals("2004", collectionSummary(2004, 2004, listOf(listOf(film(2001)))).yearSpan)
    }

    @Test
    fun withoutAnEndYearTheSpanComesFromTheItems() {
        val films = listOf(film(2003), film(null), film(1999), film(2010))
        assertEquals("1999–2010", collectionSummary(2003, null, listOf(films)).yearSpan)
    }

    @Test
    fun itemsAllFromOneYearShowThatYear() {
        val films = listOf(film(2005), film(2005))
        assertEquals("2005", collectionSummary(null, null, listOf(films)).yearSpan)
    }

    @Test
    fun theSpanCoversEveryShelf() {
        val films = listOf(film(2001), film(2003))
        val shows = listOf(film(1994), film(2008))
        assertEquals("1994–2008", collectionSummary(null, null, listOf(films, shows)).yearSpan)
    }

    @Test
    fun itemsWithoutYearsFallBackToTheBoxSetsYear() {
        assertEquals("2003", collectionSummary(2003, null, listOf(listOf(film(null)))).yearSpan)
        assertNull(collectionSummary(null, null, listOf(listOf(film(null)))).yearSpan)
        assertNull(collectionSummary(null, null, emptyList()).yearSpan)
    }

    @Test
    fun anEmptyCollectionCountsNothing() {
        assertEquals(0, collectionSummary(null, null, emptyList()).itemCount)
        assertEquals(0, collectionSummary(null, null, listOf(emptyList())).itemCount)
    }

    @Test
    fun aPagedListIsReadOnlyAsFarAsItsFirstPage() =
        runTest {
            // 250 films over three pages; the later pages hold years the first page doesn't.
            val years = List(250) { i -> if (i < 100) 1990 + i % 10 else 2020 }
            val pager = RecordingPager(this, years, pageSize = 100)
            pager.init()

            val summary = collectionSummary(null, null, listOf(pager))
            advanceUntilIdle()

            assertEquals("1990–1999", summary.yearSpan)
            assertEquals(250, summary.itemCount)
            assertTrue("read past the first page: ${pager.indicesRead.maxOrNull()}", pager.indicesRead.all { it < 100 })
            assertEquals(listOf(0), pager.pagesFetched)
        }

    @Test
    fun theCountAddsUpEveryShelfWithoutWalkingIt() =
        runTest {
            val films = RecordingPager(this, List(120) { 2000 }, pageSize = 100)
            val shows = RecordingPager(this, List(3) { 2010 }, pageSize = 100)
            films.init()
            shows.init()

            val summary = collectionSummary(1999, 2015, listOf(films, shows))
            advanceUntilIdle()

            assertEquals(123, summary.itemCount)
            assertEquals("1999–2015", summary.yearSpan)
            // The box set's own years were enough, so no item was read at all.
            assertTrue(films.indicesRead.isEmpty())
            assertTrue(shows.indicesRead.isEmpty())
            assertEquals(listOf(0), films.pagesFetched)
            assertEquals(listOf(0), shows.pagesFetched)
        }
}
