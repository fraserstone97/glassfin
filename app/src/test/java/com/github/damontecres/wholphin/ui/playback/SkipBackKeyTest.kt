package com.github.damontecres.wholphin.ui.playback

import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import androidx.compose.ui.input.key.KeyEvent
import androidx.media3.common.Player
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** Left with the controls hidden must start the skip-back subtitles, not only seek. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class SkipBackKeyTest {
    private val player = mockk<Player>(relaxed = true).also { every { it.currentPosition } returns 600_000L }
    private val skippedFrom = mutableListOf<Long>()

    private fun handler() =
        PlaybackKeyHandler(
            player = player,
            controlsEnabled = true,
            skipWithLeftRight = true,
            seekBack = 10.seconds,
            seekForward = 10.seconds,
            getDurationMs = { 7_200_000L },
            controllerViewState = ControllerViewState(hideMilliseconds = 5_000L, controlsEnabled = true),
            updateSkipIndicator = {},
            clearSkipIndicator = {},
            skipBackOnResume = null,
            oneClickPause = true,
            onInteraction = {},
            onStop = {},
            onPlaybackDialogTypeClick = {},
            dpadSeekMode = DpadSeekMode.SEEKBAR_MINIMAL,
            onSeekToNext = {},
            onPSeekToPrevious = {},
            onSkipBack = { skippedFrom += it },
        )

    private fun press(
        h: PlaybackKeyHandler,
        code: Int,
    ) {
        h.onKeyEvent(KeyEvent(android.view.KeyEvent(ACTION_DOWN, code)))
        h.onKeyEvent(KeyEvent(android.view.KeyEvent(ACTION_UP, code)))
    }

    @Test
    fun leftSeeksBackAndStartsSubtitles() {
        val h = handler()
        press(h, KEYCODE_DPAD_LEFT)
        verify { player.seekTo(590_000L) }
        assertEquals(listOf(600_000L), skippedFrom)
    }

    @Test
    fun rightDoesNotStartSubtitles() {
        val h = handler()
        press(h, KEYCODE_DPAD_RIGHT)
        assertEquals(emptyList<Long>(), skippedFrom)
    }
}
