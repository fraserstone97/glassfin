package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.ui.nav.Destination
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/** Back on a page another app opened returns to that app, once, without popping the page. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class NavigationManagerTest {
    private val item = Destination.MediaItem(UUID.randomUUID(), BaseItemKind.MOVIE)
    private val playback = Destination.Playback(UUID.randomUUID(), 0L)

    private fun handedOff(): Pair<NavigationManager, MutableList<Unit>> {
        val exits = mutableListOf<Unit>()
        val nav = NavigationManager()
        nav.onExit = { exits += Unit }
        nav.backStack.add(item)
        nav.exitAt = nav.backStack.lastIndex
        return nav to exits
    }

    @Test
    fun backOnHandedOffPageExitsOnceAndKeepsThePage() {
        val (nav, exits) = handedOff()

        nav.goBack()

        assertEquals(1, exits.size)
        assertEquals(listOf(Destination.Home(), item), nav.backStack.toList())
        assertNull(nav.exitAt)
    }

    @Test
    fun pageOpenedOnTopPopsBackToTheHandedOffPage() {
        val (nav, exits) = handedOff()
        nav.navigateTo(playback)

        nav.goBack()
        assertEquals(0, exits.size)
        assertEquals(listOf(Destination.Home(), item), nav.backStack.toList())

        nav.goBack()
        assertEquals(1, exits.size)
    }

    @Test
    fun sidebarNavigationClearsTheHandOff() {
        val (nav, exits) = handedOff()

        nav.navigateToFromDrawer(Destination.Favorites)
        assertNull(nav.exitAt)

        nav.goBack()
        assertEquals(0, exits.size)
        assertEquals(listOf(Destination.Home()), nav.backStack.toList())
    }

    @Test
    fun homeReloadAndReplaceClearTheHandOff() {
        handedOff().first.also { it.goToHome() }.let { assertNull(it.exitAt) }
        handedOff().first.also { it.reloadHome() }.let { assertNull(it.exitAt) }
        handedOff().first.also { it.replace(Destination.Favorites) }.let { assertNull(it.exitAt) }
    }

    @Test
    fun endHandOffTrimsToTheSameHomeAfterLeaving() {
        val (nav, _) = handedOff()
        nav.goBack()

        assertTrue(nav.endHandOff())
        assertEquals(listOf(Destination.Home()), nav.backStack.toList())
        // Nothing left to tidy the next time
        assertFalse(nav.endHandOff())
    }

    @Test
    fun endHandOffTrimsWhenLeftWithoutBack() {
        // Home pressed mid-film: the hand-off is still marked
        val (nav, _) = handedOff()
        nav.navigateTo(playback)

        assertTrue(nav.endHandOff())
        assertEquals(listOf(Destination.Home()), nav.backStack.toList())
        assertNull(nav.exitAt)
    }

    @Test
    fun endHandOffLeavesOrdinaryStacksAlone() {
        val nav = NavigationManager()
        nav.navigateTo(item)

        assertFalse(nav.endHandOff())
        assertEquals(listOf(Destination.Home(), item), nav.backStack.toList())
    }

    @Test
    fun withoutAHostBackPopsAsUsual() {
        val (nav, exits) = handedOff()
        nav.onExit = null

        nav.goBack()

        assertEquals(0, exits.size)
        assertEquals(listOf(Destination.Home()), nav.backStack.toList())
    }

    private fun page(kind: BaseItemKind) = Destination.MediaItem(UUID.randomUUID(), kind)

    private fun opened(vararg pages: Destination) = NavigationManager().apply { pages.forEach(::navigateTo) }

    private fun NavigationManager.pages() = backStack.drop(1)

    @Test
    fun backFromAnyRelatedTitleReturnsToTheFirst() {
        val (first, second, third, fourth) = List(4) { page(BaseItemKind.MOVIE) }
        val nav = opened(first, second, third, fourth)
        assertEquals(listOf(first, fourth), nav.pages())

        nav.goBack()
        assertEquals(listOf(first), nav.pages())
        nav.goBack()
        assertEquals(listOf(Destination.Home()), nav.backStack.toList())
    }

    @Test
    fun oneRelatedTitleIsAsBefore() {
        val (first, second) = List(2) { page(BaseItemKind.MOVIE) }
        assertEquals(listOf(first, second), opened(first, second).pages())
    }

    @Test
    fun titlesPickedFromAPersonGoBackToThem() {
        val (first, second, third, fourth) = List(4) { page(BaseItemKind.MOVIE) }
        val person = page(BaseItemKind.PERSON)

        assertEquals(listOf(first, second, person), opened(first, second, person).pages())
        assertEquals(listOf(first, person, third), opened(first, second, person, third).pages())
        assertEquals(listOf(first, fourth), opened(first, second, person, third, fourth).pages())
    }

    @Test
    fun titlesOpenedFromACollectionOrGridGoBackToIt() {
        val (first, second, third) = List(3) { page(BaseItemKind.MOVIE) }
        val collection = page(BaseItemKind.BOX_SET)

        assertEquals(listOf(collection, third), opened(collection, first, second, third).pages())
        assertEquals(
            listOf(Destination.Favorites, first, third),
            opened(Destination.Favorites, first, second, third).pages(),
        )
    }

    @Test
    fun episodesGoBackToTheirSeries() {
        val movie = page(BaseItemKind.MOVIE)
        val between = page(BaseItemKind.MOVIE)
        val series = page(BaseItemKind.SERIES)
        val (one, two) = List(2) { page(BaseItemKind.EPISODE) }

        assertEquals(listOf(movie, series, one), opened(movie, between, series, one).pages())
        assertEquals(listOf(series, two), opened(series, one, two).pages())
    }

    @Test
    fun playbackKeepsThePageUnderIt() {
        val (first, second) = List(2) { page(BaseItemKind.MOVIE) }
        val nav = opened(first, second, playback)
        assertEquals(listOf(first, second, playback), nav.pages())

        nav.goBack()
        assertEquals(listOf(first, second), nav.pages())
    }

    @Test
    fun openingTheFirstTitleAgainGoesBackToIt() {
        val (first, second) = List(2) { page(BaseItemKind.MOVIE) }
        assertEquals(listOf(first), opened(first, second, first).pages())
    }

    @Test
    fun relatedTitlesKeepTheHandedOffPage() {
        val (nav, exits) = handedOff()
        repeat(3) { nav.navigateTo(page(BaseItemKind.MOVIE)) }

        nav.goBack()
        assertEquals(listOf(Destination.Home(), item), nav.backStack.toList())
        nav.goBack()
        assertEquals(1, exits.size)
    }
}
