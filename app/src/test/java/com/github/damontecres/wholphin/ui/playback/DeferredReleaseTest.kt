package com.github.damontecres.wholphin.ui.playback

import android.os.Looper
import androidx.compose.runtime.MutableState
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import com.github.damontecres.wholphin.mpv.MpvPlayer
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import io.github.peerless2012.ass.media.AssHandler
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class DeferredReleaseTest {
    private val exoPlayer = mockk<ExoPlayer>(relaxed = true)
    private val mediaSession = mockk<MediaSession>(relaxed = true)
    private val assHandler = mockk<AssHandler>(relaxed = true)

    /** Sets the GlassDebug switches that are off, as the adb broadcast would. */
    private fun setGlassDebugOff(names: Set<String>) {
        val field = GlassDebug::class.java.getDeclaredField("off\$delegate").apply { isAccessible = true }

        @Suppress("UNCHECKED_CAST")
        (field.get(null) as MutableState<Set<String>>).value = names
    }

    @After
    fun tearDown() {
        setGlassDebugOff(emptySet())
    }

    private fun idleFor(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun `ExoPlayer is stopped at once and released a second later`() {
        releasePlayer(exoPlayer, assHandler, mediaSession)

        verifyOrder {
            exoPlayer.stop()
            mediaSession.release()
        }
        verify(exactly = 0) { exoPlayer.release() }
        verify(exactly = 0) { assHandler.release() }

        idleFor(DEFERRED_RELEASE_MS - 100)
        verify(exactly = 0) { exoPlayer.release() }

        idleFor(100)
        verifyOrder {
            exoPlayer.release()
            assHandler.release()
        }
    }

    @Test
    fun `a player already released by a new playback isn't released again`() {
        releasePlayer(exoPlayer, assHandler, mediaSession)
        every { exoPlayer.isReleased } returns true

        idleFor(DEFERRED_RELEASE_MS)

        verify(exactly = 0) { exoPlayer.release() }
        // Its subtitle renderer is its own, so it is still freed
        verify(exactly = 1) { assHandler.release() }
    }

    @Test
    fun `MPV is released at once`() {
        val mpv = mockk<MpvPlayer>(relaxed = true)

        releasePlayer(mpv, null, mediaSession)

        verify(exactly = 1) { mpv.release() }
        verify(exactly = 1) { mediaSession.release() }
        verify(exactly = 0) { mpv.stop() }
    }

    @Test
    fun `with deferrelease switched off the release is immediate`() {
        setGlassDebugOff(setOf("deferrelease"))

        releasePlayer(exoPlayer, assHandler, mediaSession)

        verify(exactly = 1) { exoPlayer.release() }
        verify(exactly = 1) { mediaSession.release() }
        verify(exactly = 0) { exoPlayer.stop() }
        idleFor(DEFERRED_RELEASE_MS)
        verify(exactly = 1) { exoPlayer.release() }
        // As before the deferred release: the subtitle renderer is left to the garbage collector
        verify(exactly = 0) { assHandler.release() }
    }
}
