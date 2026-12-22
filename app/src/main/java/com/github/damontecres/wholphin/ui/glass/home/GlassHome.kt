@file:OptIn(ExperimentalFoundationApi::class)

package com.github.damontecres.wholphin.ui.glass.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassScrollColumn
import com.github.damontecres.wholphin.ui.glass.GlassScrollState
import com.github.damontecres.wholphin.ui.glass.GlassShelf
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.LandscapeTile
import com.github.damontecres.wholphin.ui.glass.LocalGlassTabBarFocused
import com.github.damontecres.wholphin.ui.glass.LocalGlassTopInset
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.PlaceholderTile
import com.github.damontecres.wholphin.ui.glass.PosterTile
import com.github.damontecres.wholphin.ui.glass.UpNextTile
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.captionReserve
import com.github.damontecres.wholphin.ui.glass.rememberGlassScrollState
import com.github.damontecres.wholphin.ui.glass.shapeFor
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import kotlin.math.roundToInt

/** Header height above a shelf's tiles: 20 + 38 + 14 px. */
private const val SHELF_HEADER = 72

/** Top of the page when there's no hero: under the collapsed sidebar pill. */
private const val NO_HERO_TOP = 137

/** A failed row: its one line (Callout), the gap under it and the Try Again button's height. */
private const val ERROR_LINE = 38
private const val ERROR_GAP = 24
private const val ERROR_BUTTON = 66

/**
 * What a still-loading shelf draws in place of tiles, so it already has the height the loaded
 * shelf will have and nothing below it moves when the tiles arrive.
 */
enum class HomeLoadingShape(
    val shape: LockupShape,
    /** Room under the tiles for their captions, in Apple px. */
    val captionPx: Int,
) {
    /** Posters: no caption, the poster carries the title. */
    Poster(LockupShape.Poster, 0),

    /** Continue Watching and Up Next: title cards with everything on them. */
    Landscape(LockupShape.Landscape, 0),
}

/** The loading shape for a Home row set up as [config]: landscape for the rows of Up Next tiles. */
fun homeLoadingShape(config: HomeRowConfig?): HomeLoadingShape =
    when (config) {
        is HomeRowConfig.ContinueWatching,
        is HomeRowConfig.NextUp,
        is HomeRowConfig.ContinueWatchingCombined,
        -> HomeLoadingShape.Landscape

        else -> HomeLoadingShape.Poster
    }

/** How many placeholder tiles a loading shelf needs to reach the screen's right edge. */
internal fun placeholderCount(shape: LockupShape): Int {
    val step = shape.w + GlassLayout.TILE_GAP
    return (GlassLayout.SCREEN_W - GlassLayout.SAFE_X + step - 1) / step
}

/** The column focus returns to in row [rowIndex] when Home comes back, or -1 for none. */
internal fun restoreColumn(
    position: RowColumn,
    rowIndex: Int,
): Int = if (position.row == rowIndex) position.column else -1

/** Tests only: told the row index each time a Home shelf composes. */
internal val LocalHomeShelfProbe = staticCompositionLocalOf<((Int) -> Unit)?> { null }

private val HomeRowLoadingState.isUpNext: Boolean
    get() {
        val row = this as? HomeRowLoadingState.Success ?: return false
        val type = row.rowType
        if (type is HomeRowConfig.ContinueWatching || type is HomeRowConfig.NextUp || type is HomeRowConfig.ContinueWatchingCombined) return true
        if (type != null) return false
        // Library pages' rows carry no type. "Continue watching" has every item part-watched; rows
        // of episodes (Next Up, new episodes) show the episode's still, as Apple's do.
        val items = row.items.filterNotNull()
        if (items.isEmpty()) return false
        return items.all { (it.data.userData?.playbackPositionTicks ?: 0L) > 0L } ||
            items.all { it.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE }
    }

