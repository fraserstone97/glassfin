package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.getValue
import android.view.Gravity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/**
 * The Apple TV app's context menu ("FloatingMenu"): 454 wide, at most 600 tall, radius 54, 21 px
 * inside, 66 px pill rows 4 px apart. The focused row is grey 92 % (#EBEBEB) with dark text.
 */
object MenuLayout {
    const val W = 454
    const val MAX_H = 600
    const val RADIUS = 54
    const val PAD = 21
    const val ROW_H = 66
    const val ROW_GAP = 4

    /** Opens from 0.35 with a fade over 380 ms ease-out. */
    const val OPEN_MS = 380
    const val OPEN_SCALE = 0.35f
}

val MenuPlate = Color(0xFFEBEBEB)
private val MenuBackground = Color(0xFF1E1E1E).copy(alpha = 0.9f)

/**
 * With the frosted page under it the panel's tint drops to this, so the page's colour comes
 * through as tvOS's menus let it (white text still reads on a white poster's blur).
 */
private const val FROSTED_TINT = 0.6f
private val MenuInk = Color(0xFF1C1C1E)

/**
 * The menu's panel: rgb(30, 30, 30) at 90 % under Glass Home's dark glass (no live blur), shadow
 * black 30 % with radius 30 and offset (0, 10). Opens out of [origin] (the edge nearest the
 * control that opened it).
 */
@Composable
fun GlassMenuPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    widthPx: Int = MenuLayout.W,
    maxHeightPx: Int = MenuLayout.MAX_H,
    origin: TransformOrigin = TransformOrigin(0.5f, 1f),
    listState: LazyListState = rememberLazyListState(),
    /** Overrides [origin] when the panel's place is only known once it's laid out. */
    originOf: (() -> TransformOrigin)? = null,
    content: LazyListScope.() -> Unit,
) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(MenuLayout.OPEN_MS, easing = GlassMotion.EaseOut)) }
    // Where it sits once open, measured outside the opening scale.
    var at by remember { mutableStateOf(Offset.Zero) }
    Column(
        modifier =
            modifier
                .onGloballyPositioned { at = it.positionInWindow() }
                .graphicsLayer {
                    val s = MenuLayout.OPEN_SCALE + (1f - MenuLayout.OPEN_SCALE) * open.value
                    scaleX = s
                    scaleY = s
                    alpha = open.value
                    transformOrigin = originOf?.invoke() ?: origin
                }.width(widthPx.ap)
                .heightIn(max = maxHeightPx.ap)
                .glassPanel(MenuLayout.RADIUS, origin = { at })
                .padding(MenuLayout.PAD.ap),
    ) {
        if (title != null) {
            BasicText(
                text = title,
                style = GlassType.Caption1.semibold,
                color = { Color.White.copy(alpha = 0.6f) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 24.ap, top = 10.ap, bottom = 12.ap),
            )
        }
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(MenuLayout.ROW_GAP.ap),
            modifier = Modifier.weight(1f, fill = false),
            content = content,
        )
    }
}

/**
 * A menu row: a 66 px pill, clear at rest, grey-white when focused. [checked] adds the leading
 * checkmark column (null leaves it out); [subtitle] makes a two-line row with a grey value;
 * [chevron] marks a row that opens another menu.
 */
