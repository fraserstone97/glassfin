package com.github.damontecres.wholphin.ui.playback

import org.jellyfin.sdk.model.api.TrickplayInfo
import kotlin.math.abs

/** About how wide the seek preview is drawn, in pixels of the 1080p UI. */
private const val SEEK_PREVIEW_WIDTH = 400

/**
 * Of the trickplay sizes the server made, the one nearest the seek preview's width (the first of
 * a tie), so a preview is never decoded from tiles much bigger than it is drawn.
 */
internal fun pickTrickplayWidth(infos: Collection<TrickplayInfo>): TrickplayInfo? = infos.minByOrNull { abs(it.width - SEEK_PREVIEW_WIDTH) }

/** How many sheets (images of tiles) an item's trickplay has; 0 if the server's numbers make no sense. */
internal fun trickplaySheetCount(
    info: TrickplayInfo,
    durationMs: Long,
): Int {
    val tilesPerSheet = info.tileWidth.toLong() * info.tileHeight
    if (tilesPerSheet <= 0 || info.interval <= 0) return 0
    val thumbnails =
        if (info.thumbnailCount > 0) info.thumbnailCount.toLong() else durationMs.coerceAtLeast(0) / info.interval + 1
    return ((thumbnails + tilesPerSheet - 1) / tilesPerSheet).toInt()
}

/** The sheet that holds the tile for [positionMs], as the seek preview works it out. */
internal fun trickplaySheetIndex(
    info: TrickplayInfo,
    positionMs: Long,
): Int {
    val tilesPerSheet = info.tileWidth.toLong() * info.tileHeight
    if (tilesPerSheet <= 0 || info.interval <= 0) return 0
    return (positionMs.coerceAtLeast(0) / info.interval / tilesPerSheet).toInt()
}

/** Every sheet index below [count], from [current] outward: it, the next, the one before, and so on. */
internal fun sheetsOutwardFrom(
    current: Int,
    count: Int,
): List<Int> {
    if (count <= 0) return emptyList()
    val start = current.coerceIn(0, count - 1)
    return buildList(count) {
        add(start)
        var step = 1
        while (size < count) {
            if (start + step < count) add(start + step)
            if (start - step >= 0) add(start - step)
            step++
        }
    }
}