/**
 * Glassfin's Home, laid out as the Apple TV app's: a full-screen hero ("EpicStage") whose first
 * shelf starts at y = 888, then shelves of landscape (Continue Watching / Next Up) and poster
 * tiles. The page scrolls itself: the focused shelf's tiles are centred on y = 540, and the first
 * move down from the hero scrolls exactly 840 px, all on Apple's c 30 / k 150 spring, starting
 * four frames after the focus change so the tile's zoom leads.
 *
 * [position] is read only when focus has to be put back (coming back to the page), never while
 * composing, so moving focus doesn't recompose the page or the other shelves.
 */
@Composable
fun GlassHomeContent(
    homeRows: List<HomeRowLoadingState>,
    slides: List<HeroSlide>?,
    position: () -> RowColumn,
    onFocusPosition: (RowColumn) -> Unit,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    onHeroPlay: (HeroSlide) -> Unit,
    onHeroOpen: (HeroSlide) -> Unit,
    onHeroFavorite: (HeroSlide) -> Unit,
    onScrolledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    scrollState: GlassScrollState = rememberGlassScrollState(),
    /** Customise Home's preview: scroll to this row (no focus moves). */
    previewRow: Int? = null,
    /**
     * A black ground under the page. Pages drawn straight on the window's black leave it off:
     * a second full-screen fill costs the TV's GPU a pass every frame and changes nothing.
     */
    background: Boolean = true,
    /** The shape a row that is still loading draws, by row index. */
    loadingShape: (Int) -> HomeLoadingShape = { HomeLoadingShape.Poster },
    /** Loads failed rows again; when given, a failed row offers Try Again. */
    onRetryRows: (() -> Unit)? = null,
) {
    val density = LocalDensity.current.density
    val px = density / 2f
    val scope = rememberCoroutineScope()
    val hasHero = !slides.isNullOrEmpty()
    val heroState = rememberHeroState(remember(slides) { slides?.map { it.item.id } ?: emptyList() })
    val playFocus = remember { FocusRequester() }
    val shelfTops = remember(homeRows.size) { IntArray(homeRows.size) }
    var heroFocused by remember { mutableStateOf(false) }
    var restored by rememberSaveable { mutableStateOf(false) }
    val currentOnScrolled by rememberUpdatedState(onScrolledChange)
    val rowFocus = remember(homeRows.size) { List(homeRows.size) { FocusRequester() } }

    // Trial, off unless "homedefer" is listed in GLASS_DEBUG: on arriving, compose the shelves
    // from the top down to two below the one focus returns to, and the rest one per frame
    // afterwards, standing in for each with a space of its exact height until then.
    val deferRows = remember { GlassDebug.skip("homedefer") }
    var composedUpTo by remember {
        mutableIntStateOf(
            if (deferRows) maxOf(position().row, homeRows.indexOfFirst { it.isShown() }) + 2 else Int.MAX_VALUE,
        )
    }
    if (deferRows) {
        LaunchedEffect(homeRows.size) {
            withFrameNanos { }
            while (composedUpTo < homeRows.size - 1) {
                withFrameNanos { }
                composedUpTo++
            }
        }
    }

    fun scrollTo(target: Int) {
        scrollState.scrollTo(scope, target.toFloat(), GlassMotion.scroll(), delayFrames = 4)
    }

    fun targetForShelf(i: Int): Int {
        val row = homeRows.getOrNull(i)
        val firstVisible = homeRows.indexOfFirst { it.isShown() }
        if (hasHero && i == firstVisible) return (GlassLayout.HERO_FIRST_SHELF_SCROLL * px).roundToInt()
        // A failed row centres its Try Again button; a shelf, its tiles.
        val focusY =
            if (row is HomeRowLoadingState.Error) {
                SHELF_HEADER + ERROR_LINE + ERROR_GAP + ERROR_BUTTON / 2f
            } else {
                val shape = (row as? HomeRowLoadingState.Success)?.glassShape() ?: LockupShape.Poster
                SHELF_HEADER + shape.h / 2f
            }
        val tileCentre = shelfTops[i] + focusY * px
        return (tileCentre - GlassLayout.FOCUS_CENTRE_Y * px).roundToInt()
    }

    // The sidebar pill hides while the page is scrolled.
    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value > 8f }.collect { currentOnScrolled(it) }
    }

    // First focus: the hero's Play button, or back to the tile the user left (that shelf does
    // it). Waits for the hero to load so focus never lands on a shelf that then moves down.
    val tabBarFocused = LocalGlassTabBarFocused.current
    LaunchedEffect(slides == null, homeRows.size) {
        if (restored || slides == null || tabBarFocused()) return@LaunchedEffect
        val back = position().row
        if (back >= 0 && homeRows.getOrNull(back)?.isShown() == true) {
            restored = true
        } else if (hasHero) {
            if (playFocus.tryRequestFocus()) restored = true
        } else {
            val first = homeRows.indexOfFirst { it.isShown() }
            if (first >= 0 && rowFocus[first].tryRequestFocus()) restored = true
        }
    }

    LaunchedEffect(previewRow, homeRows.size) {
        val row = previewRow ?: return@LaunchedEffect
        if (row !in homeRows.indices) return@LaunchedEffect
        withFrameNanos { }
        val first = homeRows.indexOfFirst { it.isShown() }
        scrollTo(if (row <= first) 0 else targetForShelf(row).coerceAtLeast(0))
    }

    val atTop by remember { derivedStateOf { scrollState.value < 8f } }
    HeroTimer(heroState, active = hasHero && heroFocused && atTop)

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .then(if (!background || GlassDebug.skip("homebg")) Modifier else Modifier.background(GlassColors.Background))
                .onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown) heroState.keyPresses++
                    false
                },
    ) {
        if (hasHero) {
            HeroArt(slides = slides!!, state = heroState, scrollPx = { scrollState.value.roundToInt() })
        }
        GlassScrollColumn(state = scrollState) {
            if (hasHero) {
                HeroForeground(
                    modifier = Modifier.onFocusChanged { heroFocused = it.hasFocus },
                    slides = slides!!,
                    state = heroState,
                    onPlay = onHeroPlay,
                    onOpen = onHeroOpen,
                    onFavorite = onHeroFavorite,
                    playFocusRequester = playFocus,
                    onFocus = {
                        onFocusPosition(RowColumn(-1, 0))
                        scrollTo(0)
                    },
                    onDownToShelves = {
                        val first = homeRows.indexOfFirst { it.isShown() }
                        first >= 0 && rowFocus[first].tryRequestFocus()
                    },
                )
            } else {
                val inset = LocalGlassTopInset.current
                Spacer(Modifier.height(if (inset > 0.ap) inset else NO_HERO_TOP.ap))
            }
            homeRows.forEachIndexed { rowIndex, row ->
                if (!row.isShown()) return@forEachIndexed
                // Keyed by row, so when a row empties and drops out, the shelves below keep their
                // own scroll position and remembered tile instead of taking the one above's.
                key(rowIndex) {
                    val placed =
                        Modifier.onPlaced {
                            if (rowIndex < shelfTops.size) shelfTops[rowIndex] = it.positionInParent().y.roundToInt()
                        }
                    if (deferRows && row is HomeRowLoadingState.Success && rowIndex > composedUpTo) {
                        Spacer(placed.height(row.shelfHeight().ap))
                    } else {
                        HomeShelf(
                            row = row,
                            rowIndex = rowIndex,
                            position = position,
                            focusRequester = rowFocus[rowIndex],
                            loadingShape = loadingShape(rowIndex),
                            onRetry = onRetryRows,
                            onShelfFocus = { has ->
                                if (has) {
                                    if (deferRows && composedUpTo < rowIndex + 2) composedUpTo = rowIndex + 2
                                    scrollTo(targetForShelf(rowIndex))
                                }
                            },
                            onFocusPosition = onFocusPosition,
                            onClickItem = onClickItem,
                            onLongClickItem = onLongClickItem,
                            modifier = placed,
                        )
                    }
                }
            }
            // Room so the last shelf can still centre.
            Spacer(Modifier.height(400.ap))
        }
    }
}

