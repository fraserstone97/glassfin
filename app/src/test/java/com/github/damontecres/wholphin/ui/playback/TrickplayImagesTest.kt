package com.github.damontecres.wholphin.ui.playback

import androidx.compose.ui.graphics.ImageBitmap
import com.github.damontecres.wholphin.ui.playback.overlay.TrickplayGrid
import com.github.damontecres.wholphin.ui.playback.overlay.TrickplayImages
import com.github.damontecres.wholphin.ui.playback.overlay.TrickplayTile
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Where each trickplay thumbnail sits, and which sheets load ahead of the scrub head. */
@OptIn(ExperimentalCoroutinesApi::class)
class TrickplayImagesTest {
    // Two hours at one thumbnail per 10 s: 720 thumbnails, 7 full sheets and one of 20.
    private val grid =
        TrickplayGrid(intervalMs = 10_000, cols = 10, rows = 10, tileW = 320, tileH = 180, thumbnailCount = 720)

    @Test
    fun positionsFindTheirSheetColumnAndRow() {
        assertEquals(8, grid.sheetCount)
        assertEquals(TrickplayTile(0, 0, 0), grid.tileAt(0L))
        assertEquals(TrickplayTile(0, 0, 0), grid.tileAt(9_999L))
        assertEquals(TrickplayTile(0, 1, 0), grid.tileAt(10_000L))
        assertEquals(TrickplayTile(0, 3, 2), grid.tileAt(235_000L))
        assertEquals(TrickplayTile(0, 9, 9), grid.tileAt(999_999L))
        assertEquals(TrickplayTile(1, 0, 0), grid.tileAt(1_000_000L))
        assertEquals(TrickplayTile(3, 5, 4), grid.tileAt(3_455_000L))
    }

    @Test
    fun theLastSheetHoldsOnlyWhatIsLeft() {
        assertEquals(TrickplayTile(7, 0, 0), grid.tileAt(7_000_000L))
        assertEquals(TrickplayTile(7, 9, 1), grid.tileAt(7_195_000L))
        // Past the last thumbnail stays on it
        assertEquals(TrickplayTile(7, 9, 1), grid.tileAt(7_300_000L))
        assertEquals(100, grid.tilesIn(6))
        assertEquals(20, grid.tilesIn(7))

        val short = TrickplayGrid(10_000, 10, 10, 320, 180, thumbnailCount = 705)
        assertEquals(5, short.tilesIn(7))
        assertEquals(TrickplayTile(7, 4, 0), short.tileAt(7_049_000L))
    }

    @Test
    fun aDecodedSheetsScaleFollowsTheLayoutItCameIn() {
        // Full sheets, as made and when decoded smaller
        assertEquals(1f, grid.sheetScale(0, 3200, 1800), 0.001f)
        assertEquals(0.64f, grid.sheetScale(3, 2048, 1152), 0.001f)
        // A last sheet of 20 is two full rows wide whether padded or not
        assertEquals(1f, grid.sheetScale(7, 3200, 1800), 0.001f)
        assertEquals(1f, grid.sheetScale(7, 3200, 360), 0.001f)

        // A last sheet of 5: padded out to the whole grid, or only the 5 in one row
        val short = TrickplayGrid(10_000, 10, 10, 320, 180, thumbnailCount = 705)
        assertEquals(1f, short.sheetScale(7, 3200, 1800), 0.001f)
        assertEquals(1f, short.sheetScale(7, 1600, 180), 0.001f)
        assertEquals(0.5f, short.sheetScale(7, 1600, 900), 0.001f)
        assertEquals(1f, short.sheetScale(6, 3200, 1800), 0.001f)
    }

    @Test
    fun closestThumbnailInAnotherSheetIsItsNearEdge() {
        assertEquals(699, grid.closestIn(6, 750))
        assertEquals(700, grid.closestIn(7, 650))
        assertEquals(719, grid.closestIn(7, 900))
        assertEquals(342, grid.closestIn(3, 342))
    }

