package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.math.roundToInt

/**
 * A page scroll Glassfin drives itself, as Apple's canvases do: focus changes pick a target and
 * the page springs there. Interrupting keeps the velocity (Animatable carries it over), so
 * quick presses blend the way Apple's spring does. There's no scrollable container underneath,
 * so nothing else (bring-into-view requests) can take the animation over.
 */
@Stable
class GlassScrollState(
    initial: Float = 0f,
) {
    val anim = Animatable(initial)
    var viewport by mutableIntStateOf(0)
        internal set
    var content by mutableIntStateOf(0)
        internal set
    private var job: Job? = null

    val value: Float get() = anim.value
    val max: Int get() = (content - viewport).coerceAtLeast(0)

    /** Springs to [target] px (clamped), starting [delayFrames] frames from now. */
    fun scrollTo(
        scope: CoroutineScope,
        target: Float,
        spec: AnimationSpec<Float> = GlassMotion.scroll(),
        delayFrames: Int = 4,
    ) {
        job?.cancel()
        val t = target.coerceIn(0f, max.toFloat())
        job =
            scope.launchAfterFrames(delayFrames) {
                anim.animateTo(t, spec)
            }
    }

    suspend fun snapTo(target: Float) {
        job?.cancel()
        anim.snapTo(target.coerceIn(0f, max.toFloat()))
    }
}

private val GlassScrollSaver =
    androidx.compose.runtime.saveable.Saver<GlassScrollState, Float>(
        save = { it.anim.targetValue },
        restore = { GlassScrollState(it) },
    )

/** A scroll state that survives leaving the page and coming back (read only when saved). */
@Composable
fun rememberGlassScrollState(): GlassScrollState = rememberSaveable(saver = GlassScrollSaver) { GlassScrollState() }

/**
 * A column scrolled by [state]: laid out at its full height and moved by an offset, clipped to
 * the viewport.
 */
@Composable
fun GlassScrollColumn(
    state: GlassScrollState,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clipToBounds()
                .onSizeChanged { state.viewport = it.height },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .onSizeChanged { state.content = it.height }
                    .offset { IntOffset(0, -state.value.roundToInt()) },
            content = content,
        )
    }
}

