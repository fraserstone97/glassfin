package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.tv.material3.Text
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Marquee timings from the TV app (research R11): wait, edge-fade time, speed and gap. */
private const val MARQUEE_WAIT_MS = 2700L
private const val MARQUEE_EDGE_MS = 300
private const val MARQUEE_SPEED_AP = 30f // Apple px a second
private const val MARQUEE_GAP_AP = 150f
private const val FADE_MAX_AP = 100f

/**
 * One line of text the way the TV app shows titles that don't fit: no "…"; at rest the end fades
 * out (over at most 100 px, or two line heights), and while [scrolling] it waits 2.7 s, fades in
 * an edge at the start too and scrolls the title round at 30 px a second with a 150 px gap, waiting
 * 2.7 s again after each full turn. Text that fits is drawn as a plain line, aligned by [textAlign].
 *
 * The resting fade is drawn with a gradient on the text itself, which needs no layer of its own;
 * only a title that is actually scrolling is drawn through an offscreen layer and masked. Sizes
 * are worked out as the text is measured and only read when drawing, so a title never has to be
 * built twice. GlassDebug "captionbrush" switches the gradient off: every title that doesn't fit
 * then gets its own offscreen layer for its resting fade, as before.
 */
@Composable
fun GlassFadingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
    scrolling: Boolean = false,
) {
    val px = glassPx()
    val m = remember { MarqueeMetrics() }
    val offset = remember { Animatable(0f) }
    val lead = remember { Animatable(0f) }
    val gap = MARQUEE_GAP_AP * px

    // Only the focused title runs this, and it starts nothing until it is time to scroll.
    if (scrolling) {
        LaunchedEffect(text) {
            try {
                while (true) {
                    delay(MARQUEE_WAIT_MS)
                    if (!m.over.value) continue
                    val distance = m.textW + gap
                    val ms = (distance / (MARQUEE_SPEED_AP * px) * 1000f).roundToInt()
                    m.moving.value = true
                    launch { lead.animateTo(1f, tween(MARQUEE_EDGE_MS, easing = LinearEasing)) }
                    offset.animateTo(distance, tween(ms, easing = LinearEasing))
                    // The copy behind has come round to where the title started: rest there.
                    offset.snapTo(0f)
                    lead.animateTo(0f, tween(MARQUEE_EDGE_MS, easing = LinearEasing))
                    m.moving.value = false
                }
            } finally {
                // Focus left (or the title changed): back to the start at once, without the layer.
                m.moving.value = false
                withContext(NonCancellable) {
                    offset.snapTo(0f)
                    lead.snapTo(0f)
                }
            }
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val masked = m.over.value && (m.moving.value || GlassDebug.skip("captionbrush"))
                    clip = masked
                    compositingStrategy = if (masked) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }.drawWithContent {
                    drawContent()
                    if (!m.over.value || !(m.moving.value || GlassDebug.skip("captionbrush"))) return@drawWithContent
                    // Masked in the offscreen layer: the end always fades out, and while the title
                    // scrolls the start fades too.
                    val fade = min(FADE_MAX_AP * px, 2f * m.textH)
                    drawRect(
                        brush =
                            Brush.horizontalGradient(
                                listOf(Color.Black, Color.Transparent),
                                startX = size.width - fade,
                                endX = size.width,
                            ),
                        topLeft = Offset(size.width - fade, 0f),
                        size = Size(fade, size.height),
                        blendMode = BlendMode.DstIn,
                    )
                    val l = lead.value
                    if (l > 0f) {
                        drawRect(
                            brush =
                                Brush.horizontalGradient(
                                    listOf(Color.Black.copy(alpha = 1f - l), Color.Black),
                                    startX = 0f,
                                    endX = fade,
                                ),
                            topLeft = Offset.Zero,
                            size = Size(fade, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            onTextLayout = m.onTextLayout,
            modifier =
                Modifier
                    .layout { measurable, constraints ->
                        // Measured at its full width; placed by textAlign when it fits, and from the
                        // start when it doesn't.
                        val p = measurable.measure(Constraints(maxHeight = constraints.maxHeight))
                        val boxW = if (constraints.hasBoundedWidth) constraints.maxWidth else p.width
                        m.boxW = boxW
                        m.textW = p.width
                        m.textH = p.height
                        m.over.value = p.width > boxW
                        layout(boxW, p.height) {
                            val x =
                                when {
                                    p.width >= boxW -> 0
                                    textAlign == TextAlign.Center -> (boxW - p.width) / 2
                                    textAlign == TextAlign.End || textAlign == TextAlign.Right -> boxW - p.width
                                    else -> 0
                                }
                            p.place(x, 0)
                        }
                    }.drawWithContent {
                        val o = offset.value
                        if (o != 0f) {
                            translate(left = -o) { this@drawWithContent.drawContent() }
                            translate(left = m.textW + gap - o) { this@drawWithContent.drawContent() }
                        } else if (m.over.value && !m.moving.value && !GlassDebug.skip("captionbrush")) {
                            drawFadingEnd(m, min(FADE_MAX_AP * px, 2f * m.textH), color.takeOrElse { style.color.takeOrElse { Color.White } })
                        } else {
                            drawContent()
                        }
                    },
        )
    }
}

/** What the text measured, kept for drawing. [over] and [moving] are read only when drawing. */
private class MarqueeMetrics {
    var boxW = 0
    var textW = 0
    var textH = 0
    var layout: TextLayoutResult? = null
    val onTextLayout: (TextLayoutResult) -> Unit = { layout = it }

    /** The text is wider than its box. */
    val over = mutableStateOf(false)

    /** The title is scrolling (or fading its start edge in or out). */
    val moving = mutableStateOf(false)
}

/**
 * Where an end fade sits along a line of text [textW] wide, as fractions of its width: fully
 * opaque up to the first, gone at the second ([boxW], the edge of the box).
 */
fun endFadeStops(
    boxW: Float,
    textW: Float,
    fade: Float,
): Pair<Float, Float> {
    if (textW <= 0f) return 1f to 1f
    val end = (boxW / textW).coerceIn(0f, 1f)
    val start = ((boxW - fade) / textW).coerceIn(0f, end)
    return start to end
}

/**
 * The resting title with its end faded, drawn with a gradient instead of a mask: opaque to
 * [fade] px before the box edge, transparent at it, clipped to the box.
 */
private fun ContentDrawScope.drawFadingEnd(
    m: MarqueeMetrics,
    fade: Float,
    color: Color,
) {
    val layout = m.layout
    if (layout == null) {
        drawContent()
        return
    }
    val (start, end) = endFadeStops(m.boxW.toFloat(), m.textW.toFloat(), fade)
    val textW = m.textW.toFloat()

    fun fadeOf(c: Color) = Brush.horizontalGradient(0f to c, start to c, end to c.copy(alpha = 0f), startX = 0f, endX = textW)
    clipRect(right = m.boxW.toFloat()) {
        val shadow = layout.layoutInput.style.shadow
        if (shadow != null && shadow != Shadow.None && shadow.color.alpha > 0f) {
            // A text shadow is painted with the text's own brush (only its alpha comes from the
            // shadow colour), so it gets a pass of its own: the line drawn in the shadow's colour,
            // fading, moved out of the clip, with its shadow moved back under the title.
            val away = size.height + abs(shadow.offset.y) + 4f * shadow.blurRadius
            drawText(
                layout,
                brush = fadeOf(shadow.color.copy(alpha = 1f)),
                topLeft = Offset(0f, -away),
                shadow = shadow.copy(offset = shadow.offset + Offset(0f, away)),
            )
        }
        // The gradient already carries the colour's own alpha, so the paint's is kept at 1 (left
        // unset it takes the colour's alpha again, and a translucent title would draw too faint).
        drawText(layout, brush = fadeOf(color), alpha = 1f, shadow = Shadow.None)
    }
}
