package com.github.damontecres.wholphin.ui.playback

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.github.damontecres.wholphin.ui.glass.GlassPaint
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.GlassWeight
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.bakedShade
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.playback.overlay.SeekTimecodes
import com.github.damontecres.wholphin.ui.playback.overlay.StaticSeekBarImpl
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** How long the mini transport stays after the last skip, and its fades. */
private const val MINI_HOLD_MS = 1_500L
private const val MINI_FADE_IN_MS = 150
private const val MINI_FADE_OUT_MS = 250

/** The disc's size and the player's margins (80 px at the sides, 54 px at the bottom), in Apple px. */
private const val DISC = 70
private const val MINI_SIDE = 80
private const val MINI_BOTTOM = 54

/** The arrow loop's radius inside the disc, in Apple px. */
private const val LOOP_RADIUS = 19f

/** The shade under the bar and its times reaches this far up from the bottom edge. */
private const val MINI_SHADE_HEIGHT = 300

/**
 * Glassfin: what a Left/Right skip shows while the controls are hidden, in the manner of tvOS's
 * player. The scrub bar and its times run along the bottom inside the player's margins, and a small
 * glass disc rides above the playhead with the jump arrow and the seconds skipped so far. Repeated
 * presses and holds add up in the disc while the playhead moves to where the skip lands.
 *
 * It fades in at once, stays [MINI_HOLD_MS] after the last skip, then fades out and calls
 * [onFinish]. The whole thing fades as one layer that modulates each draw, so no off-screen pass.
 * [showBar] false (the "None" seek bar setting) shows only the disc, centred.
 *
 * [skipMs] (negative going back) and [positionMs] are read here, so a hold moving them on every key
 * repeat redraws only this, not the page.
 */
@Composable
fun GlassMiniTransport(
    skipMs: () -> Long,
    positionMs: () -> Long,
    durationMs: Long,
    showBar: Boolean,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val skip = skipMs()
    val position = positionMs()
    val fraction = if (durationMs > 0L) (position.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val alpha = remember { Animatable(0f) }
    val finish by rememberUpdatedState(onFinish)
    LaunchedEffect(skip, position) {
        alpha.animateTo(1f, tween(MINI_FADE_IN_MS, easing = LinearEasing))
        delay(MINI_HOLD_MS)
        alpha.animateTo(0f, tween(MINI_FADE_OUT_MS, easing = LinearEasing))
        finish()
    }
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (showBar) Modifier.height(MINI_SHADE_HEIGHT.ap) else Modifier)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    this.alpha = alpha.value
                },
    ) {
        if (showBar) {
            // Keeps the bar and its times readable over a bright picture; baked once, so it costs
            // a stretched bitmap rather than a live gradient
            Spacer(
                Modifier
                    .matchParentSize()
                    .bakedShade("mini-transport") {
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.45f to Color.Black.copy(alpha = 0.18f),
                                1f to Color.Black.copy(alpha = 0.5f),
                            ),
                        )
                    },
            )
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = MINI_SIDE.ap, end = MINI_SIDE.ap, bottom = MINI_BOTTOM.ap),
        ) {
            SkipDisc(
                skipMs = skip,
                fraction = if (showBar) fraction else 0.5f,
            )
            if (showBar) {
                StaticSeekBarImpl(
                    progress = fraction,
                    durationMs = durationMs,
                    bufferedProgress = 0f,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.ap),
                )
                SeekTimecodes(
                    positionMs = position,
                    durationMs = durationMs,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.ap),
                )
            }
        }
    }
}

/**
 * The 70 px disc: smoked glass (a dark base under the glass body and rim, so it reads over any
 * picture) carrying tvOS's open arrow loop, turning back or forward, around the seconds skipped.
 * It sits over [fraction] of the row's width, kept inside the row.
 */
@Composable
private fun SkipDisc(
    skipMs: Long,
    fraction: Float,
) {
    val measurer = rememberTextMeasurer()
    val forward = skipMs > 0
    val label = remember(skipMs) { skipLabel(abs(skipMs) / 1000) }
    Spacer(
        Modifier
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val w = if (constraints.hasBoundedWidth) constraints.maxWidth else p.width
                val x = (fraction * w - p.width / 2f).roundToInt().coerceIn(0, (w - p.width).coerceAtLeast(0))
                layout(w, p.height) { p.place(x, 0) }
            }.size(DISC.ap)
            .drawWithCache {
                // The disc and its arrow, made again only when the direction changes
                val u = density / 2f
                val radius = size.minDimension / 2f
                val glass = GlassPaint(size, radius, GlassWeight.Control, 1.5f * u)
                val r = LOOP_RADIUS * u
                val cx = size.width / 2f
                val cy = size.height / 2f + 1f * u
                val head =
                    Path().apply {
                        moveTo(cx - 7f * u, cy - r)
                        lineTo(cx + 1.5f * u, cy - r - 6f * u)
                        lineTo(cx + 1.5f * u, cy - r + 6f * u)
                        close()
                    }
                val loop = Stroke(width = 3f * u, cap = StrokeCap.Round)
                onDrawBehind {
                    drawCircle(Color.Black.copy(alpha = 0.4f), radius)
                    glass.draw(this)
                    scale(if (forward) -1f else 1f, 1f, pivot = Offset(cx, cy)) {
                        drawArc(
                            color = Color.White,
                            startAngle = -90f,
                            sweepAngle = 290f,
                            useCenter = false,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(2 * r, 2 * r),
                            style = loop,
                        )
                        drawPath(head, Color.White)
                    }
                }
            }.drawWithCache {
                // The seconds, in tabular figures so the number holds still as it counts up, made
                // smaller to fit inside the loop when it runs long
                val u = density / 2f
                val base = GlassType.Caption2.bold.copy(fontSize = 16.asp, letterSpacing = 0.sp, fontFeatureSettings = "tnum")
                val room = 2f * LOOP_RADIUS * u - 9f * u
                var text = measurer.measure(label, base)
                if (text.size.width > room) {
                    val shrink = (room / text.size.width).coerceAtLeast(0.7f)
                    text = measurer.measure(label, base.copy(fontSize = base.fontSize * shrink))
                }
                val topLeft = Offset((size.width - text.size.width) / 2f, (size.height - text.size.height) / 2f + 1.5f * u)
                onDrawBehind { drawText(text, color = Color.White, topLeft = topLeft) }
            },
    )
}

/** The seconds skipped as the disc shows them: whole seconds, or minutes once past 999 s. */
internal fun skipLabel(seconds: Long): String = if (seconds < 1000) seconds.toString() else "${seconds / 60}m"
