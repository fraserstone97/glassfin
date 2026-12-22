package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.min

/** How a control's resting body is drawn. */
enum class GlassStyle {
    /** tvOS 26 Liquid Glass (Glass Home's material): for controls over art. */
    Glass,

    /** The same glass on an already-dark glass panel (sidebar, menus). */
    GlassDark,

    /** Buttons over a page's art, as the Apple TV app's: near-black, see-through and set into the picture. */
    Inset,

    /** The player's controls over video: tvOS's smoky dark glass with a fine light edge. */
    Player,

    /** Apple's default button: white 10 %. */
    Plain,

    /** Nothing at rest (menu rows, keyboard keys); only the focused plate shows. */
    Clear,
}

/**
 * Draws a control body that grows [growPx] (Apple px, both ways) as [state] gains focus, turning
 * from its resting style to a white 90 % plate, with Apple's button shadow (0, 20) blur 25 at
 * 40 % faded in with focus. The content isn't scaled: only the platter grows, as Apple's does.
 */
fun Modifier.glassBody(
    state: GlassFocusState,
    style: GlassStyle,
    radiusPx: Float,
    growPx: Float = 8f,
    plateColor: Color = GlassColors.ButtonFocused,
    pressDepth: Float = 0.5f,
    shadow: Boolean = true,
    selected: Boolean = false,
    selectedColor: Color = Color.White.copy(alpha = 0.25f),
): Modifier =
    this.drawWithCache {
        // Real px per Apple px.
        val px = density / 2f
        val r = radiusPx * px
        val glass =
            when (style) {
                GlassStyle.Glass -> GlassPaint(size, r, GlassWeight.Control, 1.5f * px)
                GlassStyle.GlassDark -> GlassPaint(size, r, GlassWeight.ControlDark, 1.5f * px)
                else -> null
            }
        // Dark glass: its fill and its edge. Set in, the light falls the other way: darkest under
        // the top edge, with the bottom edge catching it.
        val dark =
            when (style) {
                GlassStyle.Player -> verticalFade(size, PlayerGlass, PlayerGlass) to verticalFade(size, Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.16f))
                GlassStyle.Inset -> verticalFade(size, InsetTop, InsetBottom) to verticalFade(size, Color.White.copy(alpha = 0.15f), Color.White.copy(alpha = 0.28f))
                else -> null
            }
        onDrawWithContent {
            val p = 1f - pressDepth * state.press
            val g = state.focus * p * p
            val grow = growPx * px * g / 2f
            val w = size.width + 2 * grow
            val h = size.height + 2 * grow
            val rr = min(r + grow, min(w, h) / 2f)
            if (shadow && state.focus > 0f) {
                translate(-grow, -grow) {
                    val full = growPx * px
                    drawSoftShadow(
                        rr,
                        25f * px,
                        20f * px,
                        0.40f * state.focus,
                        Size(w, h),
                        // Made once at the fully grown size, stretched while it grows.
                        cacheSize = Size(size.width + full, size.height + full),
                        cacheRadius = min(r + full / 2f, min(size.width + full, size.height + full) / 2f),
                    )
                }
            }
            when (style) {
                GlassStyle.Glass, GlassStyle.GlassDark -> {
                    // The resting glass fades out under the growing white plate.
                    if (state.focus < 1f) glass?.draw(this, plate = 0f, bodyAlpha = 1f - state.focus)
                    if (state.focus > 0f) {
                        drawRoundRect(
                            plateColor,
                            Offset(-grow, -grow),
                            Size(w, h),
                            CornerRadius(rr),
                            alpha = state.focus,
                        )
                    }
                }

                GlassStyle.Player, GlassStyle.Inset -> {
                    if (dark != null && state.focus < 1f) {
                        val rest = 1f - state.focus
                        val line = 1.5f * px
                        drawRoundRect(dark.first, Offset.Zero, size, CornerRadius(r), alpha = rest)
                        drawRoundRect(
                            dark.second,
                            Offset(line / 2f, line / 2f),
                            Size(size.width - line, size.height - line),
                            CornerRadius(r - line / 2f),
                            alpha = rest,
                            style = Stroke(line),
                        )
                    }
                    if (state.focus > 0f) {
                        drawRoundRect(plateColor, Offset(-grow, -grow), Size(w, h), CornerRadius(rr), alpha = state.focus)
                    }
                }

                GlassStyle.Plain -> {
                    drawRoundRect(
                        GlassColors.ButtonIdle,
                        Offset(-grow, -grow),
                        Size(w, h),
                        CornerRadius(rr),
                        alpha = 1f - state.focus,
                    )
                    if (state.focus > 0f) {
                        drawRoundRect(plateColor, Offset(-grow, -grow), Size(w, h), CornerRadius(rr), alpha = state.focus)
                    }
                }

                GlassStyle.Clear -> {
                    if (selected && state.focus < 1f) {
                        drawRoundRect(selectedColor, Offset(-grow, -grow), Size(w, h), CornerRadius(rr), alpha = 1f - state.focus)
                    }
                    if (state.focus > 0f) {
                        drawRoundRect(plateColor, Offset(-grow, -grow), Size(w, h), CornerRadius(rr), alpha = state.focus)
                    }
                }
            }
            drawContent()
        }
    }

