package com.github.damontecres.wholphin.ui.glass

import android.os.SystemClock
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * The focus progress of one control (0 resting, 1 focused) and its press (0 up, 1 down), read in
 * draw/layer lambdas so animating them never recomposes.
 */
@Stable
class GlassFocusState {
    internal val focusAnim = Animatable(0f)
    internal val pressAnim = Animatable(0f)

    /** A tile's lift (0..1); sizes only. */
    internal val liftAnim = Animatable(0f)

    /**
     * How far a tile leans, -1..1 across and down: towards the side focus came from as it arrives,
     * settling level. Tilts the tile, shifts it slightly and slides its light the other way.
     */
    internal val leanX = Animatable(0f)
    internal val leanY = Animatable(0f)

    /** 0..1 focus progress. */
    val focus: Float get() = focusAnim.value

    /** 0..1 lift of a tile, which falls more slowly than [focus]. */
    val lift: Float get() = liftAnim.value

    /** 0..1 press progress. */
    val press: Float get() = pressAnim.value

    var isFocused by mutableStateOf(false)
        internal set
}

/**
 * Press handling shared by lockups and buttons: Apple's "Acknowledge" press (down 80 ms easeOut,
 * up 80 ms easeIn, then the action), a 250 ms guard against double presses and a 1 s long press.
 */
@Composable
fun Modifier.glassPress(
    state: GlassFocusState,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    enabled: Boolean = true,
): Modifier = this.then(pressHandler(state, onClick, onLongClick, enabled))

@Composable
private fun pressHandler(
    state: GlassFocusState,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    enabled: Boolean,
): Modifier {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentClick by rememberUpdatedState(onClick)
    val currentLong by rememberUpdatedState(onLongClick)
    val holder = remember { PressHolder() }
    return Modifier.onPlaced { holder.coords = it }.onKeyEvent { ev ->
        if (!isSelectKey(ev.key.nativeKeyCode)) return@onKeyEvent false
        if (!enabled) return@onKeyEvent true
        when (ev.type) {
            KeyEventType.KeyDown -> {
                if (ev.nativeKeyEvent.repeatCount == 0 && !holder.down) {
                    holder.down = true
                    holder.longFired = false
                    scope.launch { state.pressAnim.animateTo(1f, tween(GlassMotion.PRESS_MS, easing = GlassMotion.EaseOut)) }
                    if (currentLong != null) {
                        holder.longJob?.cancel()
                        holder.longJob =
                            scope.launch {
                                delay(GlassMotion.LONG_PRESS_MS)
                                holder.longFired = true
                                GlassSounds.select(context)
                                state.pressAnim.animateTo(0f, tween(GlassMotion.PRESS_MS, easing = GlassMotion.EaseIn))
                                PressAnchor.set(holder.bounds())
                                currentLong?.invoke()
                            }
                    }
                }
                true
            }

            KeyEventType.KeyUp -> {
                if (!holder.down) return@onKeyEvent true
                holder.down = false
                holder.longJob?.cancel()
                holder.longJob = null
                if (holder.longFired) {
                    holder.longFired = false
                    return@onKeyEvent true
                }
                val now = SystemClock.uptimeMillis()
                // A button's first press always counts; later ones only after the guard
                val accept = holder.lastClick.let { it == null || now - it > GlassMotion.DOUBLE_PRESS_GUARD_MS }
                if (accept) holder.lastClick = now
                scope.launch {
                    state.pressAnim.animateTo(0f, tween(GlassMotion.PRESS_MS, easing = GlassMotion.EaseIn))
                    if (accept) {
                        GlassSounds.select(context)
                        PressAnchor.set(holder.bounds())
                        currentClick()
                    }
                }
                true
            }

            else -> {
                false
            }
        }
    }
}

private class PressHolder {
    var down = false
    var longFired = false
    var longJob: Job? = null
    var lastClick: Long? = null
    var coords: LayoutCoordinates? = null

    fun bounds(): Rect? = coords?.takeIf { it.isAttached }?.boundsInWindow()
}

/**
 * Glassfin: where the control pressed last sits in the window, so a menu it opens can grow out
 * of it as tvOS's do (see [com.github.damontecres.wholphin.ui.components.DialogPopup]).
 */
object PressAnchor {
    private var rect: Rect? = null
    private var at = 0L

    fun set(bounds: Rect?) {
        rect = bounds
        at = SystemClock.uptimeMillis()
    }

    /** The bounds of the control pressed in the last [maxAgeMs], once; null otherwise. */
    fun take(maxAgeMs: Long = 1500): Rect? {
        val r = rect.takeIf { SystemClock.uptimeMillis() - at <= maxAgeMs }
        rect = null
        return r
    }
}

