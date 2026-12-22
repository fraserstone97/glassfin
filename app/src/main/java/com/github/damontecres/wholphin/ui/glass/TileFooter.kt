package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text

/** Where the shade behind a tile's footer starts, as a fraction of its height. */
private const val FOOTER_SHADE_FROM = 0.6f

/**
 * The foot of a landscape tile, as the Apple TV app draws it on the picture itself: a play
 * triangle, a short progress capsule once it's started, and [text] ("S1, E6 · 23 min"). [title]
 * goes above them only when the picture doesn't carry the name. Give the picture [FootBlurred].
 */
@Composable
fun BoxScope.TileFooter(
    text: String?,
    progress: Float?,
    title: String? = null,
) {
    if (text == null && progress == null && title == null) return
    Box(
        Modifier.matchParentSize().drawWithCache {
            val top = size.height * FOOTER_SHADE_FROM
            val shade =
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.55f to Color.Black.copy(alpha = 0.26f),
                    1f to Color.Black.copy(alpha = 0.5f),
                    startY = top,
                    endY = size.height,
                )
            onDrawBehind { drawRect(shade, Offset(0f, top), Size(size.width, size.height - top)) }
        },
    )
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 18.ap, end = 18.ap, bottom = 12.ap)) {
        title?.let {
            Text(it, style = GlassType.Callout.bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (text != null || progress != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.ap)) {
                PlayGlyph()
                if (progress != null) ProgressCapsule(progress)
                text?.let {
                    Text(it, style = GlassType.Caption2.semibold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PlayGlyph() {
    Box(
        Modifier.size(15.ap, 17.ap).drawWithCache {
            val r = size.width * 0.12f
            val p =
                Path().apply {
                    moveTo(r, r)
                    lineTo(size.width - r, size.height / 2f)
                    lineTo(r, size.height - r)
                    close()
                }
            // Stroked as well as filled, to round its corners.
            val edge = Stroke(2f * r, join = StrokeJoin.Round)
            onDrawBehind {
                drawPath(p, Color.White, style = Fill)
                drawPath(p, Color.White, style = edge)
            }
        },
    )
}

@Composable
private fun ProgressCapsule(fraction: Float) {
    Box(
        Modifier.size(42.ap, 7.ap).drawBehind {
            val r = CornerRadius(size.height / 2f)
            drawRoundRect(GlassColors.ProgressTrack, cornerRadius = r)
            // Never shorter than it is tall, so a title just begun still shows a rounded dot.
            val w = (size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(size.height)
            drawRoundRect(Color.White, size = Size(w, size.height), cornerRadius = r)
        },
    )
}
