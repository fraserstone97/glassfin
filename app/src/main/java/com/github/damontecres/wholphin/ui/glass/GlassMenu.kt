package com.github.damontecres.wholphin.ui.glass

import android.os.Build
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import androidx.annotation.StyleRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    /**
     * Opens from 0.35 on a quick, barely bouncing spring (most of the way in about 0.1 s, settled
     * by about 0.25 s), as tvOS's menus spring out of their button; fully opaque a third of the way.
     */
    const val OPEN_SCALE = 0.35f
    const val OPEN_DAMPING = 0.86f
    const val OPEN_STIFFNESS = 600f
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
 * control that opened it) and, in a [GlassMenuDialog], shrinks back into it as the menu closes.
 * A panel shown later in a menu window that's already open (a submenu) appears as it is, without
 * opening again.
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
    val motion = LocalGlassDialogMotion.current
    ShowsGlassDialogClose(motion)
    // Outside a menu window the panel opens by itself, once it's on screen.
    val own = remember { Animatable(0f) }
    if (motion == null) {
        val drawn by rememberFrameShown()
        LaunchedEffect(drawn) {
            if (drawn) own.animateTo(1f, menuOpenSpring())
        }
    }
    // Where it sits once open, measured outside the opening scale.
    var at by remember { mutableStateOf(Offset.Zero) }
    Column(
        modifier =
            modifier
                .onGloballyPositioned { at = it.positionInWindow() }
                .graphicsLayer {
                    val open = motion?.open?.value ?: own.value
                    val s = MenuLayout.OPEN_SCALE + (1f - MenuLayout.OPEN_SCALE) * (motion?.shown ?: open)
                    scaleX = s
                    scaleY = s
                    alpha = minOf((open * 3f).coerceAtMost(1f), motion?.closeAlpha ?: 1f)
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
 * [chevron] marks a row that opens another menu. [titleColor] (tvOS red for a destructive row)
 * stays on the white plate when focused, as tvOS keeps "Delete" red, and as [GlassAlert] does.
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
                        titleColor != null -> titleColor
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
 *
 * The panel springs open once the window's first frame is on screen, and Back shrinks it back
 * toward where it came from while [dim] fades, before [onDismissRequest] runs. A window with no
 * panel and no dim (a full-screen sheet) has nothing to shrink, so Back dismisses it at once. With
 * [closeOnBack] false, Back goes straight to [onDismissRequest]: for a submenu whose Back shows
 * its parent menu in the same window. Content can close the menu the same way through
 * [LocalGlassDialogMotion].
 */
@Composable
fun GlassMenuDialog(
    onDismissRequest: () -> Unit,
    alignment: Alignment = Alignment.BottomEnd,
    padding: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(),
    dim: Float = 0f,
    frost: Boolean = true,
    closeOnBack: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = rememberGlassDialogMotion(onDismissRequest)
    Dialog(
        onDismissRequest = { if (closeOnBack) motion.dismiss() else onDismissRequest() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The panel animates itself, so Android's dialog fade (which would run on top of the
        // spring and hold the menu back) and its dim are off; the dim is drawn here instead.
        rememberGlassDialogWindow(dim = 0f, fill = true)
        val drawn by rememberFrameShown()
        LaunchedEffect(drawn) {
            if (drawn) motion.open.animateTo(1f, menuOpenSpring())
        }
        if (dim > 0f) ShowsGlassDialogClose(motion)
        CompositionLocalProvider(LocalGlassDialogMotion provides motion) {
            ProvideGlassFrost(frost) {
                Box(
                    contentAlignment = alignment,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .glassDialogBackdrop(motion, dim)
                            .padding(padding),
                    content = content,
                )
            }
        }
    }
}

private fun menuOpenSpring() = spring<Float>(dampingRatio = MenuLayout.OPEN_DAMPING, stiffness = MenuLayout.OPEN_STIFFNESS)

/** How long a new window waits to hear that its first frame is on screen before opening anyway. */
private const val FIRST_FRAME_WAIT_MS = 250L

/** A closed window still up this much later was kept by whoever shows it, so it opens again. */
private const val KEPT_OPEN_MS = 100L

/** The panel is gone this far through its close (two thirds); the dim takes the whole close. */
private const val CLOSE_FADE = 1.5f

/**
 * A glass menu or alert window's opening and closing, shared by everything drawn in it. The
 * window runs [open]. [close] shrinks the panel back toward where it came from over
 * [GlassMotion.MENU_OUT_MS] (ease in, gone two thirds of the way), and only then runs the dismiss,
 * so the window goes once nothing of it shows. Keys other than Back are ignored while it closes;
 * Back finishes the close at once.
 */
@Stable
class GlassDialogMotion internal constructor(
    private val scope: CoroutineScope,
    private val onDismissRequest: State<() -> Unit>,
) {
    /** 0 to 1 as the panel opens (it may overshoot a little on a spring). */
    val open = Animatable(0f)
    private val out = Animatable(0f)
    private var pending: (() -> Unit)? = null
    private var pendingIfGone = false

    /** How many things in the window show its close (see [ShowsGlassDialogClose]). */
    internal var showing = 0

    /** True from the start of a close until the window goes. */
    var closing by mutableStateOf(false)
        private set

    /** How far open the panel is: [open] on the way in, eased back toward 0 on the way out. */
    val shown: Float
        get() = open.value * (1f - GlassMotion.EaseIn.transform(out.value))

    /** The panel's opacity on the way out (1 until a close starts). */
    val closeAlpha: Float
        get() = (1f - out.value * CLOSE_FADE).coerceIn(0f, 1f)

    /** Closes the window, then runs its own dismiss. */
    fun dismiss(onlyIfShown: Boolean = false) = close(onlyIfShown) { onDismissRequest.value() }

    /**
     * Closes the window, then runs [then], which should take the window away. Asked again while
     * closing (a second Back), it finishes at once. If the window is taken away before the close
     * ends, [then] still runs, unless [onlyIfShown] (an alert's button, whose own action usually
     * takes the alert away). A window with nothing that shows the close (a full-screen sheet with
     * no panel and no dim) runs [then] at once, rather than wait with nothing moving.
     */
    fun close(
        onlyIfShown: Boolean = false,
        then: () -> Unit,
    ) {
        if (closing) {
            finish()
            return
        }
        if (showing == 0) {
            then()
            return
        }
        closing = true
        pending = then
        pendingIfGone = !onlyIfShown
        scope.launch {
            out.animateTo(1f, tween(GlassMotion.MENU_OUT_MS, easing = LinearEasing))
            finish()
            // Still here, so whoever shows the window kept it up: bring it back rather than
            // leave an invisible window taking every key.
            delay(KEPT_OPEN_MS)
            closing = false
            out.animateTo(0f, menuOpenSpring())
        }
    }

    private fun finish() {
        val then = pending ?: return
        pending = null
        then()
    }

    internal fun onGone() {
        if (pendingIfGone) finish()
        pending = null
    }
}

/**
 * The [GlassDialogMotion] of the glass menu or alert window this is drawn in, or null outside one.
 * A choice that closes the menu calls [GlassDialogMotion.close] with its dismiss and runs its own
 * action at once, so nothing waits for the animation.
 */
val LocalGlassDialogMotion = staticCompositionLocalOf<GlassDialogMotion?> { null }

/** A [GlassDialogMotion] for a window that dismisses with [onDismissRequest]. */
@Composable
fun rememberGlassDialogMotion(onDismissRequest: () -> Unit): GlassDialogMotion {
    val scope = rememberCoroutineScope()
    val dismiss = rememberUpdatedState(onDismissRequest)
    val motion = remember { GlassDialogMotion(scope, dismiss) }
    DisposableEffect(motion) { onDispose { motion.onGone() } }
    return motion
}

/**
 * Marks what's composed here as showing [motion]'s close (a panel that shrinks away, a dim that
 * fades with it), so a close waits for it while it's there. Nothing for a null [motion].
 */
@Composable
fun ShowsGlassDialogClose(motion: GlassDialogMotion?) {
    if (motion == null) return
    DisposableEffect(motion) {
        motion.showing++
        onDispose { motion.showing-- }
    }
}

/** The page's dim behind a glass window's panel, fading with it; no keys while it closes. */
private fun Modifier.glassDialogBackdrop(
    motion: GlassDialogMotion,
    dim: Float,
): Modifier =
    this
        .then(
            if (dim > 0f) {
                Modifier.drawBehind { drawRect(Color.Black, alpha = dim * motion.shown.coerceIn(0f, 1f)) }
            } else {
                Modifier
            },
        ).onPreviewKeyEvent { motion.closing && it.key != Key.Back }

/**
 * Sets up a Compose dialog's window while it's first laid out, before it's shown (call it first
 * in the dialog's content). [exitAnim] is its window animation style: 0 for none, for a window
 * that animates itself, or R.style.GlassDialogWindowAnim to open as drawn and fade out briefly.
 * [dim] is how far the page behind darkens (0 takes the dim layer away altogether); [fill]
 * makes the window cover the screen.
 */
@Composable
fun rememberGlassDialogWindow(
    dim: Float,
    fill: Boolean,
    @StyleRes exitAnim: Int = 0,
): Window? {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    remember(window) {
        window?.run {
            setWindowAnimations(exitAnim)
            setDimAmount(dim)
            if (dim > 0f) {
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            } else {
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
            if (fill) setGravity(Gravity.FILL)
        }
    }
    return window
}

/**
 * True once this window has handed a frame with this content to the display. A new window's
 * first frame can take a while on a TV, and an entrance started at composition would be mostly
 * over before anything showed. Android 10 and later say when the frame is done; earlier, or if
 * no word comes, it turns true after [FIRST_FRAME_WAIT_MS].
 */
@Composable
private fun rememberFrameShown(): State<Boolean> {
    val view = LocalView.current
    val drawn = remember { mutableStateOf(false) }
    DisposableEffect(view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            view.viewTreeObserver.registerFrameCommitCallback { drawn.value = true }
            // Makes sure a frame follows, should the window have drawn already.
            view.invalidate()
        } else {
            drawn.value = true
        }
        onDispose {}
    }
    LaunchedEffect(Unit) {
        delay(FIRST_FRAME_WAIT_MS)
        drawn.value = true
    }
    return drawn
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

/** The page's dim behind an alert. */
private const val ALERT_DIM = 0.3f

/** An alert's way in: 250 ms, linear. */
private const val ALERT_OPEN_MS = 250

/**
 * tvOS's alert: a centred dark glass panel (radius 54) over a 30 % dim, title, message and
 * full-width pill buttons stacked. Content scales 0.5 → 1 and fades in over 250 ms (linear).
 * Back, or a button, shrinks it away with the dim before [onDismissRequest] runs; a button's
 * action runs at once.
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
    val motion = rememberGlassDialogMotion(onDismissRequest)
    Dialog(
        onDismissRequest = { motion.dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The alert animates itself both ways, so the window has no animation or dim of its own;
        // it covers the screen so the dim can be drawn here, fading with the panel.
        rememberGlassDialogWindow(dim = 0f, fill = true)
        LaunchedEffect(Unit) { motion.open.animateTo(1f, tween(ALERT_OPEN_MS, easing = LinearEasing)) }
        ShowsGlassDialogClose(motion)
        CompositionLocalProvider(LocalGlassDialogMotion provides motion) {
            ProvideGlassFrost {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().glassDialogBackdrop(motion, ALERT_DIM),
                ) {
                    GlassAlertContent(title, buttons, message, messageColor, initialFocus, extra)
                }
            }
        }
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
    // In a GlassAlert the window runs the opening and closing; elsewhere the panel opens itself.
    val motion = LocalGlassDialogMotion.current
    val own = remember { Animatable(0f) }
    if (motion == null) {
        LaunchedEffect(Unit) { own.animateTo(1f, tween(ALERT_OPEN_MS, easing = LinearEasing)) }
    }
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
                    val s = 0.5f + 0.5f * (motion?.shown ?: own.value)
                    scaleX = s
                    scaleY = s
                    alpha = if (motion != null) minOf(motion.open.value, motion.closeAlpha) else own.value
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
            AlertButton(
                button = b,
                focusRequester = requesters[i],
                onClick = {
                    // The alert shrinks away while the button's action runs at once.
                    motion?.dismiss(onlyIfShown = true)
                    b.onClick()
                },
            )
        }
    }
}

@Composable
private fun AlertButton(
    button: GlassAlertButton,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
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
                }.glassPress(state, onClick, null)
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
