package com.github.damontecres.wholphin.ui.playback

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.ui.formatMaxBitrate
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration

/**
 * The player's menus share one window for the whole menu session: moving between menus never
 * leaves a frame without one, and a choice that ends the session closes the window only after
 * the menu has shrunk away.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-xhdpi")
class PlaybackDialogWindowTest {
    @get:Rule
    val compose = createComposeRule()

    private val settings =
        PlaybackSettings(
            showDebugInfo = false,
            audioIndex = null,
            audioStreams = emptyList(),
            subtitleIndex = null,
            subtitleStreams = emptyList(),
            playbackSpeed = 1f,
            contentScale = ContentScale.Fit,
            subtitleDelay = Duration.ZERO,
            hasSubtitleDownloadPermission = false,
            playbackSpeedEnabled = true,
            maxBitrate = AppPreference.bitrateValues.first(),
        )

    private var type by mutableStateOf<PlaybackDialogType?>(null)
    private val actions = mutableListOf<PlaybackAction>()

    private fun show(start: PlaybackDialogType) {
        type = start
        compose.setContent {
            type?.let { t ->
                PlaybackDialog(
                    enableSubtitleDelay = false,
                    enableVideoScale = true,
                    type = t,
                    settings = settings,
                    // As the player page does: a submenu's Back shows its menu again.
                    onDismissRequest = {
                        type =
                            when (t) {
                                PlaybackDialogType.PLAYBACK_SPEED, PlaybackDialogType.VIDEO_SCALE -> PlaybackDialogType.SETTINGS
                                PlaybackDialogType.AUDIO_SYNC -> PlaybackDialogType.AUDIO
                                else -> null
                            }
                    },
                    onControllerInteraction = {},
                    onClickPlaybackDialogType = { type = it },
                    onPlaybackActionClick = { actions += it },
                    onChangeSubtitleDelay = {},
                )
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun windowId() = compose.onNode(isDialog()).fetchSemanticsNode().id

    /** Steps [frames] frames, checking there's exactly the one menu window at each. */
    private fun stepWithOneWindow(
        window: Int,
        frames: Int = 30,
    ) {
        repeat(frames) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(isDialog()).assertCountEquals(1)
            assertEquals("the menu window was replaced", window, windowId())
        }
    }

    @Test
    fun settingsToSpeedAndBackKeepsOneWindow() {
        show(PlaybackDialogType.SETTINGS)
        val window = windowId()
        compose.onNodeWithContentDescription("Playback Speed, 1×").assertExists()

        compose.runOnUiThread { type = PlaybackDialogType.PLAYBACK_SPEED }
        stepWithOneWindow(window)
        compose.onNodeWithContentDescription("1.5×").assertExists()
        compose.onAllNodesWithContentDescription("Playback Speed, 1×").assertCountEquals(0)

        compose.runOnUiThread { type = PlaybackDialogType.SETTINGS }
        stepWithOneWindow(window)
        compose.onNodeWithContentDescription("Playback Speed, 1×").assertExists()
        compose.onAllNodesWithContentDescription("1.5×").assertCountEquals(0)
    }

    @Test
    fun choosingASpeedReturnsToSettingsInTheSameWindow() {
        show(PlaybackDialogType.PLAYBACK_SPEED)
        val window = windowId()
        compose.onNodeWithContentDescription("1.5×").requestFocus().performKeyInput { pressKey(Key.DirectionCenter) }
        stepWithOneWindow(window)
        assertEquals(listOf<PlaybackAction>(PlaybackAction.PlaybackSpeed(1.5f)), actions)
        assertEquals(PlaybackDialogType.SETTINGS, type)
    }

    @Test
    fun choosingABitrateActsAtOnceThenClosesAfterTheMenuShrinks() {
        show(PlaybackDialogType.BITRATE)
        val window = windowId()
        val choice = AppPreference.bitrateValues[1]
        compose
            .onNodeWithContentDescription(formatMaxBitrate(choice))
            .requestFocus()
            .performKeyInput { pressKey(Key.DirectionCenter) }
        var waited = 0
        while (actions.isEmpty() && waited < 60) {
            compose.mainClock.advanceTimeByFrame()
            waited++
        }
        assertEquals(listOf<PlaybackAction>(PlaybackAction.ChangeBitrate(choice)), actions)
        // The window stays while the menu shrinks away...
        assertEquals(PlaybackDialogType.BITRATE, type)
        stepWithOneWindow(window, frames = (GlassMotion.MENU_OUT_MS / 2) / 16)
        assertEquals(PlaybackDialogType.BITRATE, type)
        // ...then goes.
        compose.mainClock.advanceTimeBy(GlassMotion.MENU_OUT_MS.toLong())
        compose.mainClock.advanceTimeByFrame()
        assertTrue(type == null)
        compose.onAllNodes(isDialog()).assertCountEquals(0)
    }
}
