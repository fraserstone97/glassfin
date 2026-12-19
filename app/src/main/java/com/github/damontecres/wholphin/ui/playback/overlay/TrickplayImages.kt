package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.TrickplayInfo
import timber.log.Timber
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One trickplay thumbnail: which sheet holds it, and its column and row in that sheet's grid. */
data class TrickplayTile(
    val sheet: Int,
    val col: Int,
    val row: Int,
)

/**
 * Where each trickplay thumbnail sits. The server packs [cols] x [rows] thumbnails of
 * [tileW] x [tileH] px into each sheet, one per [intervalMs]; the last sheet holds only what is
 * left, so it can be narrower and shorter than the others.
 */
class TrickplayGrid(
    val intervalMs: Int,
    val cols: Int,
    val rows: Int,
    val tileW: Int,
    val tileH: Int,
    /** Thumbnails in all; 0 when the server didn't say. */
    val thumbnailCount: Int,
) {
    constructor(info: TrickplayInfo) : this(
        intervalMs = info.interval,
        cols = info.tileWidth,
        rows = info.tileHeight,
        tileW = info.width,
        tileH = info.height,
        thumbnailCount = info.thumbnailCount,
    )

    val tilesPerSheet: Int = max(1, cols * rows)

    /** Sheets in all, or null when the number of thumbnails isn't known. */
    val sheetCount: Int? = if (thumbnailCount > 0) (thumbnailCount + tilesPerSheet - 1) / tilesPerSheet else null

    /** The thumbnail for [positionMs], counted from the start (kept within the last one). */
    fun indexAt(positionMs: Long): Int {
        val i = (positionMs.coerceAtLeast(0L) / max(1, intervalMs)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return if (thumbnailCount > 0) i.coerceAtMost(thumbnailCount - 1) else i
    }

    fun tileAt(positionMs: Long): TrickplayTile = tile(indexAt(positionMs))

    fun tile(index: Int): TrickplayTile {
        val inSheet = index % tilesPerSheet
        return TrickplayTile(sheet = index / tilesPerSheet, col = inSheet % max(1, cols), row = inSheet / max(1, cols))
    }

    fun sheetAt(positionMs: Long): Int = indexAt(positionMs) / tilesPerSheet

    fun isSheet(sheet: Int): Boolean = sheet >= 0 && (sheetCount == null || sheet < sheetCount)

    /** Thumbnails held by [sheet]: a full grid except, perhaps, for the last sheet. */
    fun tilesIn(sheet: Int): Int =
        if (thumbnailCount > 0) (thumbnailCount - sheet * tilesPerSheet).coerceIn(0, tilesPerSheet) else tilesPerSheet

    /**
     * How much [sheet]'s decoded picture, [bitmapW] x [bitmapH] px, is scaled from the server's
     * px (below 1 when it was too big to decode whole). Servers usually pad a short last sheet out
     * to the full grid, but one holding less than a row may come as just that row; the picture's
     * shape says which.
     */
    fun sheetScale(
        sheet: Int,
        bitmapW: Int,
        bitmapH: Int,
    ): Float {
        if (bitmapW <= 0 || bitmapH <= 0 || tileW <= 0 || tileH <= 0) return 1f
        val c = max(1, cols)
        val fullW = c * tileW
        val rowW = min(max(1, tilesIn(sheet)), c) * tileW
        if (rowW == fullW) return bitmapW.toFloat() / fullW
        val aspect = bitmapW.toFloat() / bitmapH
        val fullAspect = fullW.toFloat() / (max(1, rows) * tileH)
        val rowAspect = rowW.toFloat() / tileH
        val width = if (abs(aspect - rowAspect) < abs(aspect - fullAspect)) rowW else fullW
        return bitmapW.toFloat() / width
    }

    /** The thumbnail of [sheet] closest in time to thumbnail [index]: itself when [sheet] holds it. */
    fun closestIn(
        sheet: Int,
        index: Int,
    ): Int {
        val first = sheet * tilesPerSheet
        val last = first + max(1, tilesIn(sheet)) - 1
        return index.coerceIn(first, last)
    }

    /**
     * The sheet to load ahead while scrubbing from [positionMs] in one direction: the neighbouring
     * sheet once the next move (at least one thumbnail, or [lookaheadMs]) would cross into it, else
     * null. Only the direction of travel is looked at.
     */
    fun upcomingSheet(
        positionMs: Long,
        forward: Boolean,
        lookaheadMs: Long = 0L,
    ): Int? {
        val reach = max(lookaheadMs, intervalMs.toLong())
        val aheadMs = if (forward) positionMs + reach else positionMs - reach
        // Not kept within the thumbnails, so a move past either end finds no sheet
        val aheadIndex = Math.floorDiv(aheadMs, max(1, intervalMs).toLong())
        val there = Math.floorDiv(aheadIndex, tilesPerSheet.toLong())
        if (there == sheetAt(positionMs).toLong() || there > Int.MAX_VALUE) return null
        return there.toInt().takeIf { isSheet(it) }
    }
}

/**
 * Trickplay sheets for the scrub preview, decoded off the main thread and held here (at most
 * [MAX_SHEETS] at once, those nearest the scrub head), never in the app's shared image cache, so
 * they can't push out Home's art. Each sheet loads once even when asked for repeatedly. [clear]
 * drops them all and stops any loading.
 */
@Stable
class TrickplayImages internal constructor(
    val grid: TrickplayGrid,
    private val urlFor: (Int) -> String?,
    private val scope: CoroutineScope,
    private val decode: suspend (String) -> ImageBitmap?,
) {
    private val sheets = mutableStateMapOf<Int, ImageBitmap>()
    private val loading = HashMap<Int, Job>()

    /** The sheet under the scrub head: the one kept longest when sheets are dropped. */
    private var headSheet = 0

    /** Loading the sheets either side of the bar's first one, once that one is in. */
    private var neighbours: Job? = null

    /** [sheet]'s picture when it has loaded. Read while drawing, so its arrival redraws. */
    fun bitmap(sheet: Int): ImageBitmap? = sheets[sheet]

    /** The loaded sheet closest in time to thumbnail [index], or null while none has loaded. */
    fun closestLoaded(index: Int): Int? {
        val wanted = index / grid.tilesPerSheet
        if (sheets.containsKey(wanted)) return wanted
        return sheets.keys.minByOrNull { abs(grid.closestIn(it, index) - index) }
    }

    /** Loads [sheet] unless it is loaded or loading; returns the loading job, if any. */
    fun request(sheet: Int): Job? {
        if (!grid.isSheet(sheet) || sheets.containsKey(sheet)) return null
        loading[sheet]?.let { if (it.isActive) return it }
        val url = urlFor(sheet) ?: return null
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                val self = coroutineContext.job
                try {
                    decode(url)?.let {
                        sheets[sheet] = it
                        trim()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.w(e, "Trickplay sheet %d didn't load", sheet)
                } finally {
                    if (loading[sheet] === self) loading.remove(sheet)
                }
            }
        loading[sheet] = job
        job.start()
        return job
    }

    /** The preview is showing [sheet]: load it, and keep it over others. */
    fun show(sheet: Int) {
        headSheet = sheet
        request(sheet)
    }

    /** The bar has gained focus at [positionMs]: load its sheet, then the ones either side. */
    fun prefetchAround(positionMs: Long) {
        val sheet = grid.sheetAt(positionMs)
        headSheet = sheet
        val first = request(sheet)
        neighbours?.cancel()
        neighbours =
            scope.launch {
                first?.join()
                request(sheet + 1)
                request(sheet - 1)
            }
    }

    /** A scrub move from [fromMs] to [toMs]: load the sheet it is heading into before it gets there. */
    fun onScrub(
        fromMs: Long,
        toMs: Long,
    ) {
        headSheet = grid.sheetAt(toMs)
        val forward = toMs >= fromMs
        grid.upcomingSheet(toMs, forward, lookaheadMs = abs(toMs - fromMs))?.let { request(it) }
    }

    fun clear() {
        neighbours?.cancel()
        neighbours = null
        loading.values.toList().forEach { it.cancel() }
        loading.clear()
        sheets.clear()
    }

    private fun trim() {
        while (sheets.size > MAX_SHEETS) {
            val far = sheets.keys.maxByOrNull { abs(it - headSheet) } ?: return
            sheets.remove(far)
        }
    }

    companion object {
        /** The sheet under the head and one either side. */
        const val MAX_SHEETS = 3
    }
}

/**
 * Trickplay sheets for [info] (null when there are none), loaded through the app's image loader
 * at full size, never stored in its memory cache. Everything is dropped when this leaves the
 * screen.
 */
@Composable
fun rememberTrickplayImages(
    info: TrickplayInfo?,
    urlFor: (Int) -> String?,
): TrickplayImages? {
    if (info == null) return null
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUrlFor by rememberUpdatedState(urlFor)
    val images =
        remember(info) {
            TrickplayImages(
                grid = TrickplayGrid(info),
                urlFor = { currentUrlFor(it) },
                scope = scope,
                decode = { url ->
                    val request =
                        ImageRequest
                            .Builder(context)
                            .data(url)
                            .size(Size.ORIGINAL)
                            // A sheet already in the shared cache is used as it is rather than
                            // decoded again; new ones are never added to it
                            .memoryCachePolicy(CachePolicy.READ_ONLY)
                            .build()
                    (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
                },
            )
        }
    DisposableEffect(images) {
        onDispose { images.clear() }
    }
    return images
}
