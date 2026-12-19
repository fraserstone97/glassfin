package com.github.damontecres.wholphin.ui.glass.home

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.data.model.HomeRowViewOptions
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.bleed
import com.github.damontecres.wholphin.ui.glass.captionReserve
import com.github.damontecres.wholphin.ui.glass.keepInViewDistance
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class HomeShelfLogicTest {
    @Test
    fun restoreColumn_onlyForTheRowFocusLeft() {
        val left = RowColumn(2, 5)
        assertEquals(5, restoreColumn(left, 2))
        assertEquals(-1, restoreColumn(left, 0))
        assertEquals(-1, restoreColumn(left, 3))
        // Focus left on the hero: no shelf restores.
        assertEquals(-1, restoreColumn(RowColumn(-1, 0), 0))
    }

    @Test
    fun loadingShape_landscapeForUpNextRows() {
        val options = HomeRowViewOptions()
        listOf(
            HomeRowConfig.ContinueWatching(viewOptions = options),
            HomeRowConfig.NextUp(viewOptions = options),
            HomeRowConfig.ContinueWatchingCombined(viewOptions = options),
        ).forEach { assertEquals(it.toString(), HomeLoadingShape.Landscape, homeLoadingShape(it)) }
    }

    @Test
    fun loadingShape_posterForLibraryRows() {
        val options = HomeRowViewOptions()
        listOf(
            HomeRowConfig.RecentlyAdded(parentId = UUID.randomUUID(), viewOptions = options),
            HomeRowConfig.RecentlyReleased(parentId = UUID.randomUUID(), viewOptions = options),
            HomeRowConfig.Favorite(kind = BaseItemKind.MOVIE),
            HomeRowConfig.Suggestions(parentId = UUID.randomUUID()),
            null,
        ).forEach { assertEquals(it.toString(), HomeLoadingShape.Poster, homeLoadingShape(it)) }
    }

    @Test
    fun loadingShape_reservesTheLoadedTilesCaptions() {
        // Up Next tiles always show a title and a second line; posters keep one line for focus.
        assertEquals(LockupShape.Landscape, HomeLoadingShape.Landscape.shape)
        assertEquals(captionReserve("Title", "S1, E2", true), HomeLoadingShape.Landscape.captionPx)
        assertEquals(LockupShape.Poster, HomeLoadingShape.Poster.shape)
        assertEquals(captionReserve("Title", null, false), HomeLoadingShape.Poster.captionPx)
    }

    @Test
    fun placeholderCount_reachesTheScreenEdge() {
        // ceil((1920 - 80) / (w + 40)): the last tile starts on screen and runs past its edge,
        // as the loaded row's last visible tile does.
        assertEquals(7, placeholderCount(LockupShape.Poster))
        assertEquals(5, placeholderCount(LockupShape.Landscape))
        listOf(LockupShape.Poster, LockupShape.Landscape).forEach { shape ->
            val step = shape.w + GlassLayout.TILE_GAP
            val n = placeholderCount(shape)
            assertTrue(GlassLayout.SAFE_X + (n - 1) * step < GlassLayout.SCREEN_W)
            assertTrue(GlassLayout.SAFE_X + n * step >= GlassLayout.SCREEN_W)
        }
    }

    @Test
    fun bleed_equalForEqualValues() {
        assertEquals(Modifier.bleed(60.dp, 130.dp), Modifier.bleed(60.dp, 130.dp))
        assertEquals(Modifier.bleed(60.dp, 130.dp).hashCode(), Modifier.bleed(60.dp, 130.dp).hashCode())
        assertNotEquals(Modifier.bleed(60.dp, 130.dp), Modifier.bleed(60.dp, 131.dp))
    }

    @Test
    fun keepInView_scrollsOnlyPastTheEdges() {
        val edge = 80f
        val width = 1920f
        // Inside the padded edges: no scroll.
        assertEquals(0f, keepInViewDistance(380f, 260f, width, edge))
        // Running past the right edge: just enough to show it.
        assertEquals(1880f + 260f - 1840f, keepInViewDistance(1880f, 260f, width, edge))
        // Past the left edge: back to it.
        assertEquals(-220f - 80f, keepInViewDistance(-220f, 260f, width, edge))
        // Wider than the space between the edges: lines up with the left edge.
        assertEquals(100f - 80f, keepInViewDistance(100f, 1800f, width, edge))
    }
}
