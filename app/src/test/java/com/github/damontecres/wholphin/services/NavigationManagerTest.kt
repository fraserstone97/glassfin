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
}