    @Test
    fun nearingASheetEdgeLoadsTheNextSheetInTheDirectionOfTravelOnly() {
        // Last thumbnail of sheet 0
        assertEquals(1, grid.upcomingSheet(995_000L, forward = true))
        assertNull(grid.upcomingSheet(995_000L, forward = false))
        // Two thumbnails short of the edge: only a longer move reaches it
        assertNull(grid.upcomingSheet(985_000L, forward = true))
        assertEquals(1, grid.upcomingSheet(985_000L, forward = true, lookaheadMs = 30_000L))
        // First thumbnail of sheet 1
        assertEquals(0, grid.upcomingSheet(1_005_000L, forward = false))
        assertNull(grid.upcomingSheet(1_005_000L, forward = true))
        // Into the short last sheet, and nothing beyond either end
        assertEquals(7, grid.upcomingSheet(6_995_000L, forward = true))
        assertNull(grid.upcomingSheet(7_195_000L, forward = true))
        assertNull(grid.upcomingSheet(5_000L, forward = false))
        val sevenSheets = TrickplayGrid(10_000, 10, 10, 320, 180, thumbnailCount = 700)
        assertNull(sevenSheets.upcomingSheet(6_995_000L, forward = true))
    }

    /** Lets loads started in the background scope finish (it isn't waited for by advanceUntilIdle). */
    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun images(
        scope: CoroutineScope,
        decoded: MutableList<String>,
    ) = TrickplayImages(
        grid = grid,
        urlFor = { "sheet$it" },
        scope = scope,
        decode = { url ->
            decoded += url
            delay(100)
            mockk<ImageBitmap>(relaxed = true)
        },
    )

    @Test
    fun eachSheetLoadsOnce() =
        runTest {
            val decoded = mutableListOf<String>()
            val images = images(backgroundScope, decoded)
            images.request(2)
            images.request(2)
            advanceTimeBy(50)
            images.show(2)
            settle()
            images.request(2)
            settle()
            assertEquals(listOf("sheet2"), decoded)
            assertNotNull(images.bitmap(2))
        }

    @Test
    fun focusLoadsTheSheetUnderThePlayheadFirstThenItsNeighbours() =
        runTest {
            val decoded = mutableListOf<String>()
            val images = images(backgroundScope, decoded)
            images.prefetchAround(3_455_000L)
            runCurrent()
            assertEquals(listOf("sheet3"), decoded)
            settle()
            assertEquals(listOf("sheet3", "sheet4", "sheet2"), decoded)
        }

    @Test
    fun onlyTheSheetsNearestTheHeadAreKept() =
        runTest {
            val decoded = mutableListOf<String>()
            val images = images(backgroundScope, decoded)
            images.show(3)
            for (s in listOf(0, 1, 2, 4, 5)) images.request(s)
            settle()
            assertEquals(setOf(2, 3, 4), (0..7).filter { images.bitmap(it) != null }.toSet())
            // While a sheet loads, the closest loaded one stands in
            assertEquals(4, images.closestLoaded(560))
            assertEquals(2, images.closestLoaded(5))
            assertEquals(3, images.closestLoaded(350))
        }

    @Test
    fun scrubbingTowardsAnEdgeLoadsTheNextSheet() =
        runTest {
            val decoded = mutableListOf<String>()
            val images = images(backgroundScope, decoded)
            images.onScrub(fromMs = 975_000L, toMs = 985_000L)
            runCurrent()
            assertEquals(emptyList<String>(), decoded)
            images.onScrub(fromMs = 985_000L, toMs = 995_000L)
            runCurrent()
            assertEquals(listOf("sheet1"), decoded)
        }

    @Test
    fun clearDropsSheetsAndStopsLoading() =
        runTest {
            val decoded = mutableListOf<String>()
            val images = images(backgroundScope, decoded)
            images.request(0)
            settle()
            images.request(1)
            runCurrent()
            images.clear()
            settle()
            assertNull(images.bitmap(0))
            assertNull(images.bitmap(1))
            assertNull(images.closestLoaded(50))
        }
}
