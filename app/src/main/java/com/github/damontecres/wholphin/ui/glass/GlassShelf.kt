@file:OptIn(ExperimentalFoundationApi::class)

package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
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
    ): Float = keepInViewDistance(offset, size, containerSize, edgePx)
}

/**
 * How far a row has to scroll so a tile whose leading edge is [offset] px from the row's start,
 * [size] px long, sits inside the row's [edgePx] padded edges: nothing while it already does,
 * otherwise just enough to bring it in. A tile wider than the space between the edges lines up
 * with the leading edge.
 */
internal fun keepInViewDistance(
    offset: Float,
    size: Float,
    containerSize: Float,
    edgePx: Float,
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
 * changing Apple's spacing between shelves. Equal values give an equal modifier, so recomposing
 * the row doesn't measure it again.
 */
fun Modifier.bleed(
    top: Dp,
    bottom: Dp,
): Modifier = this then BleedElement(top, bottom)

private data class BleedElement(
    val top: Dp,
    val bottom: Dp,
) : ModifierNodeElement<BleedNode>() {
    override fun create() = BleedNode(top, bottom)

    override fun update(node: BleedNode) {
        node.top = top
        node.bottom = bottom
    }
}

private class BleedNode(
    var top: Dp,
    var bottom: Dp,
) : Modifier.Node(),
    LayoutModifierNode {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val t = top.roundToPx()
        val b = bottom.roundToPx()
        val c =
            constraints.copy(
                minHeight = constraints.minHeight + t + b,
                maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + t + b else constraints.maxHeight,
            )
        val p = measurable.measure(c)
        return layout(p.width, (p.height - t - b).coerceAtLeast(0)) { p.place(0, -t) }
    }
}

/** Room kept around row tiles for focus growth and shadows, in Apple px. */
const val ROW_BLEED_TOP = 60
const val ROW_BLEED_BOTTOM = 130

/**
 * When a page provides this, a shelf hangs it on its last-focused tile so the page can put focus
 * straight back there after navigating away and back (the row's own restorer forgets by then).
 */
val LocalShelfRestore = androidx.compose.runtime.staticCompositionLocalOf<FocusRequester?> { null }

/**
 * A shelf: Apple's header (31 Bold, 50 % white turning white while the shelf holds focus, rising
 * by half the tile growth when the focused tile sits under it) over a keep-in-view row that
 * scrolls on Apple's spring.
 *
 * A focus move inside the row recomposes only the tiles whose focus changed: the header's
 * animations follow focus from effects, not from composition.
 */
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
    val gap = with(density) { gapPx.ap.toPx() }
    val keepInView = remember(edge) { KeepInViewSpec(edge) }
    val scope = rememberCoroutineScope()
    val rowSpring = remember(rowState) { ShelfSpring(rowState, scope) }
    // Switch "shelfspring" off (GLASS_DEBUG) to go back to the lazy row's own scrolling.
    val useSpring = !GlassDebug.skip("shelfspring")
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

    LaunchedEffect(Unit) {
        snapshotFlow { hasFocus }.collectLatest { focused ->
            titleTint.settleTo(
                if (focused) 1f else 0f,
                if (focused) GlassMotion.focusIn() else GlassMotion.focusOut(),
            )
        }
    }
    LaunchedEffect(rowState) {
        snapshotFlow { focusedIndex to hasFocus }.collectLatest { (index, focused) ->
            // Rise when the focused tile will sit under the title once the row has scrolled.
            val overlap =
                focused && index >= 0 &&
                    run {
                        val info = rowState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                        val left = info?.offset?.toFloat()?.coerceAtLeast(edge) ?: edge
                        left < edge + titleWidthPx
                    }
            titleRise.settleTo(
                if (overlap) 1f else 0f,
                if (overlap) tween(GlassMotion.FOCUS_IN_MS, easing = GlassMotion.EaseIn) else tween(GlassMotion.FOCUS_OUT_MS, easing = GlassMotion.EaseOut),
            )
        }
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
        // With the spring on, the row ignores bring-into-view requests and [ShelfSpring] scrolls it.
        CompositionLocalProvider(LocalBringIntoViewSpec provides if (useSpring) NoBringIntoViewSpec else keepInView) {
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
                    // Only the tiles gaining and losing the saved mark recompose when it moves.
                    val isSaved by remember(index) { derivedStateOf { index == savedIndex } }
                    Box(if (isSaved) Modifier.focusRequester(restoreTile) else Modifier) {
                        itemContent(index, item) {
                            focusedIndex = index
                            savedIndex = index
                            if (useSpring) rowSpring.bringIntoView(index, edge, gap)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Animates to [target] unless already resting there, so a shelf's header doesn't run a full
 * tween from 0 to 0 when the shelf first appears.
 */
private suspend fun Animatable<Float, *>.settleTo(
    target: Float,
    spec: AnimationSpec<Float>,
) {
    if (value != target || isRunning) animateTo(target, spec)
}

/** Held arrows: a stiffer spring so the row keeps up and the focused tile stays on screen. */
private val HeldRowSpring = spring<Float>(dampingRatio = 1f, stiffness = 1500f)

/**
 * Scrolls a shelf's row itself on Apple's c 30 / k 150 spring, as tvOS does; the lazy row's own
 * bring-into-view animation always runs a much stiffer spring. Every focus move retargets one
 * animation and hands it the speed it already has, so presses in quick succession blend into
 * one movement instead of each starting from rest.
 */
private class ShelfSpring(
    private val rowState: LazyListState,
    private val scope: CoroutineScope,
) {
    /** Total distance scrolled by this spring, in px; only differences are ever used. */
    private val anim = Animatable(0f)

    /** Scrolls just enough to keep tile [index] inside the row's [edgePx] padded edges. */
    fun bringIntoView(
        index: Int,
        edgePx: Float,
        gapPx: Float,
    ) {
        scope.launch {
            val info = rowState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return@launch
            val tile = visible.firstOrNull { it.index == index }
            val offset: Float
            val size: Float
            if (tile != null) {
                offset = tile.offset.toFloat()
                size = tile.size.toFloat()
            } else {
                // Focus can reach a tile just past the laid-out ones: place it by the row's
                // regular spacing from the nearest one.
                val near = if (index > visible.last().index) visible.last() else visible.first()
                offset = near.offset + (index - near.index) * (near.size + gapPx)
                size = near.size.toFloat()
            }
            // Judge the tile where it will be once the scroll already under way has finished.
            val target = if (anim.isRunning) anim.targetValue else anim.value
            val pending = target - anim.value
            val start = offset - info.viewportStartOffset - pending
            val distance = keepInViewDistance(start, size, info.viewportSize.width.toFloat(), edgePx)
            if (distance == 0f) return@launch
            // Taken before the scroll below cancels the running animation, which zeroes it.
            val velocity = anim.velocity
            val spec = if (GlassInput.repeating) HeldRowSpring else GlassMotion.scroll()
            rowState.scroll {
                var last = anim.value
                anim.animateTo(target + distance, spec, initialVelocity = velocity) {
                    scrollBy(value - last)
                    last = value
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
