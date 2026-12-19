package com.github.damontecres.wholphin.ui.playback

import android.os.SystemClock
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.media3.common.Player
import androidx.media3.common.util.Util
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import com.github.damontecres.wholphin.ui.BACK_TOLERANT
import com.github.damontecres.wholphin.ui.FORWARD_TOLERANT
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekToWith
import kotlin.time.Duration

/** While a skip key is held, the picture follows the hold with a seek at most this often. */
internal const val HOLD_SEEK_INTERVAL_MS = 400L

/**
 * Handles [KeyEvent]s during playback on [PlaybackPage]
 */
class PlaybackKeyHandler(
    private val player: Player,
    private val controlsEnabled: Boolean,
    private val skipWithLeftRight: Boolean,
    private val seekBack: Duration,
    private val seekForward: Duration,
    private val getDurationMs: () -> Long,
    private val controllerViewState: ControllerViewState,
    private val updateSkipIndicator: (Long) -> Unit,
    private val clearSkipIndicator: () -> Unit,
    private val skipBackOnResume: Duration?,
    private val oneClickPause: Boolean,
    private val onInteraction: () -> Unit,
    private val onStop: () -> Unit,
    private val onPlaybackDialogTypeClick: (PlaybackDialogType) -> Unit,
    private val isDpadSeekVisible: () -> Boolean = { false },
    private val onDpadSeek: (Long) -> Unit = { },
    private val dpadSeekMode: DpadSeekMode,
    private val onSeekToNext: () -> Unit,
    private val onPSeekToPrevious: () -> Unit,
    /** Left with the controls hidden skipped back from this position (ms). */
    private val onSkipBack: (Long) -> Unit = {},
    /** While a skip key is held: where the hold will land (ms), reported on every key repeat. */
    private val onHoldSeekTarget: (Long) -> Unit = {},
    /** Milliseconds on a steady clock, for spacing out the seeks during a hold. */
    private val clock: () -> Long = SystemClock::uptimeMillis,
) {
    private var leftHandledByRepeat = false
    private var rightHandledByRepeat = false

    // The hold under way, if any: its direction, its key press (the press's down time, shared by
    // its repeats and its release), where it will land and when it last seeked.
    private var holding = false
    private var holdBack = false
    private var holdDownTime = 0L
    private var holdTargetMs = 0L
    private var lastHoldSeekAt = 0L

    fun onKeyEvent(it: KeyEvent): Boolean {
        if (it.type == KeyEventType.KeyUp) onInteraction.invoke()

        if (!controlsEnabled) {
            return false
        } else if (handleHoldSkip(it)) {
            return true
        } else if (it.type != KeyEventType.KeyUp) {
            return false
        }

        var result = true
        if (isDirectionalDpad(it) || isEnterKey(it) || isControllerMedia(it)) {
            if (!controllerViewState.controlsVisible) {
                if (isEnterKey(it) && isDpadSeekVisible()) {
                    // If d-pad seek bar is visible, hide it
                    clearSkipIndicator.invoke()
                } else if (oneClickPause && isEnterKey(it)) {
                    val wasPlaying = player.isPlaying
                    Util.handlePlayPauseButtonAction(player)
                    if (!wasPlaying) {
                        skipBackOnResume?.let {
                            player.seekBack(it)
                        }
                    } else {
                        // Glassfin: as on Apple TV, pausing brings up the scrubber, with focus on
                        // Play so the next click plays again
                        controllerViewState.showControls()
                    }
                } else {
                    controllerViewState.showControls()
                }
            } else {
                // When controller is visible, its buttons will handle pulsing
            }
        } else if (isMedia(it)) {
            when (it.key) {
                Key.MediaPlay, Key.MediaPause, Key.MediaPlayPause -> {
                    // no-op, MediaSession will handle
                }

                // Fast-forward and rewind are handled with the skip keys (handleHoldSkip)

                Key.MediaNext -> {
                    onSeekToNext.invoke()
                }

                Key.MediaPrevious -> {
                    onPSeekToPrevious.invoke()
                }

                Key.Captions -> {
                    onPlaybackDialogTypeClick.invoke(PlaybackDialogType.CAPTIONS)
                }

                Key.MediaAudioTrack -> {
                    onPlaybackDialogTypeClick.invoke(PlaybackDialogType.AUDIO)
                }

                Key.MediaStop -> {
                    onStop.invoke()
                }

                else -> {
                    result = false
                }
            }
        } else if (isEnterKey(it) && !controllerViewState.controlsVisible) {
            controllerViewState.showControls()
        } else if (isBackKey(it) && controllerViewState.controlsVisible) {
            // TODO change this to a BackHandler?
            controllerViewState.hideControls()
        } else {
            controllerViewState.pulseControls()
            result = false
        }
        return result
    }

    /**
     * Left/Right with the controls hidden, and fast-forward/rewind at any time. A press skips once
     * when it's let go. A hold moves a target on every key repeat, faster the longer it's held,
     * seeks to it at most every [HOLD_SEEK_INTERVAL_MS] so the picture follows, and seeks there
     * once more when the key is let go.
     */
    private fun handleHoldSkip(event: KeyEvent): Boolean {
        val media = isMediaSkipBack(event) || isMediaSkipForward(event)
        if (!media && !isSkipBack(event) && !isSkipForward(event)) return false
        val isBack = isSkipBack(event) || isMediaSkipBack(event)

        // A hold under way always ends with its seek, even if the controls came up meanwhile. A
        // release from another press means the hold's own release went elsewhere (focus moved
        // away mid-hold), so that hold is over and its target is stale.
        if (holding && event.type == KeyEventType.KeyUp && isBack == holdBack) {
            if (event.nativeKeyEvent.downTime == holdDownTime) {
                finishHold()
                setHandledByRepeat(isBack = isBack, handled = false)
                return true
            }
            holding = false
        }
        if (!media && (controllerViewState.controlsVisible || !skipWithLeftRight)) return false

        return when (event.type) {
            KeyEventType.KeyDown -> {
                val repeatCount = event.nativeKeyEvent.repeatCount
                if (repeatCount == 0) {
                    holding = false
                    setHandledByRepeat(isBack = isBack, handled = false)
                } else if (repeatCount < HOLD_TO_SEEK_REPEAT_START_COUNT) {
                    setHandledByRepeat(isBack = isBack, handled = false)
                } else {
                    val multiplier =
                        calculateSeekAccelerationMultiplier(
                            repeatCount = repeatCount - HOLD_TO_SEEK_REPEAT_START_COUNT,
                            durationMs = normalizedDurationMs(),
                        )
                    setHandledByRepeat(isBack = isBack, handled = true)
                    if (GlassDebug.skip("holdseek")) {
                        // The old way, kept for comparison on the TV (GLASS_DEBUG off "holdseek"):
                        // a full exact seek on every repeat
                        skip(isBack = isBack, media = media, multiplier = multiplier, exact = true)
                    } else if (!media && dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY) {
                        // The trickplay bar gathers its own target and seeks once it settles
                        skip(isBack = isBack, media = false, multiplier = multiplier)
                    } else {
                        holdStep(
                            isBack = isBack,
                            media = media,
                            multiplier = multiplier,
                            downTime = event.nativeKeyEvent.downTime,
                        )
                    }
                }
                true
            }

            KeyEventType.KeyUp -> {
                if (!handledByRepeat(isBack = isBack)) {
                    skip(isBack = isBack, media = media, multiplier = 1)
                }
                setHandledByRepeat(isBack = isBack, handled = false)
                true
            }

            else -> {
                false
            }
        }
    }

    /**
     * One skip: a press, or one repeat of a hold in the trickplay mode (or with the "holdseek" debug
     * switch off). Left lands on a keyframe just before its target and Right on one near it, so the
     * picture moves at once.
     */
    private fun skip(
        isBack: Boolean,
        media: Boolean,
        multiplier: Int,
        exact: Boolean = false,
    ) {
        val from = player.currentPosition
        val deltaMs = (if (isBack) -(seekBack * multiplier) else seekForward * multiplier).inWholeMilliseconds
        if (!media && dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY) {
            onDpadSeek.invoke(deltaMs)
        } else {
            val target = clampToMedia(from + deltaMs)
            if (exact) player.seekTo(target) else player.seekToWith(seekParams(isBack), target)
            updateSkipIndicator(deltaMs)
        }
        // Glassfin: every Left with the controls hidden comes through here or starts a hold
        // (holdStep), so this is where the skip-back subtitles start
        if (isBack && !media) onSkipBack(from)
    }

    /**
     * One key repeat of a hold: moves the target, and seeks to it if the last seek was long enough
     * ago. A repeat from a different press (its first key-down went elsewhere) starts a new hold.
     */
    private fun holdStep(
        isBack: Boolean,
        media: Boolean,
        multiplier: Int,
        downTime: Long,
    ) {
        val now = clock()
        if (!holding || holdBack != isBack || holdDownTime != downTime) {
            holding = true
            holdBack = isBack
            holdDownTime = downTime
            holdTargetMs = player.currentPosition
            lastHoldSeekAt = now - HOLD_SEEK_INTERVAL_MS
            if (isBack && !media) onSkipBack(holdTargetMs)
        }
        val stepMs = (if (isBack) -seekBack else seekForward).inWholeMilliseconds * multiplier
        val target = clampToMedia(holdTargetMs + stepMs)
        val moved = target - holdTargetMs
        holdTargetMs = target
        if (moved != 0L) updateSkipIndicator(moved)
        onHoldSeekTarget(target)
        if (now - lastHoldSeekAt >= HOLD_SEEK_INTERVAL_MS) {
            lastHoldSeekAt = now
            player.seekToWith(seekParams(isBack), target)
        }
    }

    private fun finishHold() {
        holding = false
        player.seekToWith(seekParams(holdBack), holdTargetMs)
    }

    private fun seekParams(isBack: Boolean) = if (isBack) BACK_TOLERANT else FORWARD_TOLERANT

    /** Keeps a seek target inside the media (only above zero while the length is unknown). */
    private fun clampToMedia(positionMs: Long): Long {
        val durationMs = normalizedDurationMs()
        return if (durationMs > 0L) positionMs.coerceIn(0L, durationMs) else positionMs.coerceAtLeast(0L)
    }

    private fun isMediaSkipBack(event: KeyEvent) = event.key == Key.MediaRewind || event.key == Key.MediaSkipBackward

    private fun isMediaSkipForward(event: KeyEvent) = event.key == Key.MediaFastForward || event.key == Key.MediaSkipForward

    private fun setHandledByRepeat(
        isBack: Boolean,
        handled: Boolean,
    ) {
        if (isBack) {
            leftHandledByRepeat = handled
        } else {
            rightHandledByRepeat = handled
        }
    }

    private fun handledByRepeat(isBack: Boolean): Boolean =
        if (isBack) {
            leftHandledByRepeat
        } else {
            rightHandledByRepeat
        }

    private fun normalizedDurationMs(): Long = getDurationMs().coerceAtLeast(0L)
}
