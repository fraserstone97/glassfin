package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    var boxW by remember { mutableIntStateOf(0) }
    var textW by remember { mutableIntStateOf(0) }
    var textH by remember { mutableIntStateOf(0) }
    val overflows = boxW > 0 && textW > boxW
    val offset = remember { Animatable(0f) }
    val lead = remember { Animatable(0f) }
    val gap = MARQUEE_GAP_AP * px

    LaunchedEffect(scrolling && overflows, textW, boxW) {
        offset.snapTo(0f)
        lead.snapTo(0f)
        if (!(scrolling && overflows)) return@LaunchedEffect
        val distance = textW + gap
        val ms = (distance / (MARQUEE_SPEED_AP * px) * 1000f).roundToInt()
        while (true) {
            delay(MARQUEE_WAIT_MS)
            launch { lead.animateTo(1f, tween(MARQUEE_EDGE_MS, easing = LinearEasing)) }
            offset.animateTo(distance, tween(ms, easing = LinearEasing))
            // The copy behind has come round to where the title started: rest there.
            offset.snapTo(0f)
            lead.animateTo(0f, tween(MARQUEE_EDGE_MS, easing = LinearEasing))
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .onSizeChanged { boxW = it.width }
                .then(
                    if (overflows) {
                        Modifier
                            .graphicsLayer {
                                clip = true
                                compositingStrategy = CompositingStrategy.Offscreen
                            }.drawWithContent {
                                drawContent()
                                val fade = min(FADE_MAX_AP * px, 2f * textH)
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
                            }
                    } else {
                        Modifier
                    },
                ),
    ) {
        val align =
            when {
                overflows -> Alignment.Start
                textAlign == TextAlign.Center -> Alignment.CenterHorizontally
                textAlign == TextAlign.End || textAlign == TextAlign.Right -> Alignment.End
                else -> Alignment.Start
            }
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier =
                Modifier
                    .wrapContentWidth(align, unbounded = true)
                    .onSizeChanged {
                        textW = it.width
                        textH = it.height
                    }.drawWithContent {
                        val o = offset.value
                        if (o == 0f) {
                            drawContent()
                        } else {
                            translate(left = -o) { this@drawWithContent.drawContent() }
                            translate(left = textW + gap - o) { this@drawWithContent.drawContent() }
                        }
                    },
        )
    }
}