/** The player's buttons at rest, matched to an Apple TV: dark enough to read over any picture. */
private val PlayerGlass = Color(0xFF26282B).copy(alpha = 0.70f)

/** The Apple TV app's buttons over art at rest. */
private val InsetTop = Color(0xFF0E0F11).copy(alpha = 0.76f)
private val InsetBottom = Color(0xFF1B1C1F).copy(alpha = 0.64f)

private fun verticalFade(
    size: Size,
    top: Color,
    bottom: Color,
): Brush = Brush.verticalGradient(listOf(top, bottom), startY = 0f, endY = size.height)

/** Text and glyph colour on a control: white at rest, black on the focused plate. */
fun GlassFocusState.contentColor(
    rest: Color = Color.White,
    focused: Color = Color.Black,
): Color = lerpColor(rest, focused, focus)

/**
 * A tvOS pill button: 66 px tall (Regular), full round ends, Body 29 Semibold, icon 12 px from
 * the text. Grows +8 px on focus (75 ms in, 150 ms out) and turns white.
 */
@Composable
fun GlassButton(
    text: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null,
    style: GlassStyle = GlassStyle.Glass,
    heightPx: Int = 66,
    textStyle: TextStyle = GlassType.Body.semibold,
    sidePaddingPx: Int = 34,
    onLongClick: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    enabled: Boolean = true,
    description: String? = text,
    state: GlassFocusState = remember { GlassFocusState() },
) {
    val iconPainter = painter ?: icon?.let { rememberVectorPainter(it) }
    val iconSize = (heightPx * 0.42f).toInt()
    Box(
        modifier =
            modifier
                .height(heightPx.ap)
                .defaultMinSize(minWidth = heightPx.ap)
                .semantics {
                    role = Role.Button
                    description?.let { contentDescription = it }
                    onClick { onClick(); true }
                }.glassPress(state, onClick, onLongClick, enabled)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS, onFocus = onFocus)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .focusable(enabled)
                .glassBody(state, style, heightPx / 2f),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = (if (text == null) 0 else sidePaddingPx).ap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.ap),
        ) {
            if (iconPainter != null) {
                GlyphImage(iconPainter, iconSize, state)
            }
            if (text != null) {
                BasicText(
                    text = text,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = { state.contentColor() },
                )
            }
        }
    }
}

/** A round icon button (64 px on product pages, 70 px in the player). */
@Composable
fun GlassCircleButton(
    icon: ImageVector?,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    painter: Painter? = null,
    sizePx: Int = 64,
    style: GlassStyle = GlassStyle.Glass,
    onLongClick: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
    focusRequester: FocusRequester? = null,
    state: GlassFocusState = remember { GlassFocusState() },
) {
    val iconPainter = painter ?: icon?.let { rememberVectorPainter(it) }
    Box(
        modifier =
            modifier
                .size(sizePx.ap)
                .semantics {
                    role = Role.Button
                    contentDescription = description
                    onClick { onClick(); true }
                }.glassPress(state, onClick, onLongClick)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS, onFocus = onFocus)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .focusable()
                .glassBody(state, style, sizePx / 2f),
        contentAlignment = Alignment.Center,
    ) {
        if (iconPainter != null) GlyphImage(iconPainter, (sizePx * 0.44f).toInt(), state)
    }
}

/** An icon whose tint follows the control's focus (white → black) without recomposing. */
@Composable
fun GlyphImage(
    painter: Painter,
    sizePx: Int,
    state: GlassFocusState,
    rest: Color = Color.White,
    focused: Color = Color.Black,
) {
    Box(
        modifier =
            Modifier
                .size(sizePx.ap)
                .drawWithCache {
                    onDrawBehind {
                        with(painter) {
                            draw(size, colorFilter = ColorFilter.tint(lerpColor(rest, focused, state.focus)))
                        }
                    }
                },
    )
}

