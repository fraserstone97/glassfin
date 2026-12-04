@file:OptIn(ExperimentalFoundationApi::class)

package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.launch

/**
 * Apple's "keep in view" row behaviour: focus walks freely across the visible tiles and the row
 * scrolls only when the next tile would cross the padded edge, and then just enough to show it.
 * The scroll runs on Apple's c 30 / k 150 spring. [edgePx] is in real px.
 */
class KeepInViewSpec(
    private val edgePx: Float,
) : BringIntoViewSpec {
    @Deprecated("Animation spec customization is no longer supported.")
    override val scrollAnimationSpec: AnimationSpec<Float> = GlassMotion.scroll()

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float {
        val leading = edgePx
        val trailing = containerSize - edgePx
        return when {
            size > trailing - leading -> offset - leading
            offset < leading -> offset - leading
            offset + size > trailing -> offset + size - trailing
            else -> 0f
        }
    }
}

/** For containers whose scrolling Glassfin drives itself (Home's vertical canvas). */
object NoBringIntoViewSpec : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = 0f
}

/**
 * Lays the content out taller by [top] and [bottom] but reports only the middle, so a row can
 * keep room inside itself for focus growth and shadows (nothing clipped mid-animation) without
 * changing Apple's spacing between shelves.
 */
fun Modifier.bleed(
    top: Dp,
    bottom: Dp,
): Modifier =
    this.layout { measurable, constraints ->
        val t = top.roundToPx()
        val b = bottom.roundToPx()
        val c =
            constraints.copy(
                minHeight = constraints.minHeight + t + b,
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + t + b else constraints.maxHeight,
            )
        val p = measurable.measure(c)
        layout(p.width, (p.height - t - b).coerceAtLeast(0)) { p.place(0, -t) }
    }

/** Room kept around row tiles for focus growth and shadows, in Apple px. */
const val ROW_BLEED_TOP = 60
const val ROW_BLEED_BOTTOM = 130

/**
 * A shelf: Apple's header (31 Bold, 50 % white turning white while the shelf holds focus, rising
 * by half the tile growth when the focused tile sits under it) over a keep-in-view row.
 */
/**
 * When a page provides this, a shelf hangs it on its last-focused tile so the page can put focus
 * straight back there after navigating away and back (the row's own restorer forgets by then).
 */
val LocalShelfRestore = androidx.compose.runtime.staticCompositionLocalOf<FocusRequester?> { null }

@Composable
fun <T> GlassShelf(
    title: String?,
    items: List<T>,
    shape: LockupShape,
    modifier: Modifier = Modifier,
    key: ((Int, T) -> Any)? = null,
    rowState: LazyListState = rememberLazyListState(),
    focusRequester: FocusRequester? = null,
    onShelfFocus: ((Boolean) -> Unit)? = null,
    gapPx: Int = GlassLayout.TILE_GAP,
    titleTrailing: (@Composable () -> Unit)? = null,
    itemContent: @Composable (index: Int, item: T, onItemFocus: () -> Unit) -> Unit,
) {
    val density = LocalDensity.current
    val edge = with(density) { GlassLayout.SAFE_X.ap.toPx() }
    val keepInView = remember(edge) { KeepInViewSpec(edge) }
    val titleTint = remember { Animatable(0f) }
    val titleRise = remember { Animatable(0f) }
    var hasFocus by remember { mutableStateOf(false) }
    var focusedIndex by remember { mutableIntStateOf(-1) }
    var titleWidthPx by remember { mutableIntStateOf(0) }
    // The tile last focused, kept across leaving the page, so coming back lands on it.
    var savedIndex by rememberSaveable { mutableIntStateOf(-1) }
    val restoreTile = LocalShelfRestore.current ?: remember { FocusRequester() }
    val savedVisible by remember {
        derivedStateOf { savedIndex >= 0 && rowState.layoutInfo.visibleItemsInfo.any { it.index == savedIndex } }
    }
    val px = density.density / 2f

    LaunchedEffect(hasFocus) {
        titleTint.animateTo(
            if (hasFocus) 1f else 0f,
            if (hasFocus) GlassMotion.focusIn() else GlassMotion.focusOut(),
        )
    }
    LaunchedEffect(focusedIndex, hasFocus) {
        // Rise when the focused tile will sit under the title once the row has scrolled.
        val overlap =
            hasFocus && focusedIndex >= 0 &&
                run {
                    val info = rowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == focusedIndex }
                    val left = info?.offset?.toFloat()?.coerceAtLeast(edge) ?: edge
                    left < edge + titleWidthPx
                }
        titleRise.animateTo(
            if (overlap) 1f else 0f,
            if (overlap) tween(GlassMotion.FOCUS_IN_MS, easing = GlassMotion.EaseIn) else tween(GlassMotion.FOCUS_OUT_MS, easing = GlassMotion.EaseOut),
        )
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .onFocusChanged {
                    if (it.hasFocus != hasFocus) {
                        hasFocus = it.hasFocus
                        onShelfFocus?.invoke(it.hasFocus)
                    }
                },
    ) {
        if (title != null) {
            Box(
                modifier =
                    Modifier
                        .padding(
                            start = GlassLayout.SAFE_X.ap,
                            top = GlassLayout.SHELF_HEADER_TOP.ap,
                            bottom = GlassLayout.SHELF_HEADER_BOTTOM.ap,
                        ).graphicsLayer {
                            translationY = -shape.halfHeightGrowth * titleRise.value * px
                        },
            ) {
                BasicText(
                    text = title,
                    style = GlassType.Callout.bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = { lerpColor(GlassColors.LabelSecondary, GlassColors.Label, titleTint.value) },
                    modifier = Modifier.onSizeChanged { titleWidthPx = it.width },
                )
            }
        }
        titleTrailing?.invoke()
        CompositionLocalProvider(LocalBringIntoViewSpec provides keepInView) {
            LazyRow(
                state = rowState,
                contentPadding =
                    PaddingValues(
                        start = GlassLayout.SAFE_X.ap,
                        end = GlassLayout.SAFE_X.ap,
                        top = ROW_BLEED_TOP.ap,
                        bottom = ROW_BLEED_BOTTOM.ap,
                    ),
                horizontalArrangement = Arrangement.spacedBy(gapPx.ap),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .bleed(ROW_BLEED_TOP.ap, ROW_BLEED_BOTTOM.ap)
                        .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                        .focusRestorer(if (savedVisible) restoreTile else FocusRequester.Default),
            ) {
                itemsIndexed(items, key = key?.let { k -> { i: Int, item: T -> k(i, item) } }) { index, item ->
                    Box(if (index == savedIndex) Modifier.focusRequester(restoreTile) else Modifier) {
                        itemContent(index, item) {
                            focusedIndex = index
                            savedIndex = index
                        }
                    }
                }
            }
        }
    }
}

/** Launch helper used by pages that drive their own vertical scroll. */
fun kotlinx.coroutines.CoroutineScope.launchAfterFrames(
    frames: Int,
    block: suspend () -> Unit,
) = launch {
    repeat(frames) { androidx.compose.runtime.withFrameNanos { } }
    block()
}
