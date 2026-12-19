package com.github.damontecres.wholphin.ui.glass.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HeroStateTest {
    /** A frame clock that runs 60 frames a second at once, calling [onFrame] after each. */
    private class TestClock(
        private val onFrame: () -> Unit = {},
    ) : MonotonicFrameClock {
        private var nanos = 0L

        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            nanos += 16_666_667L
            return onFrame(nanos).also { this.onFrame() }
        }
    }

    private fun composed(
        target: Int,
        settled: Int,
        count: Int,
    ) = (0 until count).filter { heroComposes(it, target, settled, count) }.toSet()

    private fun HeroState.composed() = (0 until count).filter { isNeighbour(it) }.toSet()

    @Test
    fun restingSlideAndItsNeighboursAreComposed() {
        assertEquals(setOf(1, 2, 3), composed(target = 2, settled = 2, count = 6))
        // Wrapping round the ends.
        assertEquals(setOf(5, 0, 1), composed(target = 0, settled = 0, count = 6))
        assertEquals(setOf(4, 5, 0), composed(target = 5, settled = 5, count = 6))
        // Three or fewer: all of them.
        assertEquals(setOf(0, 1, 2), composed(target = 0, settled = 0, count = 3))
    }

    @Test
    fun oneStepChangeComposesNothingNew() {
        // Heading for a neighbour: the same three slides.
        assertEquals(setOf(1, 2, 3), composed(target = 3, settled = 2, count = 6))
        assertEquals(setOf(1, 2, 3), composed(target = 1, settled = 2, count = 6))
    }

    @Test
    fun quickDoubleStepBringsItsTargetInAtOnce() {
        assertEquals(setOf(1, 2, 3, 4), composed(target = 4, settled = 2, count = 6))
        assertEquals(setOf(0, 1, 2, 3), composed(target = 0, settled = 2, count = 6))
    }

    @Test
    fun settledStartsAtTheInitialSlide() {
        val state = HeroState(6, 4)
        assertEquals(4, state.settled)
        assertEquals(4, state.index)
        assertEquals(setOf(3, 4, 5), state.composed())
        assertEquals(0, HeroState(0).settled)
    }

    @Test
    fun oneStepChangeComposesTheNextSlideOnlyOnceItHasFinished() {
        val state = HeroState(6, 2)
        val during = mutableSetOf<Int>()
        runBlocking(TestClock { during += state.composed() }) { state.step(1) }
        assertEquals(setOf(1, 2, 3), during)
        assertEquals(3, state.settled)
        assertEquals(setOf(2, 3, 4), state.composed())
    }

    @Test
    fun twoStepChangeComposesItsTargetFromTheStart() {
        val state = HeroState(6, 2)
        val frames = mutableListOf<Set<Int>>()
        runBlocking(TestClock { frames += state.composed() }) { state.step(2) }
        assertEquals(setOf(1, 2, 3, 4), frames.first())
        assertTrue(frames.all { it == setOf(1, 2, 3, 4) })
        assertEquals(4, state.settled)
        assertEquals(setOf(3, 4, 5), state.composed())
    }

    @Test
    fun steppingBackWrapsRoundTheStart() {
        val state = HeroState(6, 0)
        runBlocking(TestClock()) { state.step(-1) }
        assertEquals(5, state.settled)
        assertEquals(setOf(4, 5, 0), state.composed())
    }

    @Test
    fun changeEndsWithoutAVisibleSnap() {
        val state = HeroState(6, 2)
        val positions = mutableListOf<Float>()
        runBlocking(TestClock { positions += state.pos.value }) { state.step(1) }
        assertEquals(3f, positions.last(), 0f)
        // The last frame lands on the slide from about the threshold away (a few px of window),
        // not from the spring's default of 0.01 (about 19 px).
        val lastJump = abs(positions.last() - positions[positions.size - 2])
        assertTrue("last jump $lastJump", lastJump < 1.5f * HERO_SETTLE_THRESHOLD)
        // Every step before it moved forwards, with no overshoot.
        assertEquals(positions, positions.sorted())
    }

    @Test
    fun slideTwoAlongInTheDirectionOfTravelIsLoadedAhead() {
        assertEquals(4, heroWarmTarget(settled = 2, heading = 1, count = 6))
        assertEquals(0, heroWarmTarget(settled = 2, heading = -1, count = 6))
        assertEquals(1, heroWarmTarget(settled = 5, heading = 1, count = 6))
        assertEquals(5, heroWarmTarget(settled = 1, heading = -1, count = 6))
        // Never one that is already composed.
        for (count in 4..10) {
            for (s in 0 until count) {
                for (heading in listOf(1, -1)) {
                    val ahead = heroWarmTarget(s, heading, count)
                    assertTrue(!heroComposes(ahead, s, s, count))
                    // ...and it is a neighbour once the next change in that direction finishes.
                    assertTrue(heroComposes(ahead, Math.floorMod(s + heading, count), Math.floorMod(s + heading, count), count))
                }
            }
        }
        // Three or fewer slides are all composed: nothing to load ahead.
        assertEquals(-1, heroWarmTarget(settled = 0, heading = 1, count = 3))
    }

    @Test
    fun warmTargetFollowsTheLastChange() {
        val state = HeroState(6, 2)
        assertEquals(4, state.warmTarget())
        runBlocking(TestClock()) { state.step(-1) }
        assertEquals(1, state.settled)
        assertEquals(5, state.warmTarget())
    }

    /** Frames every 16 ms of the test's virtual time, so springs and tweens take their real time. */
    private class VirtualClock(
        private val scheduler: TestCoroutineScheduler,
    ) : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
            delay(16)
            return onFrame(scheduler.currentTime * 1_000_000L)
        }
    }

    /** Runs [block] on virtual time, with state changes reported to observers every frame. */
    private fun runOnFrames(block: suspend TestScope.() -> Unit) {
        val scheduler = TestCoroutineScheduler()
        runTest(StandardTestDispatcher(scheduler) + VirtualClock(scheduler)) {
            backgroundScope.launch {
                while (true) {
                    delay(16)
                    Snapshot.sendApplyNotifications()
                }
            }
            block()
        }
    }

    private fun CoroutineScope.runFill(state: HeroState) = launch { state.fill.animateTo(1f, tween(6000, easing = LinearEasing)) }

    @Test
    fun loadingAheadWaitsForASecondOfFill() =
        runOnFrames {
            val state = HeroState(6, 2)
            val fill = runFill(state)
            state.awaitSteadyFill(1000)
            val at = testScheduler.currentTime
            assertTrue("returned at $at", at in 1000L..1100L)
            fill.cancel()
        }

    @Test
    fun loadingAheadNeverLandsDuringAChange() =
        runOnFrames {
            val state = HeroState(6, 2)
            val fill = runFill(state)
            var changeEnded = -1L
            // Half a second into the fill, a key press changes the slide (which stops the fill);
            // the fill starts again once the change is over.
            val press =
                launch {
                    delay(500)
                    state.step(1)
                    changeEnded = testScheduler.currentTime
                    state.fill.animateTo(1f, tween(6000, easing = LinearEasing))
                }
            state.awaitSteadyFill(1000)
            assertTrue("change ended at $changeEnded", changeEnded > 500)
            assertTrue(!state.pos.isRunning)
            assertTrue("returned ${testScheduler.currentTime - changeEnded} ms after", testScheduler.currentTime - changeEnded >= 1000)
            fill.cancel()
            press.cancel()
        }

    @Test
    fun loadingAheadWaitsWhileTheSlideshowIsStopped() =
        runOnFrames {
            val state = HeroState(6, 2)
            // Half a second of fill, then the slideshow stops (the page scrolled to the shelves).
            val fill = runFill(state)
            launch {
                delay(500)
                fill.cancel()
            }
            assertEquals(null, withTimeoutOrNull(10_000) { state.awaitSteadyFill(1000) })
        }

    @Test
    fun fillMovesInFortyOneSteps() {
        val steps = (0..10_000).map { heroFillStep(it / 10_000f) }
        assertEquals(41, steps.toSet().size)
        assertEquals(0, steps.first())
        assertEquals(FILL_STEPS, steps.last())
        assertEquals(steps, steps.sorted())
        // Out of range values are held at the ends.
        assertEquals(0, heroFillStep(-0.5f))
        assertEquals(FILL_STEPS, heroFillStep(1.5f))
    }
}