/**
 * Focus wiring shared by every Glassfin control: animates [state] in Apple's timing, plays the
 * move tick (panned by where the control is), and reports [onFocus]. With [tilt] (tiles) it also
 * moves as the Apple TV app's tiles do: a quick pop with no bounce, arriving tilted away from the
 * direction the remote moved and swaying level, easing back down more slowly than the next one
 * rises, and leaning towards a press that has nowhere to go.
 */
@Composable
fun Modifier.glassFocus(
    state: GlassFocusState,
    inMs: Int = GlassMotion.FOCUS_IN_MS,
    outMs: Int = GlassMotion.FOCUS_OUT_MS,
    tilt: Boolean = false,
    onFocus: (() -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
): Modifier {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val currentOnFocus by rememberUpdatedState(onFocus)
    val currentOnFocusChange by rememberUpdatedState(onFocusChange)
    val screenW = with(LocalDensity.current) { 960f * density }
    LaunchedEffect(state.isFocused) {
        if (state.isFocused) {
            launch { state.focusAnim.animateTo(1f, tween(inMs, easing = GlassMotion.EaseIn)) }
            if (tilt) launch { state.liftAnim.animateTo(1f, tween(inMs, easing = GlassMotion.EaseIn)) }
        } else {
            // A control that is already at rest starts nothing: this also runs when each one is
            // first composed, which is every tile of every shelf as a page opens.
            if (state.pressAnim.isMoved()) launch { state.pressAnim.snapTo(0f) }
            if (tilt) {
                val ease = tween<Float>(outMs, easing = GlassMotion.EaseOut)
                settle(state.liftAnim, ease)
                settle(state.leanX, ease)
                settle(state.leanY, ease)
            }
            if (state.focusAnim.isMoved()) state.focusAnim.animateTo(0f, tween(outMs, easing = GlassMotion.EaseOut))
        }
    }
    return this
        .then(
            if (tilt) {
                Modifier.onKeyEvent { ev ->
                    // A first press into a wall: if focus hasn't left after a couple of frames,
                    // lean that way and spring back (held arrows don't keep bumping).
                    if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) {
                        val (dx, dy) =
                            when (ev.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> -1 to 0
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> 1 to 0
                                android.view.KeyEvent.KEYCODE_DPAD_UP -> 0 to -1
                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> 0 to 1
                                else -> 0 to 0
                            }
                        if (dx != 0 || dy != 0) {
                            scope.launch {
                                delay(70)
                                if (state.isFocused) {
                                    launch { state.leanX.bump(dx * BUMP_LEAN) }
                                    launch { state.leanY.bump(dy * BUMP_LEAN) }
                                }
                            }
                        }
                    }
                    false
                }
            } else {
                Modifier
            },
        ).onPlaced { coords[0] = it }
        .onFocusChanged { fs ->
            val now = fs.isFocused
            if (now == state.isFocused) return@onFocusChanged
            state.isFocused = now
            currentOnFocusChange?.invoke(now)
            if (now) {
                currentOnFocus?.invoke()
                if (GlassInput.movedByRemote()) {
                    val c = coords[0]
                    val x =
                        if (c != null && c.isAttached) {
                            (c.positionInWindow().x + c.size.width / 2f) / screenW
                        } else {
                            0.5f
                        }
                    GlassSounds.move(context, x)
                    if (tilt && !GlassInput.repeating) {
                        // Arrives leaning back towards where the remote came from, and eases level.
                        val dx = GlassInput.dirX
                        val dy = GlassInput.dirY
                        scope.launch {
                            state.leanX.snapTo(-dx.toFloat())
                            state.leanX.animateTo(0f, SwaySpring)
                        }
                        scope.launch {
                            state.leanY.snapTo(-dy.toFloat())
                            state.leanY.animateTo(0f, SwaySpring)
                        }
                    }
                }
            }
        }
}

/** The arrival: eases level in about a third of a second and stops there, with no wobble. */
private val SwaySpring = spring<Float>(dampingRatio = 1f, stiffness = 300f)

/** A press into a wall leans this much. */
private const val BUMP_LEAN = 0.8f

/** A full lean: half tvOS's tilt (5.6 degrees was too lively here), seen from 700 px, a slight shift with it, in Apple px. */
private const val LEAN_DEGREES = 2.8f
private const val LEAN_SHIFT_PX = 2f
private const val LEAN_CAMERA_PX = 700f

/** How far a full lean slides the light on a tile, as a fraction of its width and height. */
private const val LEAN_LIGHT = 0.14f

