package com.github.damontecres.wholphin.ui.glass

import android.app.Application
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.components.DialogItem
import com.github.damontecres.wholphin.ui.components.DialogPopup
import com.github.damontecres.wholphin.ui.playback.subtitleDelayLabel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/**
 * Glass alerts and menus close with an animation: a button's or item's action runs at once, the
 * dismiss only once the panel has shrunk away, and keys pressed meanwhile do nothing.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class GlassDialogsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private var shown by mutableStateOf(true)
    private var confirmed = 0
    private var cancelled = 0
    private var dismissed = 0

    private fun showAlert() {
        compose.setContent {
            if (shown) {
                GlassAlert(
                    onDismissRequest = {
                        dismissed++
                        shown = false
                    },
                    title = "Clear searches?",
                    message = "This will remove search history from this device.",
                    buttons =
                        listOf(
                            GlassAlertButton("Confirm", { confirmed++ }),
                            GlassAlertButton("Cancel", { cancelled++ }),
                        ),
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Confirm").assertIsFocused()
        compose.mainClock.autoAdvance = false
    }

    /** Steps frames until [done], for at most [maxMs]. */
    private fun advanceUntil(
        maxMs: Long = 1_000,
        done: () -> Boolean,
    ) {
        var waited = 0L
        while (!done() && waited < maxMs) {
            compose.mainClock.advanceTimeByFrame()
            waited += FRAME_MS
        }
        check(done()) { "Not done after $maxMs ms" }
    }

    @Test
    fun confirmActsAtOnceButDismissesAfterTheClose() {
        showAlert()
        compose.onNodeWithContentDescription("Confirm").performKeyInput { pressKey(Key.DirectionCenter) }
        // The button's press plays, then its action runs.
        advanceUntil { confirmed == 1 }
        assertEquals(0, dismissed)
        compose.onAllNodes(isDialog()).assertCountEquals(1)

        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS / 2L)
        assertEquals(0, dismissed)
        compose.onAllNodes(isDialog()).assertCountEquals(1)

        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS.toLong())
        assertEquals(1, dismissed)
        compose.mainClock.advanceTimeByFrame()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
        assertEquals(1, confirmed)
        assertEquals(0, cancelled)
    }

    @Test
    fun keysDoNothingWhileTheAlertCloses() {
        showAlert()
        compose.onNodeWithContentDescription("Confirm").performKeyInput { pressKey(Key.DirectionCenter) }
        advanceUntil { confirmed == 1 }

        // Down would move to Cancel and Select would press it, were the keys not swallowed.
        compose.onNodeWithContentDescription("Confirm").performKeyInput { pressKey(Key.DirectionDown) }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithContentDescription("Confirm").assertIsFocused()
        compose.onNodeWithContentDescription("Confirm").performKeyInput { pressKey(Key.DirectionCenter) }
        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS / 2L)
        assertEquals(0, cancelled)
        assertEquals(1, confirmed)

        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS.toLong())
        assertEquals(1, dismissed)
        assertEquals(0, cancelled)
    }

    @Test
    fun menuItemActsAtOnceAndTheMenuGoesAfterTheClose() {
        var played = 0
        compose.setContent {
            if (shown) {
                DialogPopup(
                    showDialog = true,
                    title = "Film",
                    dialogItems =
                        listOf(
                            DialogItem(text = "Play", onClick = { played++ }),
                            DialogItem(text = "Mark as Watched", onClick = {}),
                        ),
                    onDismissRequest = {
                        dismissed++
                        shown = false
                    },
                    waitToLoad = false,
                )
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onAllNodes(isDialog()).assertCountEquals(1)
        // The first row has focus; Select picks it.
        compose.onNode(isDialog()).performKeyInput { pressKey(Key.DirectionCenter) }
        advanceUntil { played == 1 }
        assertEquals(0, dismissed)
        compose.onAllNodes(isDialog()).assertCountEquals(1)

        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS + 2 * FRAME_MS)
        assertEquals(1, dismissed)
        compose.mainClock.advanceTimeByFrame()
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    /** Shows a menu window, with a panel in it or not, and returns its motion. */
    private fun showMenuWindow(withPanel: Boolean): GlassDialogMotion {
        var motion: GlassDialogMotion? = null
        compose.setContent {
            if (shown) {
                GlassMenuDialog(
                    onDismissRequest = {
                        dismissed++
                        shown = false
                    },
                ) {
                    motion = LocalGlassDialogMotion.current
                    if (withPanel) {
                        GlassMenuPanel(title = "Menu") {
                            item { GlassMenuRow(title = "Row", onClick = {}) }
                        }
                    } else {
                        Box(Modifier.size(100.dp).focusable())
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        return checkNotNull(motion)
    }

    @Test
    fun backShrinksAMenuBeforeItGoes() {
        val motion = showMenuWindow(withPanel = true)
        compose.runOnUiThread { motion.dismiss() }
        assertEquals(0, dismissed)
        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS / 2L)
        assertEquals(0, dismissed)
        // A second Back finishes the close at once.
        compose.runOnUiThread { motion.dismiss() }
        assertEquals(1, dismissed)
        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS.toLong())
        assertEquals(1, dismissed)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun aWindowWithNothingToShrinkGoesAtOnce() {
        val motion = showMenuWindow(withPanel = false)
        compose.runOnUiThread { motion.dismiss() }
        assertEquals(1, dismissed)
        // The page's state change reaches the composition, and the window goes on the next frames.
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2 * FRAME_MS)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }

    @Test
    fun subtitleDelayShowsInMilliseconds() {
        assertEquals("0 ms", subtitleDelayLabel(Duration.ZERO))
        assertEquals("+250 ms", subtitleDelayLabel(250.milliseconds))
        assertEquals("−500 ms", subtitleDelayLabel((-500).milliseconds))
    }

    private companion object {
        const val FRAME_MS = 16L
    }
}