/**
 * A shelf's tile shape: Up Next is always landscape and genres are category tiles; otherwise the
 * row's aspect-ratio choice in Customise Home (wide → landscape stills, square → squares), else
 * posters.
 */
private fun HomeRowLoadingState.Success.glassShape(upNext: Boolean = isUpNext): LockupShape {
    val auto = shapeFor(items, upNext)
    if (upNext || auto != LockupShape.Poster) return auto
    return when (viewOptions.aspectRatio) {
        com.github.damontecres.wholphin.ui.AspectRatio.WIDE, com.github.damontecres.wholphin.ui.AspectRatio.FOUR_THREE -> LockupShape.Landscape
        com.github.damontecres.wholphin.ui.AspectRatio.SQUARE -> LockupShape.Square
        else -> LockupShape.Poster
    }
}

/**
 * A loaded shelf's height in Apple px: header, tiles (with room for a caption under all but
 * Up Next and posters, which have none unless there's a collection among them), and the gap below.
 */
private fun HomeRowLoadingState.Success.shelfHeight(): Int {
    val upNext = isUpNext
    val shape = glassShape(upNext)
    val captioned = !upNext && (shape != LockupShape.Poster || items.any { it?.type == org.jellyfin.sdk.model.api.BaseItemKind.BOX_SET })
    val caption = if (captioned) captionReserve("x", null, false) else 0
    return SHELF_HEADER + shape.h + caption + GlassLayout.SHELF_BOTTOM
}

