package com.github.damontecres.wholphin.ui.playback

import android.view.KeyEvent.ACTION_DOWN
import android.view.KeyEvent.ACTION_UP
import android.view.KeyEvent.KEYCODE_DPAD_LEFT
import android.view.KeyEvent.KEYCODE_DPAD_RIGHT
import android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
import androidx.compose.ui.input.key.KeyEvent
import androidx.media3.common.Player
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/**
 * Holding Left/Right (or fast-forward) gathers a target and seeks to it now and then for the
 * picture, then once more on release, instead of a full seek on every key repeat.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class HoldSeekTest {
    private val durationMs = 7_200_000L
    private var now = 0L
    private val seeks = mutableListOf<Long>()
    private val targets = mutableListOf<Long>()
    private val skippedFrom = mutableListOf<Long>()

    private fun player(positionMs: Long) =
        mockk<Player>(relaxed = true).also {
            every { it.currentPosition } returns positionMs
            every { it.seekTo(any<Long>()) } answers { seeks += firstArg<Long>() }
        }

    private fun handler(player: Player) =
        PlaybackKeyHandler(
            player = player,
            controlsEnabled = true,
            skipWithLeftRight = true,
            seekBack = 10.seconds,
            seekForward = 10.seconds,
            getDurationMs = { durationMs },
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
            onHoldSeekTarget = { targets += it },
            clock = { now },
        )

    private fun key(
        action: Int,
        code: Int,
        repeat: Int = 0,
        downTime: Long = 0L,
    ) = KeyEvent(android.view.KeyEvent(downTime, now, action, code, repeat))

    /** Repeats of one press (its [downTime]) from the first repeat to past the hold threshold. */
    private fun repeats(
        h: PlaybackKeyHandler,
        code: Int,
        downTime: Long,
        holdRepeats: Int,
    ) {
        for (repeat in 1 until HOLD_TO_SEEK_REPEAT_START_COUNT + holdRepeats) {
            now += 50
            h.onKeyEvent(key(ACTION_DOWN, code, repeat, downTime))
        }
    }

    /**
     * Presses [code] and holds it for [holdRepeats] repeats past the hold threshold, one every 50 ms,
     * then lets go. Returns how many seeks were made before the key was let go.
     */
    private fun hold(
        h: PlaybackKeyHandler,
        code: Int,
        holdRepeats: Int = 40,
    ): Int {
        h.onKeyEvent(key(ACTION_DOWN, code))
        val lastRepeat = HOLD_TO_SEEK_REPEAT_START_COUNT + holdRepeats - 1
        for (repeat in 1..lastRepeat) {
            now += 50
            h.onKeyEvent(key(ACTION_DOWN, code, repeat))
        }
        val beforeRelease = seeks.size
        now += 50
        h.onKeyEvent(key(ACTION_UP, code))
        return beforeRelease
    }

    @Test
    fun holdSeeksNowAndThenAndOnceOnRelease() {
        val h = handler(player(600_000L))
        val intermediate = hold(h, KEYCODE_DPAD_RIGHT)
        assertTrue("$intermediate seeks during the hold", intermediate in 1..6)
        assertEquals("one more seek on release", intermediate + 1, seeks.size)
        // 40 repeats of 10 s each from 10:00
        assertEquals(1_000_000L, seeks.last())
        assertEquals(40, targets.size)
        assertEquals(1_000_000L, targets.last())
        targets.zipWithNext { a, b -> assertTrue("$a then $b", b > a) }
        assertEquals(emptyList<Long>(), skippedFrom)
    }

    @Test
    fun holdBackStartsSkipBackSubtitlesOnce() {
        val h = handler(player(600_000L))
        hold(h, KEYCODE_DPAD_LEFT, holdRepeats = 20)
        assertEquals(listOf(600_000L), skippedFrom)
        assertEquals(400_000L, seeks.last())
        targets.zipWithNext { a, b -> assertTrue("$a then $b", b < a) }
    }

    @Test
    fun holdBackStopsAtTheStart() {
        val h = handler(player(30_000L))
        hold(h, KEYCODE_DPAD_LEFT, holdRepeats = 10)
        assertEquals(listOf(20_000L, 10_000L, 0L), targets.take(3))
        assertTrue(targets.drop(2).all { it == 0L })
        assertEquals(0L, seeks.last())
    }

    @Test
    fun holdForwardStopsAtTheEnd() {
        val h = handler(player(durationMs - 25_000L))
        hold(h, KEYCODE_DPAD_RIGHT, holdRepeats = 10)
        assertEquals(listOf(durationMs - 15_000L, durationMs - 5_000L, durationMs), targets.take(3))
        assertTrue(targets.drop(2).all { it == durationMs })
        assertEquals(durationMs, seeks.last())
    }

    @Test
    fun fastForwardHoldTakesTheSamePath() {
        val h = handler(player(600_000L))
        val intermediate = hold(h, KEYCODE_MEDIA_FAST_FORWARD)
        assertTrue("$intermediate seeks during the hold", intermediate in 1..6)
        assertEquals(intermediate + 1, seeks.size)
        assertEquals(1_000_000L, seeks.last())
    }

    @Test
    fun aHoldWhoseReleaseWentElsewhereNeverSeeksLater() {
        val h = handler(player(600_000L))
        // A hold whose release never arrives (focus moved away mid-hold)
        h.onKeyEvent(key(ACTION_DOWN, KEYCODE_DPAD_LEFT, downTime = 1L))
        repeats(h, KEYCODE_DPAD_LEFT, downTime = 1L, holdRepeats = 10)
        val staleTarget = targets.last()
        seeks.clear()
        // Later, only the release of another press reaches the page
        now += 5_000
        h.onKeyEvent(key(ACTION_UP, KEYCODE_DPAD_LEFT, downTime = 2L))
        assertTrue("no seek to the stale target $staleTarget: $seeks", staleTarget !in seeks)
    }

    @Test
    fun anotherPressStartsAFreshHold() {
        val h = handler(player(600_000L))
        h.onKeyEvent(key(ACTION_DOWN, KEYCODE_DPAD_RIGHT, downTime = 1L))
        repeats(h, KEYCODE_DPAD_RIGHT, downTime = 1L, holdRepeats = 10)
        targets.clear()
        // A new press whose first key-down went elsewhere: its hold starts from where playback is
        repeats(h, KEYCODE_DPAD_RIGHT, downTime = 2L, holdRepeats = 1)
        assertEquals(listOf(610_000L), targets)
    }

    @Test
    fun pressAfterAHoldIsASingleSkip() {
        val p = player(600_000L)
        val h = handler(p)
        hold(h, KEYCODE_DPAD_RIGHT, holdRepeats = 5)
        seeks.clear()
        h.onKeyEvent(key(ACTION_DOWN, KEYCODE_DPAD_RIGHT))
        h.onKeyEvent(key(ACTION_UP, KEYCODE_DPAD_RIGHT))
        assertEquals(listOf(610_000L), seeks)
        verify(exactly = 0) { p.seekForward() }
    }
}
