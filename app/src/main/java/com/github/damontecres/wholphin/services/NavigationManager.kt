package com.github.damontecres.wholphin.services

import androidx.navigation3.runtime.NavBackStack
import com.github.damontecres.wholphin.ui.nav.Destination
import org.acra.ACRA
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
         */
        fun navigateTo(destination: Destination) {
            backStack.add(destination)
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
