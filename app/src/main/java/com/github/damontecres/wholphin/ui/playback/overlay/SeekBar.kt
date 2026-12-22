package com.github.damontecres.wholphin.ui.playback.overlay

/*
 * Modified from https://github.com/android/tv-samples
 *
 * Copyright 2023 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import com.github.damontecres.wholphin.ui.glass.ap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.calculateSeekAccelerationMultiplier
import com.github.damontecres.wholphin.ui.playback.isDpadLeft
import com.github.damontecres.wholphin.ui.playback.isDpadRight
import com.github.damontecres.wholphin.ui.playback.isEnterKey
import timber.log.Timber
import kotlin.time.Duration

/**
 * This is a seek bar which seeks by a percentage of the duration instead of a fixed amount of time
 *
 * For example, if [intervals] is 10, then each seek will be 10% of total media duration
 */
@Composable
fun SteppedSeekBarImpl(
    progress: Float,
    durationMs: Long,
    bufferedProgress: Float,
    onSeek: (Long) -> Unit,
    controllerViewState: ControllerViewState,
    modifier: Modifier = Modifier,
    intervals: Int = 10,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    var hasSeeked by remember { mutableStateOf(false) }
    var seekProgress by remember { mutableFloatStateOf(progress) }
    val progressToUse = if (isFocused && hasSeeked) seekProgress else progress
    LaunchedEffect(isFocused) {
        if (!isFocused) hasSeeked = false
    }

    val offset = 1f / intervals

    val seek = { percent: Float ->
        onSeek((percent * durationMs).toLong())
    }

    SeekBarDisplay(
        enabled = enabled,
        progress = progressToUse,
        bufferedProgress = bufferedProgress,
        durationMs = durationMs,
        onLeft = { multiplier ->
            controllerViewState.pulseControls()
            seekProgress = (progressToUse - offset * multiplier).coerceAtLeast(0f)
            hasSeeked = true
            seek(seekProgress)
        },
        onRight = { multiplier ->
            controllerViewState.pulseControls()
            seekProgress = (progressToUse + offset * multiplier).coerceAtMost(1f)
            hasSeeked = true
            seek(seekProgress)
        },
        interactionSource = interactionSource,
        modifier = modifier,
    )
}

/**
 * A read-only seek bar for showing progress without taking focus or handling D-Pad input.
 *
 * This is used by overlays where seeking is handled elsewhere and the bar is only a visual indicator.
 */
@Composable
fun StaticSeekBarImpl(
    progress: Float,
    durationMs: Long,
    bufferedProgress: Float,
    modifier: Modifier = Modifier,
) {
    SeekBarDisplay(
        enabled = false,
        progress = progress,
        bufferedProgress = bufferedProgress,
        durationMs = durationMs,
        onLeft = {},
        onRight = {},
        interactionSource = remember { MutableInteractionSource() },
        modifier = modifier,
    )
}

/**
 * How the scrub bar reaches the rest of the player. [commit] applies a waiting scrub at once
 * (resuming playback when asked), [isSeekPending] says a scrub is still waiting to be applied,
 * and [onHead] gets the position the bar shows (the scrub head, else playback) while focused.
 */
@Stable
class ScrubHooks(
    val commit: (resume: Boolean) -> Unit = {},
    val isSeekPending: () -> Boolean = { false },
    val onHead: (Long) -> Unit = {},
) {
    companion object {
        val None = ScrubHooks()
    }
}

/**
 * A seek (or scrubber) bar which seeks forward or back a fixed amount of time per move. It holds
 * no scrub state of its own: [progress] is where the knob is drawn and [headMs] gives the position
 * the next move starts from.
 */
@Composable
fun IntervalSeekBarImpl(
    progress: Float,
    durationMs: Long,
    bufferedProgress: Float,
    onSeek: (Long) -> Unit,
    controllerViewState: ControllerViewState,
    seekBack: Duration,
    seekForward: Duration,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
    headMs: () -> Long = { (progress.toDouble() * durationMs).toLong() },
    /** Playback's own position, marked on the track while scrubbing elsewhere; none when below 0. */
    liveProgress: Float = -1f,
    /** A click on the bar; null leaves Select to the rest of the screen. */
    onSelect: (() -> Unit)? = null,
) {
    SeekBarDisplay(
        enabled = enabled,
        progress = progress,
        bufferedProgress = bufferedProgress,
        durationMs = durationMs,
        liveProgress = liveProgress,
        onLeft = { multiplier ->
            controllerViewState.pulseControls()
            onSeek((headMs() - seekBack.inWholeMilliseconds * multiplier).coerceAtLeast(0L))
        },
        onRight = { multiplier ->
            controllerViewState.pulseControls()
            onSeek((headMs() + seekForward.inWholeMilliseconds * multiplier).coerceAtMost(durationMs))
        },
        onSelect =
            onSelect?.let {
                {
                    controllerViewState.pulseControls()
                    it()
                }
            },
        interactionSource = interactionSource,
        modifier = modifier,
    )
}

