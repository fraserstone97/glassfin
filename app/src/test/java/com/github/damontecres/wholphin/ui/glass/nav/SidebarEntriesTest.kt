package com.github.damontecres.wholphin.ui.glass.nav

import com.github.damontecres.wholphin.services.NavDrawerItemState
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class SidebarEntriesTest {
    private fun library(
        name: String,
        type: CollectionType,
    ): ServerNavDrawerItem {
        val id = UUID.randomUUID()
        return ServerNavDrawerItem(
            itemId = id,
            name = name,
            destination = Destination.MediaItem(id, BaseItemKind.COLLECTION_FOLDER, type),
            type = type,
        )
    }

    private val films = library("Films", CollectionType.MOVIES)
    private val shows = library("TV Shows", CollectionType.TVSHOWS)
    private val music = library("Music", CollectionType.MUSIC)

    /** Films and TV Shows shown, Music set to Hidden in Customize Sidebar. */
    private val state =
        NavDrawerItemState(
            items = listOf(NavDrawerItem.Favorites, films, shows),
            moreItems = listOf(music),
        )

    private fun entries(
        state: NavDrawerItemState = this.state,
        onItem: (Int, NavDrawerItem) -> Unit = { _, _ -> },
    ) = sidebarEntries(
        state = state,
        search = "Search",
        home = "Home",
        nowPlaying = "Now Playing",
        name = { (it as? ServerNavDrawerItem)?.name ?: it.id },
        onSearch = {},
        onHome = {},
        onNowPlaying = {},
        onItem = onItem,
    )

    @Test
    fun hiddenPagesStayOutOfTheSidebar() {
        assertEquals(
            listOf("search", "home", NavDrawerItem.Favorites.id, films.id, shows.id),
            entries().map { it.key },
        )
    }

    @Test
    fun nowPlayingFollowsHomeWhileSomethingPlays() {
        val keys = entries(state.copy(nowPlayingEnabled = true)).map { it.key }
        assertEquals(listOf("search", "home", "nowplaying"), keys.take(3))
    }

    @Test
    fun choosingAPagePassesItsIndexAmongAllPages() {
        var chosen: Pair<Int, NavDrawerItem>? = null
        entries(onItem = { index, item -> chosen = index to item })
            .first { it.key == shows.id }
            .onClick()
        assertEquals(2 to shows, chosen)
        assertEquals(shows, (state.items + state.moreItems)[2])
    }

    @Test
    fun hiddenLibrariesAreStillTopLevelPages() {
        val destinations = libraryDestinations(state)
        assertEquals(listOf(films.destination, shows.destination, music.destination), destinations)
        assertTrue(isTopLevel(music.destination, destinations))
    }

    @Test
    fun aHiddenCurrentPageFallsBackToHome() {
        val key = currentEntryKey(music.destination, state)
        assertEquals(music.id, key)
        assertEquals("home", currentEntry(entries(), key).key)
    }

    @Test
    fun aShownCurrentPageIsSelected() {
        assertEquals(films.id, currentEntry(entries(), currentEntryKey(films.destination, state)).key)
        assertEquals(NavDrawerItem.Favorites.id, currentEntry(entries(), currentEntryKey(Destination.Favorites, state)).key)
        assertEquals("search", currentEntry(entries(), currentEntryKey(Destination.Search(), state)).key)
    }

    @Test
    fun anUnknownPageFallsBackToHome() {
        assertEquals("home", currentEntry(entries(), currentEntryKey(Destination.Discover, state)).key)
    }

    @Test
    fun everyKindOfPageHasAVectorSymbol() {
        for (item in listOf(NavDrawerItem.Favorites, NavDrawerItem.More, NavDrawerItem.Discover)) {
            assertNotNull(item.id, iconFor(item))
        }
        for (type in CollectionType.entries) {
            val icon = iconFor(library(type.name, type))
            assertNotNull(type.name, icon)
            assertTrue(type.name, icon.root.iterator().hasNext())
        }
        assertNotNull(iconFor(null as CollectionType?))
        // Every entry carries a vector: there's no font glyph to fall back on.
        assertTrue(entries(state.copy(nowPlayingEnabled = true)).all { it.icon.root.iterator().hasNext() })
    }

    @Test
    fun librariesGetTheirOwnSymbols() {
        assertEquals(GlassIcons.Film, iconFor(CollectionType.MOVIES))
        assertEquals(GlassIcons.Tv, iconFor(CollectionType.TVSHOWS))
        // Live TV no longer shares TV Shows' symbol, and unknown kinds aren't shown as films.
        assertNotEquals(iconFor(CollectionType.TVSHOWS), iconFor(CollectionType.LIVETV))
        assertNotEquals(GlassIcons.Film, iconFor(CollectionType.UNKNOWN))
        assertEquals(SidebarIcons.Heart, iconFor(NavDrawerItem.Favorites))
        assertFalse(iconFor(CollectionType.MUSIC) == iconFor(CollectionType.PLAYLISTS))
    }

    @Test
    fun `the panel is as tall as its rows, and closes them up rather than leave the screen`() {
        assertEquals(884f, sidebarHeight(8))
        assertEquals(92f, sidebarPitch(8))
        assertEquals(1010f, sidebarHeight(12), 0.01f)
        assertEquals(true, sidebarPitch(12) < 92f)
    }
}