private fun HomeRowLoadingState.isShown(): Boolean =
    when (this) {
        is HomeRowLoadingState.Success -> items.isNotEmpty()
        is HomeRowLoadingState.Error -> true
        else -> true
    }

@Composable
private fun HomeShelf(
    row: HomeRowLoadingState,
    rowIndex: Int,
    position: () -> RowColumn,
    focusRequester: FocusRequester,
    loadingShape: HomeLoadingShape,
    onRetry: (() -> Unit)?,
    onShelfFocus: (Boolean) -> Unit,
    onFocusPosition: (RowColumn) -> Unit,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LocalHomeShelfProbe.current?.invoke(rowIndex)
    val title = row.title.getString()
    val retry = remember { RetryFocus() }
    when (row) {
        is HomeRowLoadingState.Success -> {
            val upNext = remember(row) { row.isUpNext }
            val shape = remember(row) { row.glassShape(upNext) }
            // The tile focus goes back to when coming back to Home, worked out once.
            val restoreCol = remember(rowIndex) { restoreColumn(position(), rowIndex) }
            val restoreRequester = remember { FocusRequester() }
            // Arrived while the failed row's Try Again had focus. Read while composing, before
            // the button is removed (removing it reports the focus as gone).
            val takeOverFocus = remember { retry.held }
            GlassShelf(
                title = title,
                items = row.items,
                shape = shape,
                key = { i, item -> item?.id ?: "p$i" },
                focusRequester = focusRequester,
                onShelfFocus = onShelfFocus,
                modifier = modifier.padding(bottom = GlassLayout.SHELF_BOTTOM.ap),
            ) { col, item, onItemFocus ->
                val rc = RowColumn(rowIndex, col)
                val requester = if (col == restoreCol) restoreRequester else null
                val onFocus = {
                    onItemFocus()
                    onFocusPosition(rc)
                }
                when {
                    item == null -> {
                        PlaceholderTile(shape, Modifier.width(shape.w.ap), reserveCaption = !upNext && shape != LockupShape.Poster)
                    }

                    upNext -> {
                        UpNextTile(
                            item = item,
                            onClick = { onClickItem(rc, item) },
                            onLongClick = { onLongClickItem(rc, item) },
                            onFocus = onFocus,
                            focusRequester = requester,
                        )
                    }

                    shape == LockupShape.Poster -> {
                        PosterTile(
                            item = item,
                            onClick = { onClickItem(rc, item) },
                            onLongClick = { onLongClickItem(rc, item) },
                            onFocus = onFocus,
                            focusRequester = requester,
                        )
                    }

                    else -> {
                        LandscapeTile(
                            item = item,
                            onClick = { onClickItem(rc, item) },
                            onLongClick = { onLongClickItem(rc, item) },
                            onFocus = onFocus,
                            shape = shape,
                            focusRequester = requester,
                        )
                    }
                }
            }
            LaunchedEffect(Unit) {
                if (takeOverFocus) {
                    // Loaded after Try Again: focus moves from the vanished button to the tiles,
                    // once the row has laid them out.
                    withFrameNanos { }
                    focusRequester.tryRequestFocus()
                } else if (restoreCol >= 0) {
                    // When coming back to Home, focus returns to the tile the user left.
                    restoreRequester.tryRequestFocus()
                }
            }
        }

        is HomeRowLoadingState.Error -> {
            Column(
                modifier
                    .fillMaxWidth()
                    .padding(bottom = GlassLayout.SHELF_BOTTOM.ap)
                    .onFocusChanged {
                        retry.held = it.hasFocus
                        if (it.hasFocus) onShelfFocus(true)
                    },
            ) {
                ShelfTitle(title)
                BasicText(
                    text = "Couldn't load this row.",
                    style = GlassType.Callout,
                    maxLines = 1,
                    color = { GlassColors.LabelSecondary },
                    modifier = Modifier.padding(start = GlassLayout.SAFE_X.ap),
                )
                if (onRetry != null) {
                    GlassButton(
                        text = "Try Again",
                        onClick = onRetry,
                        focusRequester = focusRequester,
                        modifier = Modifier.padding(start = GlassLayout.SAFE_X.ap, top = ERROR_GAP.ap),
                    )
                }
            }
        }

        else -> {
            // Loading: a shelf of placeholders the shape and height of the tiles to come, so the
            // page doesn't jump when they arrive. They run on past the screen's edge, as tiles do.
            val shape = loadingShape.shape
            Column(modifier.fillMaxWidth().padding(bottom = GlassLayout.SHELF_BOTTOM.ap)) {
                ShelfTitle(title)
                Row(
                    modifier =
                        Modifier
                            .padding(start = GlassLayout.SAFE_X.ap)
                            .wrapContentWidth(Alignment.Start, unbounded = true),
                    horizontalArrangement = Arrangement.spacedBy(GlassLayout.TILE_GAP.ap),
                ) {
                    repeat(placeholderCount(shape)) {
                        PlaceholderTile(
                            shape,
                            Modifier.width(shape.w.ap).padding(bottom = loadingShape.captionPx.ap),
                            reserveCaption = false,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Whether a failed row's Try Again held focus, kept by the shelf so that when the row loads and
 * the button goes, focus can move onto its tiles instead of being lost.
 */
private class RetryFocus {
    var held = false
}

/** A shelf's header as a loaded shelf draws it at rest (Callout Bold, 50 % white). */
@Composable
private fun ShelfTitle(title: String) {
    BasicText(
        text = title,
        style = GlassType.Callout.bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = { GlassColors.LabelSecondary },
        modifier =
            Modifier.padding(
                start = GlassLayout.SAFE_X.ap,
                top = GlassLayout.SHELF_HEADER_TOP.ap,
                bottom = GlassLayout.SHELF_HEADER_BOTTOM.ap,
            ),
    )
}
