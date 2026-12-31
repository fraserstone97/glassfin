package com.github.damontecres.wholphin.services

import androidx.compose.runtime.snapshots.Snapshot
import androidx.navigation3.runtime.NavBackStack
import com.github.damontecres.wholphin.ui.nav.Destination
import org.acra.ACRA
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages navigating between pages and manages the app's back stack
 */
@Singleton
class NavigationManager
    @Inject
    constructor() {
        var backStack: MutableList<Destination> = NavBackStack(Destination.Home())

        /**
         * Index of a page another app opened directly and wants to come back from. Back on that
         * page calls [onExit] instead of popping it, so one press returns to the app that opened
         * it. Pages opened on top of it pop back to it as usual.
         */
        @Volatile
        var exitAt: Int? = null

        /** Sends this app to the back, showing the app that opened the [exitAt] page again. */
        @Volatile
        var onExit: (() -> Unit)? = null

        /** Set once Back has left through [onExit], until [endHandOff] tidies the stack. */
        @Volatile
        private var exited = false

        /**
         * Go to the specified [com.github.damontecres.wholphin.ui.nav.Destination]
         *
         * Going from one related title to the next doesn't pile them up: each takes the place of
         * the last, so Back returns to the title the browsing began on and then to where that was
         * opened. See [keptUnder].
         */
        fun navigateTo(destination: Destination) {
            synchronized(this) {
                val kept = keptUnder(backStack.toList(), destination, exitAt)
                val all = kept.size == backStack.size
                // One change, so the page being left still draws beneath the new one's fade
                Snapshot.withMutableSnapshot {
                    for (i in backStack.lastIndex downTo 0) {
                        if (i !in kept) backStack.removeAt(i)
                    }
                    // Dropping back to the very title being opened is enough
                    if (all || backStack.last() != destination) backStack.add(destination)
                }
            }
            log()
        }

        /**
         * Go to the specified [Destination], but reset the back stack to Home first
         */
        fun navigateToFromDrawer(destination: Destination) {
            goToHome()
            backStack.add(destination)
            log()
        }

        /**
         * Go to the previous page
         */
        fun goBack() {
            val exit = onExit
            val leave =
                synchronized(this) {
                    if (exit != null && exitAt != null && backStack.lastIndex == exitAt) {
                        // The page stays on screen while the app animates away
                        exitAt = null
                        exited = true
                        true
                    } else {
                        if (backStack.size > 1) {
                            backStack.removeLastOrNull()
                        }
                        false
                    }
                }
            if (leave) {
                Timber.i("Back returns to the app that opened this page")
                exit?.invoke()
                return
            }
            log()
        }

        /**
         * Once the app is hidden after a page another app opened, go back to Home (kept as it
         * was), so the next open shows Home rather than that page.
         *
         * @return true if the stack was trimmed
         */
        fun endHandOff(): Boolean {
            if (exitAt == null && !exited) return false
            goToHome()
            exited = false
            return true
        }

        /**
         * Go all the way back to the home page
         */
        fun goToHome() {
            exitAt = null
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
            if (backStack[0] !is Destination.Home) {
                backStack[0] = Destination.Home()
            }
            log()
        }

        /**
         * Go all the way back to the home page, and reload it from scratch
         */
        fun reloadHome() {
            goToHome()
            val id = (backStack[0] as Destination.Home).id + 1
            backStack[0] = Destination.Home(id)
            log()
        }

        /**
         * Resets the backstack to the specified destination
         */
        fun replace(destination: Destination) {
            exitAt = null
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
            if (backStack.isEmpty()) {
                backStack.add(0, destination)
            } else {
                backStack[0] = destination
            }
            log()
        }

        private fun log() {
            val dest = backStack.lastOrNull().toString()
            Timber.i("Current Destination: %s", dest)
            ACRA.errorReporter.putCustomData("destination", dest)
        }
    }

/**
 * Which pages of [stack] (by index) stay under [destination] when it opens.
 *
 * Everything stays unless [destination] is a title opened from another title. Then, of the titles,
 * people and collections browsed through in a row, only the first stays, plus the page just left if
 * [destination] was picked from a list on it: a person's or collection's titles, a series' episodes.
 * A page another app opened ([exitAt]) and everything under it always stay.
 */
internal fun keptUnder(
    stack: List<Destination>,
    destination: Destination,
    exitAt: Int? = null,
): Set<Int> {
    val all = stack.indices.toSet()
    if (!destination.isTitle) return all
    val before = stack.indexOfLast { !it.isTitle && !it.isTitleList }
    val start = maxOf(before + 1, exitAt ?: 0)
    if (start >= stack.lastIndex) return all
    val top = stack.last()
    val pickedFromTop = top.isTitleList || (top.isSeries && destination.isEpisode)
    return all.filterTo(mutableSetOf()) { it <= start || (it == stack.lastIndex && pickedFromTop) }
}

private val Destination.kind: BaseItemKind?
    get() =
        when (this) {
            is Destination.MediaItem -> type
            is Destination.SeriesOverview -> type
            else -> null
        }

private val Destination.isTitle: Boolean
    get() = kind == BaseItemKind.MOVIE || isSeries || isEpisode

private val Destination.isTitleList: Boolean
    get() = kind == BaseItemKind.PERSON || kind == BaseItemKind.BOX_SET

private val Destination.isSeries: Boolean
    get() = kind == BaseItemKind.SERIES

private val Destination.isEpisode: Boolean
    get() = kind == BaseItemKind.EPISODE
