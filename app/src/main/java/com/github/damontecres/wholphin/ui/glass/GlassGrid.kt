@file:OptIn(ExperimentalFoundationApi::class)

package com.github.damontecres.wholphin.ui.glass

import android.view.KeyEvent
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.launch

/**
 * tvOS's vertical collection scrolling: the focused row moves to the middle of the screen (the top
 * rows stay put), on Apple's c 30 / k 150 spring.
 */
class CentreInViewSpec : BringIntoViewSpec {
    @Deprecated("Animation spec customization is no longer supported.")
    override val scrollAnimationSpec: AnimationSpec<Float> = GlassMotion.scroll()

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = offset + size / 2f - containerSize / 2f
}

/** Columns Apple uses for a shape across the 1760 px safe width with 40 px gaps. */
val LockupShape.gridColumns: Int
    get() =
        when (this) {
            LockupShape.Landscape -> 4
            LockupShape.LandscapeSmall -> 5
            LockupShape.LandscapeLarge -> 3
            else -> 6
        }

/** Space between the bottom of one row's caption area and the next row's tiles. */
private fun LockupShape.rowGap(): Int =
    when (this) {
        LockupShape.Poster, LockupShape.Square -> 55
        LockupShape.Person -> 48
        else -> 50
    }

/**
 * A tvOS grid of lockups: [shape]'s column count across the safe area, the focused row centred,
 * the top row kept clear of the tab bar ([LocalGlassTopInset]). Keeps the focused index for
 * coming back ([gridFocusRequester] lands on it), plays with the remote's Play key, and jumps to a
 * letter when one is typed on a keyboard remote. With no items it shows Apple's empty state
 * ([emptyText] over [emptyMessage]) and leaves focus where it is.
 *
 * A move only recomposes the two tiles whose focus target changes, not the grid.
 */
@Composable
fun <T> GlassGrid(
    items: List<T?>,
    shape: LockupShape,
    gridFocusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    initialPosition: Int = 0,
    columns: Int = shape.gridColumns,
    onPlay: ((Int, T) -> Unit)? = null,
    letterPosition: (suspend (Char) -> Int)? = null,
    positionCallback: ((columns: Int, position: Int) -> Unit)? = null,
    emptyText: String = "Nothing Here Yet",
    emptyMessage: String? = null,
    sections: Map<Int, String> = emptyMap(),
    tile: @Composable (index: Int, item: T?, focusRequester: FocusRequester?, onFocus: () -> Unit) -> Unit,
) {
    // Glassfin: headings across the grid before some items (Collections' "Directors").
    // Item indices stay the callers'; only the grid's own positions count the headings in.
    fun gridIndex(index: Int) = index + sections.keys.count { it <= index }
    val topInset = LocalGlassTopInset.current
    val start = remember(initialPosition, items.size) { initialPosition.coerceIn(0, (items.size - 1).coerceAtLeast(0)) }
    var focusedIndex by rememberSaveable { mutableIntStateOf(start) }
    // Read once for the first scroll position; the grid doesn't recompose when it changes.
    val gridState =
        rememberLazyGridState(
            initialFirstVisibleItemIndex = Snapshot.withoutReadObservation { (gridIndex(focusedIndex) - columns).coerceAtLeast(0) },
        )
    val scope = rememberCoroutineScope()
    val restoreFocus = remember { FocusRequester() }
    val spec = remember { CentreInViewSpec() }
    val chrome = com.github.damontecres.wholphin.ui.glass.nav.LocalGlassChrome.current
    androidx.compose.runtime.LaunchedEffect(gridState) {
        androidx.compose.runtime
            .snapshotFlow { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 8 }
            .collect { chrome.scrolled = it }
    }

    if (items.isEmpty()) {
        GlassEmptyState(title = emptyText, message = emptyMessage, modifier = modifier, takeFocus = false)
        return
    }

    fun jumpTo(index: Int) {
        if (index !in items.indices) return
        scope.launch {
            gridState.scrollToItem((gridIndex(index) - columns).coerceAtLeast(0))
            focusedIndex = index
            // The tile at the new index takes the requester on the next composition.
            androidx.compose.runtime.withFrameNanos { }
            restoreFocus.tryRequestFocus()
        }
    }

    CompositionLocalProvider(LocalBringIntoViewSpec provides spec) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(GlassLayout.TILE_GAP.ap),
            verticalArrangement = Arrangement.spacedBy(shape.rowGap().ap),
            contentPadding =
                PaddingValues(
                    start = GlassLayout.SAFE_X.ap,
                    end = GlassLayout.SAFE_X.ap,
                    top = topInset + 24.ap,
                    bottom = 300.ap,
                ),
            modifier =
                modifier
                    .fillMaxSize()
                    .onKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyUp) return@onKeyEvent false
                        val code = ev.key.nativeKeyCode
                        // Read here, at the key press, so composition never subscribes to it.
                        val focused = focusedIndex
                        when {
                            onPlay != null && (code == KeyEvent.KEYCODE_MEDIA_PLAY || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) -> {
                                items.getOrNull(focused)?.let { onPlay(focused, it) }
                                true
                            }

                            letterPosition != null && code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> {
                                val letter = ev.nativeKeyEvent.unicodeChar.toChar()
                                scope.launch {
                                    val pos = letterPosition(letter)
                                    if (pos >= 0) jumpTo(pos)
                                }
                                true
                            }

                            ev.key == Key.Back && focused >= columns -> {
                                // Back from deep in the grid goes to the top first, as Wholphin did.
                                jumpTo(0)
                                true
                            }

                            else -> {
                                false
                            }
                        }
                    }.focusRequester(gridFocusRequester)
                    .focusRestorer(restoreFocus)
                    .focusGroup(),
        ) {
            for (index in items.indices) {
                sections[index]?.let { heading ->
                    item(key = "section-$index", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, contentType = "section") {
                        androidx.compose.foundation.text.BasicText(
                            text = heading,
                            style = GlassType.Callout.bold,
                            maxLines = 1,
                            color = { GlassColors.LabelSecondary },
                            modifier = Modifier.padding(top = GlassLayout.SHELF_HEADER_TOP.ap),
                        )
                    }
                }
                item(contentType = "tile") {
                val item = items[index]
                // Changes only for the tile focus leaves and the one it reaches.
                val isTarget by remember(index) { derivedStateOf { index == focusedIndex } }
                tile(
                    index,
                    item,
                    if (isTarget) restoreFocus else null,
                ) {
                    focusedIndex = index
                    positionCallback?.invoke(columns, index)
                }
                }
            }
        }
    }
}
