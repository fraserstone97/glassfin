package com.github.damontecres.wholphin.ui.glass

import android.app.Application
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.github.damontecres.wholphin.ui.components.fadeDurationMs
import com.github.damontecres.wholphin.ui.components.fadeInWhenLoaded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageFadeTimingTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `content loaded during a push fades within what is left of it`() {
        assertEquals(300, fadeDurationMs(elapsedMs = 0, pageMs = 300))
        assertEquals(150, fadeDurationMs(elapsedMs = 150, pageMs = 300))
        // Never quicker than 100 ms, so a late load still fades rather than cuts.
        assertEquals(100, fadeDurationMs(elapsedMs = 250, pageMs = 300))
        assertEquals(100, fadeDurationMs(elapsedMs = 400, pageMs = 300))
    }

    @Test
    fun `content loaded with no push running takes the usual fade`() {
        assertEquals(250, fadeDurationMs(elapsedMs = null, pageMs = 300))
    }

    @Test
    fun `page fade is linear over the push`() {
        val fade =
            TargetBasedAnimation(
                GlassTransitions.pageFadeSpec<Float>(),
                Float.VectorConverter,
                initialValue = 0f,
                targetValue = 1f,
            )
        assertEquals(0f, fade.getValueFromNanos(0L), 0.001f)
        assertEquals(0.5f, fade.getValueFromNanos(150_000_000L), 0.001f)
        assertEquals(1f, fade.getValueFromNanos(300_000_000L), 0.001f)
        assertEquals(300_000_000L, fade.durationNanos)
    }

    @Test
    fun `only the top page fades`() {
        val fade = 0.4f
        // Opening: the new page fades in, the page it covers stays opaque.
        assertEquals(fade, PageFades.pageAlpha(EnterExitState.Visible, popping = false, closing = false) { fade })
        assertEquals(1f, PageFades.pageAlpha(EnterExitState.PostExit, popping = false, closing = false) { fade })
        // Closing: the closing page fades out, the page it uncovers stays opaque.
        assertEquals(fade, PageFades.pageAlpha(EnterExitState.PostExit, popping = true, closing = true) { fade })
        assertEquals(1f, PageFades.pageAlpha(EnterExitState.Visible, popping = true, closing = false) { fade })
        // A push interrupting a pop: the page that was closing keeps fading out.
        assertEquals(fade, PageFades.pageAlpha(EnterExitState.PostExit, popping = false, closing = true) { fade })
    }

    private val backStack = mutableStateListOf("A")
    private var pageTransitionB: Transition<EnterExitState>? = null

    // Page B's content is loaded unless a test says otherwise, as a title page's is when gone back to.
    private var loadedB by mutableStateOf(true)

    private fun showPages() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val pageFades = remember { PageFades() }
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeLastOrNull() },
                entryDecorators = listOf(remember(pageFades) { pageFades.decorator() }),
                transitionSpec = { pageFades.push() },
                popTransitionSpec = { pageFades.pop() },
                entryProvider = { key ->
                    NavEntry(key) {
                        if (key == "B") pageTransitionB = LocalPageTransition.current
                        val colour =
                            when (key) {
                                "A" -> Color.Red
                                "B" -> Color.Blue
                                else -> Color.Green
                            }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .then(if (key == "B") Modifier.fadeInWhenLoaded(loadedB) else Modifier)
                                .background(colour)
                                .testTag(key),
                        )
                    }
                },
            )
        }
        compose.mainClock.advanceTimeBy(100)
    }

    private fun centreColour(): Color {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        return pixels[pixels.width / 2, pixels.height / 2]
    }

    private fun assertColour(
        expected: Color,
        actual: Color,
    ) {
        val tolerance = 0.09f
        assertEquals("red of $actual", expected.red, actual.red, tolerance)
        assertEquals("green of $actual", expected.green, actual.green, tolerance)
        assertEquals("blue of $actual", expected.blue, actual.blue, tolerance)
    }

    // A back stack change takes two frames to reach the screen: one to compose, one to draw.
    private fun navigate(change: () -> Unit) {
        Snapshot.withMutableSnapshot(change)
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
    }

    @Test
    fun `push fades the new page in over the old one, which stays opaque until the end`() {
        showPages()
        assertColour(Color.Red, centreColour())

        navigate { backStack.add("B") }
        // Both pages are on screen and the old one is still opaque: no dip to black.
        compose.onNodeWithTag("A").assertExists()
        compose.onNodeWithTag("B").assertExists()
        val start = centreColour()
        assertTrue("old page opaque at the start: $start", start.red + start.blue > 0.95f && start.red > 0.85f)

        compose.mainClock.advanceTimeBy(150)
        val transition = checkNotNull(pageTransitionB)
        assertTrue(transition.isRunning)
        val elapsedMs = transition.playTimeNanos / 1_000_000L
        assertTrue("elapsed $elapsedMs ms", elapsedMs in 100L..220L)
        // Partway: that much of the new page over the whole old page.
        val fraction = elapsedMs / 300f
        assertColour(Color(red = 1f - fraction, green = 0f, blue = fraction), centreColour())
        compose.onNodeWithTag("A").assertExists()

        compose.mainClock.advanceTimeBy(300)
        assertFalse(transition.isRunning)
        compose.onNodeWithTag("A").assertDoesNotExist()
        assertColour(Color.Blue, centreColour())
    }

    @Test
    fun `pop fades the closing page out over the page it uncovers`() {
        backStack.add("B")
        showPages()
        compose.mainClock.advanceTimeBy(500)
        assertColour(Color.Blue, centreColour())

        navigate { backStack.removeAt(backStack.lastIndex) }
        // Both pages are on screen and the closing one is still opaque.
        compose.onNodeWithTag("A").assertExists()
        compose.onNodeWithTag("B").assertExists()
        val start = centreColour()
        assertTrue("closing page opaque at the start: $start", start.red + start.blue > 0.95f && start.blue > 0.85f)

        compose.mainClock.advanceTimeBy(150)
        val transition = checkNotNull(pageTransitionB)
        assertTrue(transition.isRunning)
        val elapsedMs = transition.playTimeNanos / 1_000_000L
        assertTrue("elapsed $elapsedMs ms", elapsedMs in 100L..220L)
        // Partway: what is left of the closing page over the whole page beneath.
        val fraction = elapsedMs / 300f
        assertColour(Color(red = fraction, green = 0f, blue = 1f - fraction), centreColour())

        compose.mainClock.advanceTimeBy(300)
        assertFalse(transition.isRunning)
        compose.onNodeWithTag("B").assertDoesNotExist()
        assertColour(Color.Red, centreColour())
    }

    @Test
    fun `a push straight after Back lets the closing page finish fading out`() {
        backStack.add("B")
        showPages()
        compose.mainClock.advanceTimeBy(500)

        navigate { backStack.removeAt(backStack.lastIndex) }
        compose.mainClock.advanceTimeBy(100)
        val beforePush = centreColour()
        assertTrue("closing page partly faded: $beforePush", beforePush.blue in 0.3f..0.9f)

        // OK on page A before the pop has finished: C opens over the pages still on screen.
        Snapshot.withMutableSnapshot { backStack.add("C") }
        var lastBlue = beforePush.blue
        repeat(25) {
            compose.mainClock.advanceTimeByFrame()
            val colour = centreColour()
            // The closing page never comes back: its share of the picture only shrinks.
            assertTrue("closing page came back: $colour after $lastBlue", colour.blue <= lastBlue + 0.03f)
            lastBlue = colour.blue
        }
        compose.onNodeWithTag("B").assertDoesNotExist()
        assertColour(Color.Green, centreColour())
    }

    @Test
    fun `content that loads during the push is opaque by the time the old page goes`() {
        loadedB = false
        showPages()

        navigate { backStack.add("B") }
        compose.mainClock.advanceTimeBy(150)
        val transition = checkNotNull(pageTransitionB)
        assertTrue(transition.isRunning)
        Snapshot.withMutableSnapshot { loadedB = true }

        // Step to the end of the push: this frame is the last that still draws the old page.
        // The new page must cover it by now (a 250 ms fade from mid-push leaves it near 85 %,
        // and the window's black shows through once the old page goes).
        var frames = 0
        while (transition.isRunning && frames++ < 40) compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("A").assertExists()
        val end = centreColour()
        assertTrue("new page opaque as the old one goes: $end", end.blue > 0.95f)

        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("A").assertDoesNotExist()
    }
}
