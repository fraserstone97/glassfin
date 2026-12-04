@file:OptIn(ExperimentalFoundationApi::class)

package com.github.damontecres.wholphin.ui.glass.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.ui.data.RowColumn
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
import com.github.damontecres.wholphin.ui.glass.rememberGlassScrollState
import com.github.damontecres.wholphin.ui.glass.shapeFor
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import kotlin.math.roundToInt

/** Header height above a shelf's tiles: 20 + 38 + 14 px. */
private const val SHELF_HEADER = 72

/** Top of the page when there's no hero: under the collapsed sidebar pill. */
private const val NO_HERO_TOP = 137

private val HomeRowLoadingState.isUpNext: Boolean
    get() {
        val row = this as? HomeRowLoadingState.Success ?: return false
        val type = row.rowType
        if (type is HomeRowConfig.ContinueWatching || type is HomeRowConfig.NextUp || type is HomeRowConfig.ContinueWatchingCombined) return true
        // Library pages' rows carry no type. "Continue watching" has every item part-watched; rows
        // of episodes (Next Up, new episodes) show the episode's still, as Apple's do.
        val items = row.items.filterNotNull()
        if (type != null || items.isEmpty()) return false
        return items.all { (it.data.userData?.playbackPositionTicks ?: 0L) > 0L } ||
            items.all { it.type == org.jellyfin.sdk.model.api.BaseItemKind.EPISODE }
    }

/**
 * Glassfin's Home, laid out as the Apple TV app's: a full-screen hero ("EpicStage") whose first
 * shelf starts at y = 888, then shelves of landscape (Continue Watching / Next Up) and poster
 * tiles. The page scrolls itself: the focused shelf's tiles are centred on y = 540, and the first
 * move down from the hero scrolls exactly 840 px, all on Apple's c 30 / k 150 spring, starting
 * four frames after the focus change so the tile's zoom leads.
 */
@Composable
fun GlassHomeContent(
    homeRows: List<HomeRowLoadingState>,
    slides: List<HeroSlide>?,
    position: RowColumn,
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

    fun scrollTo(target: Int) {
        scrollState.scrollTo(scope, target.toFloat(), GlassMotion.scroll(), delayFrames = 4)
    }

    fun targetForShelf(i: Int): Int {
        val row = homeRows.getOrNull(i) as? HomeRowLoadingState.Success
        val firstVisible = homeRows.indexOfFirst { it.isShown() }
        if (hasHero && i == firstVisible) return (GlassLayout.HERO_FIRST_SHELF_SCROLL * px).roundToInt()
        val shape = row?.let { it.glassShape() } ?: LockupShape.Poster
        val tileCentre = shelfTops[i] + ((SHELF_HEADER + shape.h / 2f) * px)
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
        if (position.row >= 0 && homeRows.getOrNull(position.row)?.isShown() == true) {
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
                .then(if (GlassDebug.skip("homebg")) Modifier else Modifier.background(GlassColors.Background))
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
                    onDownFromDots = {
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
                HomeShelf(
                    row = row,
                    rowIndex = rowIndex,
                    position = position,
                    focusRequester = rowFocus[rowIndex],
                    onShelfFocus = { has ->
                        if (has) {
                            scrollTo(targetForShelf(rowIndex))
                        }
                    },
                    onFocusPosition = onFocusPosition,
                    onClickItem = onClickItem,
                    onLongClickItem = onLongClickItem,
                    modifier =
                        Modifier.onPlaced {
                            if (rowIndex < shelfTops.size) shelfTops[rowIndex] = it.positionInParent().y.roundToInt()
                        },
                )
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
private fun HomeRowLoadingState.Success.glassShape(): LockupShape {
    val auto = shapeFor(items, isUpNext)
    if (isUpNext || auto != LockupShape.Poster) return auto
    return when (viewOptions.aspectRatio) {
        com.github.damontecres.wholphin.ui.AspectRatio.WIDE, com.github.damontecres.wholphin.ui.AspectRatio.FOUR_THREE -> LockupShape.Landscape
        com.github.damontecres.wholphin.ui.AspectRatio.SQUARE -> LockupShape.Square
        else -> LockupShape.Poster
    }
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
    position: RowColumn,
    focusRequester: FocusRequester,
    onShelfFocus: (Boolean) -> Unit,
    onFocusPosition: (RowColumn) -> Unit,
    onClickItem: (RowColumn, BaseItem) -> Unit,
    onLongClickItem: (RowColumn, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = row.title.getString()
    when (row) {
        is HomeRowLoadingState.Success -> {
            val upNext = row.isUpNext
            val shape = row.glassShape()
            val restoreRequester = remember { FocusRequester() }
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
                val requester = if (position.row == rowIndex && position.column == col) restoreRequester else null
                val onFocus = {
                    onItemFocus()
                    onFocusPosition(rc)
                }
                when {
                    item == null -> {
                        PlaceholderTile(shape, Modifier, reserveCaption = true)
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
            // When coming back to Home, focus returns to the tile the user left.
            LaunchedEffect(Unit) {
                if (position.row == rowIndex) restoreRequester.tryRequestFocus()
            }
        }

        is HomeRowLoadingState.Error -> {
            Column(modifier.padding(start = GlassLayout.SAFE_X.ap, bottom = GlassLayout.SHELF_BOTTOM.ap)) {
                Text(title, style = GlassType.Callout.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = GlassColors.LabelSecondary)
                Text(
                    text = row.localizedMessage,
                    style = GlassType.Caption1,
                    color = GlassColors.LabelTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 14.ap),
                )
            }
        }

        else -> {
            // Loading: a shelf of placeholders so the page doesn't jump when it arrives.
            Column(modifier.fillMaxWidth().padding(bottom = GlassLayout.SHELF_BOTTOM.ap)) {
                Text(
                    title,
                    style = GlassType.Callout.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                    color = GlassColors.LabelSecondary,
                    modifier = Modifier.padding(start = GlassLayout.SAFE_X.ap, top = 20.ap, bottom = 14.ap),
                )
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.padding(start = GlassLayout.SAFE_X.ap),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(GlassLayout.TILE_GAP.ap),
                ) {
                    repeat(6) { PlaceholderTile(LockupShape.Poster, Modifier.width(LockupShape.Poster.w.ap)) }
                }
            }
        }
    }
}

