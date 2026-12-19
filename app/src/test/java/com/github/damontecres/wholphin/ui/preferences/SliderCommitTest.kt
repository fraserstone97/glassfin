package com.github.damontecres.wholphin.ui.preferences

import com.github.damontecres.wholphin.ui.components.SliderCommit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A slider's values reach the save once the presses pause, at once on focus loss, or every press with no delay. */
@OptIn(ExperimentalCoroutinesApi::class)
class SliderCommitTest {
    @Test
    fun `presses within the delay save once with the final value`() =
        runTest {
            val commits = mutableListOf<Pair<Long, Long>>()
            val commit = SliderCommit(backgroundScope, 300) { commits += testScheduler.currentTime to it }

            // Five presses, 50 ms apart: at 0, 50, 100, 150 and 200 ms
            for (i in 0 until 5) {
                if (i > 0) advanceTimeBy(50)
                commit.step(10L + i)
            }
            advanceTimeBy(299)
            runCurrent()
            assertEquals(emptyList<Pair<Long, Long>>(), commits)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(500L to 14L), commits)

            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(1, commits.size)
        }

    @Test
    fun `focus loss saves the waiting value at once`() =
        runTest {
            val commits = mutableListOf<Pair<Long, Long>>()
            val commit = SliderCommit(backgroundScope, 300) { commits += testScheduler.currentTime to it }

            commit.step(5)
            advanceTimeBy(100)
            commit.step(6)
            advanceTimeBy(100)
            assertEquals(6L, commit.flush())
            assertEquals(listOf(200L to 6L), commits)

            // Nothing left to save later, and nothing more to report
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(1, commits.size)
            assertNull(commit.flush())
        }

    @Test
    fun `flush reports a value the timer already saved`() =
        runTest {
            val commits = mutableListOf<Long>()
            val commit = SliderCommit(backgroundScope, 300) { commits += it }

            commit.step(7)
            advanceTimeBy(300)
            runCurrent()
            assertEquals(listOf(7L), commits)
            assertEquals(7L, commit.flush())
            assertEquals(listOf(7L), commits)
        }

    @Test
    fun `no delay saves every press, as the slideshow filters do`() =
        runTest {
            val commits = mutableListOf<Pair<Long, Long>>()
            val commit = SliderCommit(backgroundScope, 0) { commits += testScheduler.currentTime to it }

            for (i in 0 until 5) {
                if (i > 0) advanceTimeBy(50)
                commit.step(i.toLong())
            }
            assertEquals(listOf(0L to 0L, 50L to 1L, 100L to 2L, 150L to 3L, 200L to 4L), commits)
        }

    @Test
    fun `select saves at once and drops the waiting value`() =
        runTest {
            val commits = mutableListOf<Long>()
            val commit = SliderCommit(backgroundScope, 300) { commits += it }

            commit.step(3)
            commit.now(4)
            advanceTimeBy(5_000)
            runCurrent()
            assertEquals(listOf(4L), commits)
        }
}
