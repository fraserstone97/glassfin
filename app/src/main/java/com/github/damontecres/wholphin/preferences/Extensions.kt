package com.github.damontecres.wholphin.preferences

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.playback.isDown
import com.github.damontecres.wholphin.ui.playback.isUp
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

val PlaybackPreferences.skipBackOnResume: Duration?
    get() =
        if (skipBackOnResumeSeconds > 0) {
            skipBackOnResumeSeconds.milliseconds
        } else {
            null
        }

/**
 * Glassfin: the ends of a settings list are walls, as on tvOS. Up on the first row and Down on
 * the last keep focus where it is and lean the row towards the wall and back (Glass Home's bump),
 * rather than Wholphin's wrap to the other end. [state], [firstFocusRequester] and
 * [lastFocusRequester] stay for the callers' focus handling.
 */
@Composable
fun Modifier.lazyListWrapScrolling(
    state: LazyListState,
    focused: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    firstFocusRequester: FocusRequester,
    lastFocusRequester: FocusRequester,
): Modifier {
    if (!isFirst && !isLast) return this
    val scope = rememberCoroutineScope()
    val lean = remember { Animatable(0f) }
    val density = LocalDensity.current
    fun bump(direction: Float) {
        scope.launch {
            val to = direction * with(density) { WALL_LEAN.ap.toPx() }
            lean.animateTo(to, tween(90, easing = GlassMotion.EaseInOut))
            lean.animateTo(0f, tween(280, easing = GlassMotion.EaseOut))
        }
    }
    return this
        .ifElse(isFirst, Modifier.focusRequester(firstFocusRequester))
        .ifElse(isLast, Modifier.focusRequester(lastFocusRequester))
        .graphicsLayer { translationY = lean.value }
        .onKeyEvent {
            if (!focused || it.type != KeyEventType.KeyDown) return@onKeyEvent false
            when {
                isFirst && isUp(it) -> {
                    bump(-1f)
                    true
                }

                isLast && isDown(it) -> {
                    bump(1f)
                    true
                }

                else -> {
                    false
                }
            }
        }
}

/** How far a row leans into the end of its list, in Apple px. */
private const val WALL_LEAN = 8f
