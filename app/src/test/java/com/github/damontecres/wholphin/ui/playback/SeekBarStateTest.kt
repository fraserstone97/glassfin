package com.github.damontecres.wholphin.ui.playback

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.github.damontecres.wholphin.ui.playback.overlay.SCRUB_SEEK_PARAMETERS
import com.github.damontecres.wholphin.ui.playback.overlay.SEEK_DEBOUNCE_MS
import com.github.damontecres.wholphin.ui.playback.overlay.SeekBarState
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scrub moves wait for a pause, a click applies them at once, and scrub seeks may land on a keyframe. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeekBarStateTest {
    private fun exoPlayer(playing: Boolean = true) =
        mockk<ExoPlayer>(relaxed = true).also { every { it.playWhenReady } returns playing }

    @Test
    fun movesInsideThePauseEndInOneSeekToTheLast() =
        runTest {
            val player = exoPlayer()
            val state = SeekBarState(player, backgroundScope)
            state.onValueChange(10_000L)
            advanceTimeBy(200)
            state.onValueChange(20_000L)
            advanceTimeBy(200)
            state.onValueChange(30_000L)
            assertTrue(state.isSeekPending)

            advanceTimeBy(SEEK_DEBOUNCE_MS - 1)
            runCurrent()
            verify(exactly = 0) { player.seekTo(any<Long>()) }

            advanceTimeBy(1)
            runCurrent()
            verify(exactly = 1) { player.seekTo(30_000L) }
            verify(exactly = 1) { player.seekTo(any<Long>()) }
            assertFalse(state.isSeekPending)
        }

    @Test
    fun commitSeeksAtOnceAndCancelsTheWaitingSeek() =
        runTest {
            val player = exoPlayer()
            val state = SeekBarState(player, backgroundScope)
            state.onValueChange(30_000L)
            advanceTimeBy(100)

            state.commitNow()
            verify(exactly = 1) { player.seekTo(30_000L) }

            advanceTimeBy(5_000)
            runCurrent()
            verify(exactly = 1) { player.seekTo(any<Long>()) }
            assertFalse(state.isSeekPending)
        }

    @Test
    fun scrubSeeksMayLandNearbyThenExactSeekingComesBack() =
        runTest {
            val player = exoPlayer()
            val state = SeekBarState(player, backgroundScope)
            state.onValueChange(30_000L)
            state.commitNow()
            verifyOrder {
                player.setSeekParameters(SCRUB_SEEK_PARAMETERS)
                player.seekTo(30_000L)
                player.setSeekParameters(SeekParameters.EXACT)
            }
            assertEquals(1_500_000L, SCRUB_SEEK_PARAMETERS.toleranceBeforeUs)
            assertEquals(1_500_000L, SCRUB_SEEK_PARAMETERS.toleranceAfterUs)
        }

    @Test
    fun aPlainPlayerJustSeeks() =
        runTest {
            val player = mockk<Player>(relaxed = true)
            val state = SeekBarState(player, backgroundScope)
            state.onValueChange(30_000L)
            advanceTimeBy(SEEK_DEBOUNCE_MS + 1)
            runCurrent()
            verify {
                player.isCommandAvailable(any())
                player.seekTo(30_000L)
            }
            confirmVerified(player)
        }

    @Test
    fun aClickPlaysWhenPausedButLeavingTheBarDoesNot() =
        runTest {
            val paused = exoPlayer(playing = false)
            SeekBarState(paused, backgroundScope).apply {
                onValueChange(30_000L)
                commitNow(resume = false)
            }
            verify(exactly = 1) { paused.seekTo(30_000L) }
            verify(exactly = 0) { paused.play() }

            SeekBarState(paused, backgroundScope).apply {
                onValueChange(40_000L)
                commitNow()
            }
            verify(exactly = 1) { paused.seekTo(40_000L) }
            verify(exactly = 1) { paused.play() }

            val playing = exoPlayer(playing = true)
            SeekBarState(playing, backgroundScope).commitNow()
            verify(exactly = 0) { playing.seekTo(any<Long>()) }
            verify(exactly = 0) { playing.play() }
        }

    @Test
    fun cancelDropsTheWaitingSeek() =
        runTest {
            val player = exoPlayer()
            val state = SeekBarState(player, backgroundScope)
            state.onValueChange(30_000L)
            state.cancelPending()
            advanceTimeBy(5_000)
            runCurrent()
            verify(exactly = 0) { player.seekTo(any<Long>()) }
        }

    @Test
    fun theOverlayFindsThePagesStateForItsPlayer() =
        runTest {
            val player = exoPlayer()
            val first = SeekBarState(player, backgroundScope)
            val second = SeekBarState(player, backgroundScope)
            SeekBarState.register(player, first)
            assertSame(first, SeekBarState.of(player))
            SeekBarState.register(player, second)
            // An older state leaving doesn't remove the newer one
            SeekBarState.unregister(player, first)
            assertSame(second, SeekBarState.of(player))
            SeekBarState.unregister(player, second)
            assertNull(SeekBarState.of(player))
        }
}