/**
 * Actually renders the seek bar. It has callbacks for when the user moves to the left or right
 *
 * @see IntervalSeekBarImpl
 * @see SteppedSeekBarImpl
 */
@Composable
private fun SeekBarDisplay(
    progress: Float,
    bufferedProgress: Float,
    durationMs: Long,
    onLeft: (Int) -> Unit,
    onRight: (Int) -> Unit,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    liveProgress: Float = -1f,
    onSelect: (() -> Unit)? = null,
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    // Glassfin: tvOS's 14 px capsule track, a touch thicker with a playhead when focused. The box
    // keeps one height so the times under it never move.
    val thickness by animateFloatAsState(if (isFocused) 1f else 0f, tween(200), label = "bar")

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(20.ap)
                    .onPreviewKeyEvent { event ->
                        if (isEnterKey(event)) {
                            if (onSelect == null) return@onPreviewKeyEvent false
                            // A click acts on release, like the player's buttons
                            if (event.type == KeyEventType.KeyUp) onSelect()
                            return@onPreviewKeyEvent true
                        }
                        val left = isDpadLeft(event)
                        if (!left && !isDpadRight(event)) {
                            Timber.v("Ignoring %s", event)
                            return@onPreviewKeyEvent false
                        }
                        when (event.type) {
                            // Each press moves at once, and holding repeats it faster
                            KeyEventType.KeyDown -> {
                                val multiplier =
                                    calculateSeekAccelerationMultiplier(
                                        repeatCount = event.nativeKeyEvent.repeatCount,
                                        durationMs = durationMs,
                                    )
                                if (left) onLeft(multiplier) else onRight(multiplier)
                            }

                            // Already handled on the way down
                            KeyEventType.KeyUp -> {}

                            else -> {
                                return@onPreviewKeyEvent false
                            }
                        }
                        true
                    }.focusable(enabled = enabled, interactionSource = interactionSource),
            onDraw = {
                val h = (14 + 6 * thickness).ap.toPx()
                val top = (size.height - h) / 2
                val r = CornerRadius(h / 2)
                val w = size.width
                drawRoundRect(Color.White.copy(alpha = 0.38f), Offset(0f, top), Size(w, h), r)
                if (bufferedProgress > 0f) {
                    val bw = (w * bufferedProgress.coerceIn(0f, 1f)).coerceAtLeast(h)
                    drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(0f, top), Size(bw, h), r)
                }
                val px = w * progress.coerceIn(0f, 1f)
                drawRoundRect(Color.White.copy(alpha = 0.92f), Offset(0f, top), Size(px.coerceAtLeast(h), h), r)
                if (liveProgress >= 0f) {
                    // While scrubbing, a fine tick stays where playback is, standing proud of the
                    // track so it shows on the fill as well as on the empty part
                    val tw = 2.ap.toPx()
                    val over = 6.ap.toPx()
                    val tx = (w * liveProgress.coerceIn(0f, 1f) - tw / 2).coerceIn(0f, w - tw)
                    drawRect(Color.Black.copy(alpha = 0.3f), Offset(tx - tw / 2, top - over), Size(tw * 2, h + 2 * over))
                    drawRect(Color.White, Offset(tx, top - over), Size(tw, h + 2 * over))
                }
                if (thickness > 0f) {
                    val knob = 13.ap.toPx() * thickness
                    val cx = px.coerceIn(knob, w - knob)
                    drawCircle(Color.Black.copy(alpha = 0.25f * thickness), knob + 2.ap.toPx(), Offset(cx, size.height / 2 + 2.ap.toPx()))
                    drawCircle(Color.White, knob, Offset(cx, size.height / 2))
                }
            },
        )
    }
}
