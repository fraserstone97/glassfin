package com.github.damontecres.wholphin.ui.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** While paused (pinned) the controls stay up; once playing again they time out as usual. */
@OptIn(ExperimentalCoroutinesApi::class)
class ControllerViewStateTest {
    @Test
    fun pinnedControlsNeverTimeOut() =
        runTest {
            val state = ControllerViewState(hideMilliseconds = 5_000L, controlsEnabled = true)
            backgroundScope.launch { state.observe() }
            runCurrent()
            state.pinned = true
            state.showControls()
            state.pulseControls()
            advanceTimeBy(60_000L)
            runCurrent()
            assertTrue(state.controlsVisible)
        }

    @Test
    fun unpinnedControlsHideAfterTheTimeout() =
        runTest {
            val state = ControllerViewState(hideMilliseconds = 5_000L, controlsEnabled = true)
            backgroundScope.launch { state.observe() }
            runCurrent()
            state.pinned = true
            state.showControls()
            advanceTimeBy(60_000L)
            runCurrent()
            state.pinned = false
            state.pulseControls()
            advanceTimeBy(4_900L)
            runCurrent()
            assertTrue(state.controlsVisible)
            advanceTimeBy(200L)
            runCurrent()
            assertFalse(state.controlsVisible)
        }

    @Test
    fun anExplicitTimeoutStillAppliesWhilePinned() =
        runTest {
            val state = ControllerViewState(hideMilliseconds = 5_000L, controlsEnabled = true)
            backgroundScope.launch { state.observe() }
            runCurrent()
            state.pinned = true
            state.showControls(1_000L)
            advanceTimeBy(1_100L)
            runCurrent()
            assertFalse(state.controlsVisible)
        }
}