/** The bright edge of a focused tile, of [rimBrush]'s full strength. */
private const val TILE_RIM = 0.45f

/** True unless the value rests at 0 with nothing moving it (a running spring may pass 0). */
private fun Animatable<Float, *>.isMoved(): Boolean = value != 0f || isRunning

/** Eases [anim] back to 0 with [spec], unless it is already resting there. */
private fun CoroutineScope.settle(
    anim: Animatable<Float, *>,
    spec: AnimationSpec<Float>,
) {
    if (anim.isMoved()) launch { anim.animateTo(0f, spec) }
}

/** Lean [to] in 90 ms and back in 280 ms, decelerating, as Glass Home's Glass.bump. */
private suspend fun Animatable<Float, *>.bump(to: Float) {
    if (to == 0f) return
    animateTo(to, tween(90, easing = GlassMotion.EaseInOut))
    animateTo(0f, tween(280, easing = GlassMotion.EaseOut))
}

/** Caption text under a focused tile: Callout 31 Medium, shadow (0, 4) blur 4 at 40 %. */
val CaptionStyle =
    GlassType.Callout.copy(
        shadow = Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 4f), 4f),
    )

/**
 * An Apple TV app lockup: art in a rounded tile that grows a fixed number of px when focused,
 * with Apple's shadow, a glass rim and specular highlight, an arrival tilt, and a caption that
 * fades in under it.
 *
 * @param caption title shown under the tile (on focus only, unless [captionAlways])
 * @param subcaption a second line (Caption2), 50 % white turning white on focus
 */
@Composable
fun Lockup(
    shape: LockupShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onFocus: (() -> Unit)? = null,
    caption: String? = null,
    subcaption: String? = null,
    captionAlways: Boolean = false,
    captionAlign: TextAlign = if (captionAlways) TextAlign.Start else TextAlign.Center,
    reserveCaption: Boolean = caption != null || subcaption != null,
    description: String? = caption,
    focusRequester: FocusRequester? = null,
    state: GlassFocusState = remember { GlassFocusState() },
    widthPx: Int = shape.w,
    heightPx: Int = shape.h,
    radiusPx: Int = shape.radius,
    /**
     * Grey under the content. Off for content that fills the tile itself (a picture with its own
     * placeholder): a tile-sized fill under a picture is a wasted pass for the TV's GPU.
     */
    fill: Boolean = true,
    content: @Composable BoxScope.(GlassFocusState) -> Unit,
) {
    val density = LocalDensity.current.density
    // Real px per Apple px (1 on the TV).
    val px = density / 2f
    val growthScale = 1f + shape.growth.toFloat() / (if (shape.growAlongHeight) heightPx else widthPx)
    val halfHeightGrowth = heightPx * (growthScale - 1f) / 2f
    val roundShape = RoundedCornerShape(radiusPx.ap)
    val captionHeight = captionReserve(caption, subcaption, captionAlways)
    // Set the first time the tile is focused: a caption shown only on focus is built from then
    // on, not for every tile of a shelf. Read only by the caption, so only it recomposes.
    val everFocused = remember { mutableStateOf(false) }

    Column(modifier = modifier.width(widthPx.ap)) {
        Box(
            modifier =
                Modifier
                    .size(widthPx.ap, heightPx.ap)
                    .semantics {
                        role = Role.Button
                        description?.let { contentDescription = it }
                        onClick { onClick(); true }
                        onLongClick?.let { lc -> onLongClick { lc(); true } }
                    }.glassPress(state, onClick, onLongClick)
                    .glassFocus(state, tilt = true, onFocus = onFocus, onFocusChange = { if (it) everFocused.value = true })
                    .then(focusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                    .focusable()
                    .graphicsLayer {
                        val g = state.liftAnim.value * (1f - 0.5f * state.press)
                        val s = 1f + (growthScale - 1f) * g
                        scaleX = s
                        scaleY = s
                        val lx = state.leanX.value
                        val ly = state.leanY.value
                        translationX = lx * LEAN_SHIFT_PX * px
                        translationY = ly * LEAN_SHIFT_PX * px
                        rotationY = lx * LEAN_DEGREES
                        rotationX = -ly * LEAN_DEGREES
                        // Counted in 72 px units, as android.graphics.Camera does.
                        cameraDistance = LEAN_CAMERA_PX * px / 72f
                    }.drawBehind {
                        if (!GlassDebug.skip("shadows")) drawLockupShadow(radiusPx * px, state.liftAnim.value.coerceIn(0f, 1f), px)
                    },
        ) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .clip(roundShape)
                        .then(if (fill) Modifier.background(GlassColors.Placeholder) else Modifier)
                        .drawWithCache {
                            val r = radiusPx * px
                            // The rim's sweep gradient is made the first time the tile is focused:
                            // most tiles on a page never are. (The radial brush makes its shader
                            // only when drawn.)
                            var rim: Brush? = null
                            val spec =
                                Brush.radialGradient(
                                    0f to Color.White,
                                    1f to Color.Transparent,
                                    center = Offset(size.width * 0.5f, -0.2f * size.height),
                                    radius = max(size.width, size.height) * 0.9f,
                                )
                            val hairline = Color.White.copy(alpha = 0.05f)
                            val rimStroke = Stroke(2f * px)
                            val hairlineStroke = Stroke(1f * px)
                            onDrawWithContent {
                                if (!GlassDebug.skip("tileart")) drawContent()
                                if (GlassDebug.skip("overlay")) return@onDrawWithContent
                                val f = state.focus
                                if (f > 0f) {
                                    // Specular: Apple's 10 % blob above the top edge.
                                    val sx = -state.leanX.value * LEAN_LIGHT * size.width
                                    val sy = -state.leanY.value * LEAN_LIGHT * size.height
                                    translate(sx, sy) { drawRect(spec, Offset(-sx, -sy), size, alpha = 0.10f * f) }
                                    drawRoundRect(
                                        rim ?: rimBrush(size, r, TILE_RIM).also { rim = it },
                                        Offset(1f * px, 1f * px),
                                        Size(size.width - 2f * px, size.height - 2f * px),
                                        CornerRadius(max(0f, r - px)),
                                        style = rimStroke,
                                        alpha = f,
                                    )
                                }
                                if (f < 1f) {
                                    drawRoundRect(
                                        hairline,
                                        Offset(0.5f * px, 0.5f * px),
                                        Size(size.width - px, size.height - px),
                                        CornerRadius(r),
                                        style = hairlineStroke,
                                        alpha = 1f - f,
                                    )
                                }
                            }
                        },
            ) {
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                // The art sits at 1.01, +0.015 when focused.
                                val s = 1.01f + 0.015f * state.focus
                                scaleX = s
                                scaleY = s
                            },
                ) {
                    content(state)
                }
            }
        }
        if (reserveCaption) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(captionHeight.ap),
            ) {
                LockupCaption(
                    caption = caption,
                    subcaption = subcaption,
                    always = captionAlways,
                    align = captionAlign,
                    state = state,
                    everFocused = everFocused,
                    halfHeightGrowth = halfHeightGrowth,
                    px = px,
                )
            }
        }
    }
}