@Composable
fun GlassMenuRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    checked: Boolean? = null,
    chevron: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    focusRequester: FocusRequester? = null,
    onFocus: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    titleColor: Color? = null,
) {
    val state = remember { GlassFocusState() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.ap),
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MenuLayout.ROW_H.ap)
                .semantics {
                    role = Role.Button
                    contentDescription = listOfNotNull(title, subtitle).joinToString(", ")
                    onClick {
                        onClick()
                        true
                    }
                }.glassPress(state, onClick, onLongClick, enabled)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS, onFocus = onFocus)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .focusable(enabled)
                .glassBody(state, GlassStyle.Clear, MenuLayout.ROW_H / 2f, growPx = 0f, plateColor = MenuPlate, shadow = false)
                .padding(start = 22.ap, end = 26.ap, top = 9.ap, bottom = 9.ap),
    ) {
        if (checked != null) {
            Box(Modifier.width(30.ap), contentAlignment = Alignment.Center) {
                if (checked) MenuCheckmark(state)
            }
        }
        if (icon != null) GlyphImage(rememberVectorPainter(icon), 34, state, focused = MenuInk)
        Column(Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = GlassType.Callout,
                color = {
                    when {
                        !enabled -> GlassColors.LabelTertiary
                        titleColor != null -> lerpColor(titleColor, MenuInk, state.focus)
                        else -> lerpColor(Color.White, MenuInk, state.focus)
                    }
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                BasicText(
                    text = subtitle,
                    style = GlassType.Caption1.regular,
                    color = { lerpColor(Color.White.copy(alpha = 0.55f), MenuInk.copy(alpha = 0.6f), state.focus) },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (chevron) MenuChevron(state)
    }
}

/** A hairline between groups of rows. */
@Composable
fun GlassMenuSeparator() {
    Box(
        Modifier
            .padding(horizontal = 22.ap, vertical = 6.ap)
            .fillMaxWidth()
            .height(1.ap)
            .drawWithCache { onDrawBehind { drawRect(Color.White.copy(alpha = 0.14f)) } },
    )
}

@Composable
private fun MenuCheckmark(state: GlassFocusState) {
    Canvas(Modifier.size(26.ap, 22.ap)) {
        val w = size.width
        val h = size.height
        val p =
            Path().apply {
                moveTo(w * 0.08f, h * 0.55f)
                lineTo(w * 0.38f, h * 0.86f)
                lineTo(w * 0.92f, h * 0.12f)
            }
        drawPath(
            p,
            lerpColor(Color.White, MenuInk, state.focus),
            style = Stroke(width = 4f * density / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun MenuChevron(state: GlassFocusState) {
    Canvas(Modifier.size(12.ap, 22.ap)) {
        val w = size.width
        val h = size.height
        val p =
            Path().apply {
                moveTo(w * 0.2f, h * 0.12f)
                lineTo(w * 0.85f, h * 0.5f)
                lineTo(w * 0.2f, h * 0.88f)
            }
        drawPath(
            p,
            lerpColor(Color.White.copy(alpha = 0.45f), MenuInk.copy(alpha = 0.6f), state.focus),
            style = Stroke(width = 3.5f * density / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * A glass menu in its own window over playing video (no dimming), placed by [alignment] with
 * [padding] from the screen edges: the player's menus open just above their circle buttons.
 */
@Composable
fun GlassMenuDialog(
    onDismissRequest: () -> Unit,
    alignment: Alignment = Alignment.BottomEnd,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    dim: Float = 0f,
    frost: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window?.setDimAmount(dim)
            window?.setGravity(Gravity.FILL)
        }
        ProvideGlassFrost(frost) {
            Box(
                contentAlignment = alignment,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                content = content,
            )
        }
    }
}

/**
 * The menu's dark glass body for any dialog container (alerts, info sheets, pickers). In a dialog
 * that provides [LocalGlassFrost] the page behind shows through it, blurred; [origin] is the
 * panel's top left in the window when a scale animation above this would skew the measured one.
 */
fun Modifier.glassPanel(
    radiusPx: Int = MenuLayout.RADIUS,
    origin: (() -> Offset)? = null,
): Modifier =
    composed {
        val frost = LocalGlassFrost.current
        val frostIn by animateFloatAsState(if (frost != null) 1f else 0f, tween(220), label = "frost")
        var measured by remember { mutableStateOf(Offset.Zero) }
        this
            .then(if (frost != null && origin == null) Modifier.onGloballyPositioned { measured = it.positionInWindow() } else Modifier)
            .drawWithCache {
                val px = density / 2f
                val r = radiusPx * px
                val glass = GlassPaint(size, r, GlassWeight.Dark, 2f * px)
                onDrawBehind {
                    drawSoftShadow(r, 30f * px, 10f * px, 0.3f)
                    val f = if (frost == null || GlassDebug.skip("frost")) 0f else frostIn
                    if (f > 0f) frost?.draw(this, origin?.invoke() ?: measured, size, r, f)
                    val tint = MenuBackground.alpha + (FROSTED_TINT - MenuBackground.alpha) * f
                    drawRoundRect(MenuBackground.copy(alpha = tint), cornerRadius = CornerRadius(r))
                    glass.draw(this)
                }
            }
    }

/**
 * A menu row whose text comes as composables (Wholphin's dialog items): the content takes the
 * row's colour (white, dark on the focused plate) and Glassfin's Callout type.
 */
@Composable
fun GlassMenuSlotRow(
    onClick: () -> Unit,
    headline: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable BoxScope.() -> Unit)? = null,
    overline: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    focusRequester: FocusRequester? = null,
) {
    val state = remember { GlassFocusState() }
    val ink by androidx.compose.animation.animateColorAsState(
        when {
            !enabled -> GlassColors.LabelTertiary
            state.isFocused -> MenuInk
            else -> Color.White
        },
        tween(GlassMotion.BUTTON_IN_MS),
        label = "menuInk",
    )
    val secondary = ink.copy(alpha = ink.alpha * 0.6f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.ap),
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = MenuLayout.ROW_H.ap)
                .semantics { role = Role.Button }
                .glassPress(state, onClick, null, enabled)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS)
                .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                .focusable(enabled)
                .glassBody(state, GlassStyle.Clear, MenuLayout.ROW_H / 2f, growPx = 0f, plateColor = MenuPlate, shadow = false)
                .padding(start = 22.ap, end = 26.ap, top = 9.ap, bottom = 9.ap),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.tv.material3.LocalContentColor provides ink,
            androidx.tv.material3.LocalTextStyle provides GlassType.Callout.copy(color = ink),
        ) {
            if (leading != null) {
                Box(Modifier.width(34.ap), contentAlignment = Alignment.Center, content = leading)
            }
            Column(Modifier.weight(1f)) {
                if (overline != null) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.tv.material3.LocalContentColor provides secondary,
                        androidx.tv.material3.LocalTextStyle provides GlassType.Caption1.semibold.copy(color = secondary),
                        content = overline,
                    )
                }
                headline()
                if (supporting != null) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.tv.material3.LocalContentColor provides secondary,
                        androidx.tv.material3.LocalTextStyle provides GlassType.Caption1.regular.copy(color = secondary),
                        content = supporting,
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

/** A button in a [GlassAlert]. [destructive] shows its text in tvOS red. */
data class GlassAlertButton(
    val text: String,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
)

private val DestructiveRed = Color(0xFFFF453A)

/**
 * tvOS's alert: a centred dark glass panel (radius 54) over a 30 % dim, title, message and
 * full-width pill buttons stacked. Content scales 0.5 → 1 and fades in over 250 ms (linear).
 */
@Composable
fun GlassAlert(
    onDismissRequest: () -> Unit,
    title: String,
    buttons: List<GlassAlertButton>,
    message: String? = null,
    messageColor: Color = Color.White.copy(alpha = 0.7f),
    initialFocus: Int = 0,
    extra: (@Composable () -> Unit)? = null,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) { window?.setDimAmount(0.3f) }
        ProvideGlassFrost { GlassAlertContent(title, buttons, message, messageColor, initialFocus, extra) }
    }
}

/** The alert's panel, for callers that already have a dialog window. */
@Composable
fun GlassAlertContent(
    title: String,
    buttons: List<GlassAlertButton>,
    message: String? = null,
    messageColor: Color = Color.White.copy(alpha = 0.7f),
    initialFocus: Int = 0,
    extra: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(250, easing = androidx.compose.animation.core.LinearEasing)) }
    val requesters = remember(buttons.size) { List(buttons.size) { FocusRequester() } }
    LaunchedEffect(Unit) { runCatching { requesters.getOrNull(initialFocus)?.requestFocus() } }
    var at by remember { mutableStateOf(Offset.Zero) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.ap),
        modifier =
            modifier
                .onGloballyPositioned { at = it.positionInWindow() }
                .graphicsLayer {
                    val s = 0.5f + 0.5f * open.value
                    scaleX = s
                    scaleY = s
                    alpha = open.value
                }.width(760.ap)
                .glassPanel(origin = { at })
                .padding(horizontal = 56.ap, vertical = 48.ap),
    ) {
        BasicText(
            text = title,
            style = GlassType.Headline.bold.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
            color = { Color.White },
        )
        if (!message.isNullOrBlank()) {
            BasicText(
                text = message,
                style = GlassType.Callout.regular.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                color = { messageColor },
                modifier = Modifier.padding(bottom = 6.ap),
            )
        }
        extra?.invoke()
        Spacer(Modifier.height(10.ap))
        buttons.forEachIndexed { i, b ->
            AlertButton(b, requesters[i])
        }
    }
}

@Composable
private fun AlertButton(
    button: GlassAlertButton,
    focusRequester: FocusRequester,
) {
    val state = remember { GlassFocusState() }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxWidth()
                .height(MenuLayout.ROW_H.ap)
                .semantics {
                    role = Role.Button
                    contentDescription = button.text
                }.glassPress(state, button.onClick, null)
                .glassFocus(state, GlassMotion.BUTTON_IN_MS, GlassMotion.BUTTON_OUT_MS)
                .focusRequester(focusRequester)
                .focusable()
                .glassBody(state, GlassStyle.GlassDark, MenuLayout.ROW_H / 2f, plateColor = Color.White),
    ) {
        BasicText(
            text = button.text,
            style = GlassType.Body.semibold,
            color = {
                if (button.destructive) {
                    DestructiveRed
                } else {
                    lerpColor(Color.White, Color.Black, state.focus)
                }
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
