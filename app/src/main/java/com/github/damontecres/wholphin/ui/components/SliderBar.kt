package com.github.damontecres.wholphin.ui.components

import android.view.KeyEvent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.handleDPadKeyEvents
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A TV capable control for choosing a value
 *
 * The knob moves at once on each press. [onChange] gets the new value straight away, or, with a
 * [commitDelayMs], once the presses have paused that long or the slider loses focus, so holding a
 * direction saves once rather than at every step. [onLiveChange] follows the knob as it moves.
 */
@Composable
fun SliderBar(
    value: Long,
    min: Long,
    max: Long,
    onChange: (Long) -> Unit,
    enableWrapAround: Boolean,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    interval: Int = 1,
    colors: SliderColors = SliderColors.default(),
    commitDelayMs: Long = 0,
    onLiveChange: (Long) -> Unit = {},
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val animatedIndicatorHeight by animateDpAsState(
        targetValue = 6.dp.times((if (isFocused) 2f else 1f)),
    )
    // The knob's own value. While focused it only changes with presses, so a save landing late
    // can't pull the knob back to an older value mid-adjustment.
    var currentValue by remember { mutableLongStateOf(value) }
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnLiveChange by rememberUpdatedState(onLiveChange)
    val scope = rememberCoroutineScope()
    val commit = remember(commitDelayMs) { SliderCommit(scope, commitDelayMs) { currentOnChange(it) } }
    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            // Losing focus hands on any waiting value. Until [value] comes back with what was
            // last handed on, the knob stays where it is rather than flicking back.
            val sent = commit.flush()
            if (sent == null || sent == value) {
                currentValue = value
                currentOnLiveChange(value)
            }
        }
    }
    // A slider removed while focused (the page closing) still hands on its last value
    DisposableEffect(commit) { onDispose { commit.flush() } }
    val percent = (currentValue - min).toFloat() / (max - min)

    fun moveTo(newValue: Long) {
        currentValue = newValue
        currentOnLiveChange(newValue)
        commit.step(newValue)
    }

    val handleSeekEventModifier =
        Modifier.handleDPadKeyEvents(
            triggerOnAction = KeyEvent.ACTION_DOWN,
            onCenter = {
                commit.now(currentValue)
            },
            onLeft = {
                if (enableWrapAround && currentValue <= min) {
                    moveTo(max)
                } else {
                    moveTo((currentValue - interval).coerceAtLeast(min))
                }
            },
            onRight = {
                if (enableWrapAround && currentValue >= max) {
                    moveTo(min)
                } else {
                    moveTo((currentValue + interval).coerceAtMost(max))
                }
            },
        )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(animatedIndicatorHeight)
                    .padding(horizontal = 4.dp)
                    .then(handleSeekEventModifier)
                    .focusable(interactionSource = interactionSource),
            onDraw = {
                val yOffset = size.height.div(2)
                drawLine(
                    color = if (isFocused) colors.inactiveFocused else colors.inactiveUnfocused,
                    start = Offset(x = 0f, y = yOffset),
                    end = Offset(x = size.width, y = yOffset),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = if (isFocused) colors.activeFocused else colors.activeUnfocused,
                    start = Offset(x = 0f, y = yOffset),
                    end =
                        Offset(
//                        x = size.width.times(if (isSelected) seekProgress else progress),
                            x = size.width.times(percent),
                            y = yOffset,
                        ),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = Color.White,
                    radius = size.height + 2,
                    center = Offset(x = size.width.times(percent), y = yOffset),
                )
            },
        )
    }
}

/**
 * Hands a slider's values on to [onCommit]: at once when [delayMs] is 0, otherwise after [delayMs]
 * without another [step], or straight away on [now] or [flush].
 */
internal class SliderCommit(
    private val scope: CoroutineScope,
    private val delayMs: Long,
    private val onCommit: (Long) -> Unit,
) {
    private var waiting: Long? = null
    private var timer: Job? = null
    private var sent: Long? = null

    /** A new value from a press. */
    fun step(value: Long) {
        if (delayMs <= 0) {
            send(value)
            return
        }
        waiting = value
        timer?.cancel()
        timer =
            scope.launch {
                delay(delayMs)
                timer = null
                sendWaiting()
            }
    }

    /** Hands [value] on now, replacing any value still waiting. */
    fun now(value: Long) {
        timer?.cancel()
        timer = null
        waiting = null
        send(value)
    }

    /**
     * Hands on any waiting value now. Returns the last value handed on since the previous
     * flush, or null if there was none.
     */
    fun flush(): Long? {
        timer?.cancel()
        timer = null
        sendWaiting()
        return sent.also { sent = null }
    }

    private fun sendWaiting() {
        val value = waiting ?: return
        waiting = null
        send(value)
    }

    private fun send(value: Long) {
        sent = value
        onCommit(value)
    }
}

data class SliderColors(
    val activeFocused: Color,
    val activeUnfocused: Color,
    val inactiveFocused: Color,
    val inactiveUnfocused: Color,
) {
    companion object {
        @Composable
        fun default() =
            SliderColors(
                activeFocused = sliderActiveColor(true),
                activeUnfocused = sliderActiveColor(false),
                inactiveFocused = sliderInactiveColor(true),
                inactiveUnfocused = sliderInactiveColor(false),
            )
    }
}

/**
 * Determines the active color for the slider. This is the "filled" left side of the slider
 */
@Composable
fun sliderActiveColor(focused: Boolean): Color {
    val theme = LocalTheme.current
    return when (theme) {
        AppThemeColors.UNRECOGNIZED,
        AppThemeColors.PURPLE,
        AppThemeColors.BLUE,
        AppThemeColors.GREEN,
        AppThemeColors.ORANGE,
        AppThemeColors.RED,
        AppThemeColors.BROWN,
        -> {
            MaterialTheme.colorScheme.border
        }

        AppThemeColors.BOLD_BLUE -> {
            if (focused) {
                MaterialTheme.colorScheme.border
            } else {
                MaterialTheme.colorScheme.border
            }
        }

        AppThemeColors.OLED_BLACK -> {
            if (focused) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.border
            }
        }
    }
}

/**
 * Determines the inactive color for the slider. This is background of "unfilled" right side of the slider.
 */
@Composable
fun sliderInactiveColor(focused: Boolean): Color {
    val theme = LocalTheme.current
    return when (theme) {
        AppThemeColors.UNRECOGNIZED,
        AppThemeColors.PURPLE,
        -> {
            MaterialTheme.colorScheme.border
                .copy(alpha = .25f)
                .compositeOver(MaterialTheme.colorScheme.surfaceVariant)
                .copy(alpha = .66f)
        }

        AppThemeColors.BLUE,
        AppThemeColors.GREEN,
        AppThemeColors.ORANGE,
        AppThemeColors.BOLD_BLUE,
        AppThemeColors.RED,
        AppThemeColors.BROWN,
        -> {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .66f)
        }

        AppThemeColors.OLED_BLACK -> {
            if (focused) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.primaryContainer
            }
        }
    }
}