/** Height reserved under a tile for its caption lines, in Apple px. */
fun captionReserve(
    caption: String?,
    subcaption: String?,
    always: Boolean,
): Int =
    when {
        always && caption != null && subcaption != null -> 18 + 32 + 30
        always -> 18 + 32
        else -> 16 + 38
    }

@Composable
private fun BoxScope.LockupCaption(
    caption: String?,
    subcaption: String?,
    always: Boolean,
    align: TextAlign,
    state: GlassFocusState,
    everFocused: State<Boolean>,
    halfHeightGrowth: Float,
    px: Float,
) {
    // Hidden until focused: nothing to build before the first focus (the Box above keeps its room).
    if (!always && !everFocused.value) return
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = (if (always) 18 else 16).ap)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val f = state.focus
                    alpha = if (GlassDebug.skip("captions")) 0f else if (always) 1f else f
                    // Captions slide down by half the tile's height growth.
                    translationY = halfHeightGrowth * state.liftAnim.value * px
                },
        horizontalAlignment = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (always) {
            // Titles that don't fit fade at the end, and the focused one scrolls, as in the TV app.
            caption?.let {
                GlassFadingText(
                    text = it,
                    style = GlassType.Caption1,
                    color = GlassColors.Label,
                    textAlign = align,
                    scrolling = state.isFocused,
                )
            }
            subcaption?.let {
                GlassFadingText(
                    text = it,
                    style = GlassType.Caption2,
                    textAlign = align,
                    color = GlassColors.Label,
                    // 50 % white at rest, white when focused.
                    modifier =
                        Modifier.graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = 0.5f + 0.5f * state.focus
                        },
                )
            }
        } else {
            caption?.let {
                GlassFadingText(
                    text = it,
                    style = CaptionStyle,
                    color = GlassColors.Label,
                    textAlign = align,
                    scrolling = state.isFocused,
                )
            }
        }
    }
}

/** Width helper so rows can size themselves from a shape. */
fun LockupShape.widthDp(): Dp = w.ap

/** Real px per Apple px for the current density (1 on the TV). */
@Composable
fun glassPx(): Float = LocalDensity.current.density / 2f

