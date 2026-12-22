package com.github.damontecres.wholphin.ui.glass

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.github.damontecres.wholphin.ui.glass.nav.PILL_H
import com.github.damontecres.wholphin.ui.glass.nav.PILL_Y
import com.github.damontecres.wholphin.ui.glass.nav.SIDEBAR_FROSTED_TINT
import com.github.damontecres.wholphin.ui.glass.nav.SidebarGrey
import kotlinx.coroutines.delay

/** Height of the tab bar capsule: the sidebar pill's, which it sits level with. */
const val TAB_BAR_H = PILL_H.toInt()

/** Top of the tab bar, as the pill's. */
const val TAB_BAR_Y = PILL_Y.toInt()

/** Where a page's content starts under the tab bar. */
const val TAB_BAR_CONTENT_TOP = TAB_BAR_Y + TAB_BAR_H + 27

/** The space round a tab's plate, as round the pill's icon badge. */
private const val TAB_INSET = 6
private const val TAB_ITEM_H = TAB_BAR_H - 2 * TAB_INSET

/** The height of a tab on its own, outside the bar (seasons, search suggestions). */
private const val LOOSE_TAB_H = 49

/** tvOS moves the selection to a focused tab after a short dwell, so passing over tabs is cheap. */
private const val TAB_SELECT_DELAY_MS = 260L

/**
 * Space a page should leave at its top for chrome drawn over it (the tab bar), so its first row
 * isn't hidden under the bar. Zero on pages without a bar.
 */
val LocalGlassTopInset = compositionLocalOf<Dp> { 0.ap }

/**
 * Whether the page's tab bar holds focus. Content that would grab focus as it loads (a grid's
 * first tile) leaves it on the bar instead, as tvOS keeps focus on the tab you moved to.
 */
val LocalGlassTabBarFocused = compositionLocalOf<() -> Boolean> { { false } }

/**
 * The tvOS 26 top tab bar: a capsule centred at the top, level with the sidebar pill and of the
 * same smoky glass. The focused tab turns into a white plate with black text; the selected one
 * keeps a faint plate, like the pill's icon badge, when focus is elsewhere. Selection follows focus
 * after a short dwell, as on tvOS; entering the bar from below lands on the selected tab. [onDown]
 * takes Down to the page (pages scroll under the bar, so focus search can't see them as below it).
 */
@Composable
fun GlassTabBar(
    titles: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    focusRequesters: List<FocusRequester> = remember(titles.size) { List(titles.size) { FocusRequester() } },
    onFocusChange: (Boolean) -> Unit = {},
    onDown: (() -> Boolean)? = null,
) {
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    var pending by remember { mutableIntStateOf(-1) }
    LaunchedEffect(pending) {
        val p = pending
        if (p >= 0 && p != currentSelected) {
            delay(TAB_SELECT_DELAY_MS)
            currentOnSelect(p)
        }
    }
    Row(
        modifier =
            modifier
                .height(TAB_BAR_H.ap)
                .drawWithCache {
                    val px = density / 2f
                    val r = size.height / 2f
                    val glass = GlassPaint(size, r, GlassWeight.Dark, 2f * px)
                    onDrawBehind {
                        drawRoundRect(SidebarGrey.copy(alpha = SIDEBAR_FROSTED_TINT), cornerRadius = CornerRadius(r))
                        glass.draw(this)
                    }
                }.padding(TAB_INSET.ap)
                .onFocusChanged { onFocusChange(it.hasFocus) }
                .onKeyEvent {
                    onDown != null && it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown && onDown()
                }
                .focusProperties {
                    onEnter = {
                        val index =
                            when (requestedFocusDirection) {
                                FocusDirection.Left -> titles.lastIndex
                                FocusDirection.Right -> 0
                                else -> currentSelected
                            }.coerceIn(0, titles.lastIndex.coerceAtLeast(0))
                        focusRequesters.getOrNull(index)?.requestFocus()
                    }
                }.focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.ap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        titles.forEachIndexed { index, title ->
            GlassTab(
                title = title,
                selected = index == selected,
                onFocus = { pending = index },
                onClick = {
                    pending = -1
                    currentOnSelect(index)
                },
                focusRequester = focusRequesters[index],
                inBar = true,
            )
        }
    }
}

@Composable
internal fun GlassTab(
    title: String,
    selected: Boolean,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    inBar: Boolean = false,
) {
    val state = remember { GlassFocusState() }
    val height = if (inBar) TAB_ITEM_H else LOOSE_TAB_H
    Box(
        modifier =
            Modifier
                .height(height.ap)
                .semantics {
                    role = Role.Tab
                    this.selected = selected
                    contentDescription = title
                    onClick {
                        onClick()
                        true
                    }
                }.glassPress(state, onClick, null)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS, onFocus = onFocus)
                .focusRequester(focusRequester)
                .focusable()
                .glassBody(
                    state = state,
                    style = GlassStyle.Clear,
                    radiusPx = height / 2f,
                    growPx = 6f,
                    plateColor = if (inBar) GlassColors.ButtonFocused else Color.White,
                    shadow = false,
                    selected = selected,
                    selectedColor = Color.White.copy(alpha = if (inBar) 0.22f else 0.16f),
                ).padding(horizontal = 26.ap),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = title,
            style = if (inBar) GlassType.Body.bold else GlassType.Body.semibold,
            maxLines = 1,
            color = {
                state.contentColor(rest = if (selected) GlassColors.Label else Color.White.copy(alpha = 0.6f))
            },
        )
    }
}

/**
 * Fades chrome (the tab bar) away while the page below is scrolled, back in when [visible]. Apple
 * slides its bar up with the content; a fade keeps the page from reflowing under it.
 */
@Composable
fun Modifier.chromeVisibility(visible: Boolean): Modifier {
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(if (visible) 200 else 150), label = "chrome")
    // Each thing drawn fades on its own rather than through an offscreen copy of the bar.
    return this.graphicsLayer {
        this.alpha = alpha
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}
