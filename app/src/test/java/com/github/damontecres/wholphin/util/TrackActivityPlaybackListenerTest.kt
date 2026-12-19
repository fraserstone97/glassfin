package com.github.damontecres.wholphin.util

import androidx.media3.common.Player
import com.github.damontecres.wholphin.ui.successResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.operations.PlayStateApi
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackProgressInfo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class TrackActivityPlaybackListenerTest {
    private val testDispatcher = StandardTestDispatcher()
    private val api = mockk<ApiClient>(relaxed = true)
    private val playStateApi = mockk<PlayStateApi>()
    private val player = mockk<Player>(relaxed = true)
    private val progress = mutableListOf<PlaybackProgressInfo>()

    private var playing = false
    private var positionMs = 5_000L

    private val itemId = UUID.randomUUID()

    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        every { api.playStateApi } returns playStateApi
        every { player.isPlaying } answers { playing }
        every { player.currentPosition } answers { positionMs }
        coEvery { playStateApi.reportPlaybackStart(any()) } returns successResponse(Unit)
        coEvery { playStateApi.reportPlaybackProgress(capture(progress)) } returns successResponse(Unit)
        coEvery { playStateApi.reportPlaybackStopped(any()) } returns successResponse(Unit)
    }

    @After
    fun tearDown() {
        WholphinDispatchers.reset()
    }

    private fun listener(playMethod: PlayMethod = PlayMethod.DIRECT_PLAY): TrackActivityPlaybackListener {
        val itemState = PlaybackItemState(itemId = itemId, playMethod = playMethod)
        return TrackActivityPlaybackListener(api, player) { itemState }
    }

    /** Moves time on in one-second steps, the position moving with it while playing. */
    private fun TestScope.play(seconds: Int) {
        repeat(seconds) {
            advanceTimeBy(1_000)
            runCurrent()
            if (playing) positionMs += 1_000
        }
    }

    @Test
    fun `progress every 10 s while playing`() =
        runTest(testDispatcher) {
            playing = true
            val listener = listener()
            listener.onIsPlayingChanged(true)
            runCurrent()
            coVerify(exactly = 1) { playStateApi.reportPlaybackStart(any()) }

            play(60)

            assertEquals(6, progress.size)
            assertTrue(progress.none { it.isPaused })
            listener.release()
            runCurrent()
            coVerify(exactly = 1) { playStateApi.reportPlaybackStopped(any()) }
        }

    @Test
    fun `a keep-alive every minute while paused`() =
        runTest(testDispatcher) {
            playing = true
            val listener = listener()
            listener.onIsPlayingChanged(true)
            runCurrent()

            playing = false
            listener.onIsPlayingChanged(false)
            runCurrent()
            // The pause itself is reported at once
            assertEquals(1, progress.size)
            assertTrue(progress.last().isPaused)

            play(5 * 60)

            // The pause, then five keep-alives over five minutes
            assertEquals(6, progress.size)
            assertTrue(progress.all { it.isPaused })
            assertTrue(progress.all { it.positionTicks == progress.first().positionTicks })
            listener.release()
            runCurrent()
        }

    @Test
    fun `a keep-alive every half minute while a transcode is paused`() =
        runTest(testDispatcher) {
            playing = false
            val listener = listener(PlayMethod.TRANSCODE)
            listener.init()
            runCurrent()

            play(5 * 60)

            assertEquals(10, progress.size)
            assertTrue(progress.all { it.isPaused })
            listener.release()
            runCurrent()
        }

    @Test
    fun `a seek while paused is reported at the next tick`() =
        runTest(testDispatcher) {
            playing = false
            val listener = listener()
            listener.init()
            runCurrent()

            positionMs = 600_000L
            play(10)

            assertEquals(1, progress.size)
            listener.release()
            runCurrent()
        }

    @Test
    fun `one start report for two quick starts`() =
        runTest(testDispatcher) {
            playing = true
            val listener = listener()
            listener.init()
            listener.init()
            listener.onIsPlayingChanged(false)
            listener.onIsPlayingChanged(true)
            runCurrent()

            coVerify(exactly = 1) { playStateApi.reportPlaybackStart(any()) }
            listener.release()
            runCurrent()
        }

    @Test
    fun `a failed start report is tried again on the next play`() =
        runTest(testDispatcher) {
            coEvery { playStateApi.reportPlaybackStart(any()) } throws IllegalStateException("offline") andThen
                successResponse(Unit)
            playing = true
            val listener = listener()
            listener.onIsPlayingChanged(true)
            runCurrent()
            listener.onIsPlayingChanged(true)
            runCurrent()

            coVerify(exactly = 2) { playStateApi.reportPlaybackStart(any()) }
            listener.release()
            runCurrent()
        }

    @Test
    fun `nothing is reported after release`() =
        runTest(testDispatcher) {
            playing = true
            val listener = listener()
            listener.onIsPlayingChanged(true)
            runCurrent()
            listener.release()
            runCurrent()

            play(30)
            listener.onIsPlayingChanged(false)
            runCurrent()

            assertEquals(0, progress.size)
        }
}
