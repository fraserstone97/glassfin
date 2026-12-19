package com.github.damontecres.wholphin.ui.playback.overlay

import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.drawSoftShadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.FloatRange
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

fun Modifier.offsetByPercent(
    xPercentage: Float,
    yOffset: Int,
) = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.placeRelative(
                x =
                    ((constraints.maxWidth * xPercentage).toInt() - placeable.width / 2)
                        .coerceIn(0, constraints.maxWidth - placeable.width),
                y = constraints.maxHeight - yOffset, // (constraints.maxHeight * yPercentage).toInt() - (placeable.height / 1.33f).toInt(),
            )
        }
    },
)

/**
 * Offset the composable by a percentage of the available x direction
 *
 * This will account for the composable actual width so it won't be pushed off screen.
 * In other words, 0% means the left edge of the composable will be at the left end of the x-axis.
 *
 * @param xPercentage percent offset between 0 inclusive and 1 inclusive
 */
fun Modifier.offsetByPercent(
    @FloatRange(0.0, 1.0) xPercentage: Float,
) = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.placeRelative(
                x =
                    ((constraints.maxWidth * xPercentage).toInt() - placeable.width / 2)
                        .coerceIn(0, constraints.maxWidth - placeable.width),
                y = 0,
            )
        }
    },
)

/**
 * The trickplay picture for [seekProgressMs], from [images]. While the sheet holding it loads, the
 * closest picture from a sheet already loaded stays up, so the frame never goes blank between
 * sheets.
 */
@Composable
fun SeekPreviewImage(
    images: TrickplayImages,
    seekProgressMs: Long,
    modifier: Modifier = Modifier,
) {
    val grid = images.grid
    if (grid.tileW <= 0 || grid.tileH <= 0) return
    val height = 112.ap * 2
    val width = height * (grid.tileW.toFloat() / grid.tileH)
    val index = grid.indexAt(seekProgressMs)
    val sheet = index / grid.tilesPerSheet
    LaunchedEffect(images, sheet) { images.show(sheet) }
    val shape = RoundedCornerShape(24.ap)
    Box(
        modifier =
            // Glassfin: a rounded frame with a fine light rim, as tvOS's scrub preview. Its
            // shadow is a cached soft bitmap rather than an elevation shadow.
            modifier
                .drawBehind {
                    val px = density / 2f
                    drawSoftShadow(24f * px, 50f * px, 20f * px, 0.45f)
                }.clip(shape)
                .background(Color.Black)
                .border(2.ap, Color.White.copy(alpha = 0.35f), shape)
                .height(height)
                .width(width),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val shown = images.closestLoaded(index) ?: return@Canvas
            val bitmap = images.bitmap(shown) ?: return@Canvas
            val tile = grid.tile(grid.closestIn(shown, index))
            // A sheet too big to decode whole comes back scaled down; scale the tile with it
            val scale = grid.sheetScale(shown, bitmap.width, bitmap.height)
            drawImage(
                image = bitmap,
                srcOffset = IntOffset((tile.col * grid.tileW * scale).roundToInt(), (tile.row * grid.tileH * scale).roundToInt()),
                srcSize = IntSize((grid.tileW * scale).roundToInt(), (grid.tileH * scale).roundToInt()),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                filterQuality = FilterQuality.Low,
            )
        }
    }
}
