package com.github.damontecres.wholphin.ui.glass.home

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Scale
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.DisplayToggle
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.bakedShade
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.headerLine
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.util.LocalInterfaceCustomization
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Apple's hero timing: the active dot fills over 6 s, holds 2 s, then the next slide comes. */
private const val FILL_MS = 6000
private const val HOLD_MS = 2000L

/** The most page dots shown at once, as on tvOS. */
internal const val MAX_DOTS = 8

/** After a key press the timer restarts 1 s later. */
private const val RESUME_AFTER_KEY_MS = 1000L

/**
 * Where a slide change may end by jumping to the slide (in slides; 1 = the screen width). The
 * spring's default of 0.01 ended every change with a visible snap of about 19 px; at 0.002 the
 * last step is about 4 px at the window's edge and under 1 px in the picture.
 */
internal const val HERO_SETTLE_THRESHOLD = 0.002f

/** The active dot's fill moves in 40 steps (half a pixel each), not on every frame. */
internal const val FILL_STEPS = 40

/** How long the dot must have been filling, with the slides at rest, before the slide two along is loaded. */
private const val WARM_AFTER_MS = 1000L

/** The title logo's box in Apple px; its picture is decoded at this size. */
private const val LOGO_BOX_W = 600
private const val LOGO_BOX_H = 200

/**
 * State shared by the hero's art (drawn behind the page) and its foreground (text, buttons and
 * dots, which scroll with the page).
 */
class HeroState(
    val count: Int,
    initial: Int = 0,
) {
    /** Continuous slide position; slide i is centred when pos == i (mod count). */
    val pos = Animatable(initial.toFloat())

    /** The active dot's fill, 0..1. */
    val fill = Animatable(0f)

    /** Bumped on every key press so the timer restarts. */
    var keyPresses by mutableIntStateOf(0)

    /**
     * The slide the carousel last came to rest on. Its neighbours stay composed, so a change to
     * either of them composes nothing new until it has finished.
     */
    var settled by mutableIntStateOf(if (count == 0) 0 else Math.floorMod(initial, count))
        private set

    /** The way the last change went: 1 forwards, -1 back. */
    private var heading = 1

    val index: Int get() = if (count == 0) 0 else Math.floorMod(pos.targetValue.roundToInt(), count)

    /** Signed distance of slide i from the current position, wrapped round the carousel. */
    fun offsetOf(i: Int): Float {
        if (count == 0) return 0f
        var d = (i - pos.value) % count
        if (d > count / 2f) d -= count
        if (d < -count / 2f) d += count
        return d
    }

    /** Whether slide i is composed: the slide a change is heading to, or [settled] and its neighbours. */
    fun isNeighbour(i: Int): Boolean = heroComposes(i, index, settled, count)

    /** The slide whose pictures are loaded ahead of time, or -1 when every slide is composed. */
    fun warmTarget(): Int = heroWarmTarget(settled, heading, count)

    /** The dot is filling (the slideshow is running) and no change is under way. */
    private val fillingAtRest: Boolean get() = fill.isRunning && !pos.isRunning

    /**
     * Returns once the dot has been filling for [ms] with the slides at rest, without a break. A
     * change, a key press (which restarts the timer) or leaving the hero stops the fill, and the
     * wait starts again.
     */
    suspend fun awaitSteadyFill(ms: Long) {
        while (true) {
            snapshotFlow { fillingAtRest }.first { it }
            val broken = withTimeoutOrNull(ms) { snapshotFlow { fillingAtRest }.first { !it } }
            if (broken == null && fillingAtRest) return
        }
    }

    suspend fun step(by: Int) {
        if (count < 2) return
        fill.snapTo(0f)
        if (by != 0) heading = if (by > 0) 1 else -1
        val target = floor(pos.targetValue + 0.5f) + by
        pos.animateTo(target, GlassMotion.productScroll(visibilityThreshold = HERO_SETTLE_THRESHOLD))
        // Keep the number small so wrapping never drifts.
        if (abs(pos.value) > count * 100) pos.snapTo(Math.floorMod(pos.value.roundToInt(), count).toFloat())
        settled = Math.floorMod(pos.value.roundToInt(), count)
    }

    /** Finishes a change that was cut off partway, so two titles are never left half-blended. */
    suspend fun settle() {
        if (count < 2 || pos.isRunning) return
        val whole = floor(pos.value + 0.5f)
        if (pos.value != whole) pos.animateTo(whole, GlassMotion.productScroll(visibilityThreshold = HERO_SETTLE_THRESHOLD))
        settled = Math.floorMod(pos.value.roundToInt(), count)
    }
}

/**
 * Whether slide [i] of [count] is composed while the carousel heads for [target] having last
 * rested on [settled]: the target itself, and [settled] with its two neighbours. During a
 * one-step change the target is already one of those, so nothing new is composed (or decoded)
 * while the slides move; a quick second step brings its target in at once.
 */
internal fun heroComposes(
    i: Int,
    target: Int,
    settled: Int,
    count: Int,
): Boolean {
    if (count <= 3 || i == target) return true
    val d = Math.floorMod(i - settled, count)
    return d == 0 || d == 1 || d == count - 1
}

/**
 * The slide two along from [settled] in the direction of travel ([heading] 1 or -1): the one that
 * joins the composed slides when the next change finishes. -1 when every slide is composed anyway.
 */
internal fun heroWarmTarget(
    settled: Int,
    heading: Int,
    count: Int,
): Int = if (count <= 3) -1 else Math.floorMod(settled + 2 * heading, count)

/** The active dot's fill (0..1) as a whole number of [FILL_STEPS]. */
internal fun heroFillStep(fill: Float): Int = (fill.coerceIn(0f, 1f) * FILL_STEPS).toInt()

/**
 * The hero's state for these slides. When the list changes (the hero refreshed while Home was
 * away), the title in front stays in front if it is still there; otherwise it starts again at the
 * newest.
 */
@Composable
fun rememberHeroState(ids: List<UUID>): HeroState {
    val last = remember { arrayOfNulls<Pair<List<UUID>, HeroState>>(1) }
    return remember(ids) {
        val previous = last[0]
        val start = previous?.let { (oldIds, old) -> oldIds.getOrNull(old.index)?.let { ids.indexOf(it) } }?.takeIf { it >= 0 } ?: 0
        HeroState(ids.size, start).also { last[0] = ids to it }
    }
}

/**
 * Runs the slideshow while [active] (Home on top and scrolled to the hero).
 */
@Composable
fun HeroTimer(
    state: HeroState,
    active: Boolean,
) {
    // The change itself runs outside the timer, so scrolling away mid-change (which stops the
    // timer) lets it finish instead of freezing the banner halfway between two titles.
    val scope = rememberCoroutineScope()
    LaunchedEffect(state, active, state.keyPresses) {
        if (!active || state.count < 2) return@LaunchedEffect
        scope.launch { state.settle() }.join()
        if (state.keyPresses > 0) delay(RESUME_AFTER_KEY_MS)
        while (true) {
            state.fill.snapTo(0f)
            state.fill.animateTo(1f, tween(FILL_MS, easing = LinearEasing))
            delay(HOLD_MS)
            scope.launch { state.step(1) }.join()
        }
    }
}

/**
 * The hero art, drawn behind the whole Home page. Slides move as a carousel on Apple's 20/100
 * spring; inside each slide's window the picture moves only about 20 % as far (380/1920), the
 * leaving picture darkens by up to 67 %. It's the top of the page: as the page scrolls the art
 * goes up with it, plus up to 120 px more over the first 900 px (tvOS's EpicStage parallax), and
 * dims, so the shelves below sit on the dark page (pinned behind the shelves it looked wrong).
 */
@Composable
fun HeroArt(
    slides: List<HeroSlide>,
    state: HeroState,
    scrollPx: () -> Int,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val localDensity = LocalDensity.current
    val density = localDensity.density
    val px = density / 2f
    val screenW = GlassLayout.SCREEN_W * px
    val screenH = GlassLayout.SCREEN_H * px
    // The pictures' laid-out size in pixels, which is the size their images are decoded at.
    val artSize = remember { IntArray(2) }

    // Once the carousel has come to rest and the slideshow is running, the backdrop and logo of
    // the slide two along are loaded into memory, asked for exactly as the hero will ask for them.
    // That slide is composed when the next change finishes, and then appears from memory instead
    // of being decoded and faded in just as the slides stop. GlassDebug "herowarm" switches this
    // off, to compare.
    val context = LocalContext.current
    val currentSlides by rememberUpdatedState(slides)
    LaunchedEffect(state, state.settled) {
        // Only after a whole second of dot fill with the slides at rest, so the load never lands
        // during a change (a key press mid-wait starts it again) or while the shelves scroll.
        state.awaitSteadyFill(WARM_AFTER_MS)
        if (GlassDebug.skip("herowarm") || GlassDebug.skip("heroimg")) return@LaunchedEffect
        // Not one already composed (a quick double change heading there): it loads itself.
        val ahead = state.warmTarget()
        if (ahead < 0 || state.isNeighbour(ahead)) return@LaunchedEffect
        val item = currentSlides.getOrNull(ahead)?.item ?: return@LaunchedEffect
        val w = artSize[0]
        val h = artSize[1]
        if (w <= 0 || h <= 0) return@LaunchedEffect
        val loader = context.imageLoader
        imageUrlService.heroBackdropUrl(item, screenW, screenH)?.let {
            loader.enqueue(warmRequest(context, it, w, h, Scale.FILL))
        }
        imageUrlService.heroLogoUrl(item)?.let {
            with(localDensity) {
                loader.enqueue(warmRequest(context, it, LOGO_BOX_W.ap.roundToPx(), LOGO_BOX_H.ap.roundToPx(), Scale.FIT))
            }
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = scrollPx().coerceAtLeast(0).toFloat()
                    val up = s + (s / (900f * px)).coerceAtMost(1f) * 120f * px
                    translationY = -up
                    // Scrolled right off: not drawn at all.
                    alpha = if (up >= screenH) 0f else 1f
                },
    ) {
        // The pictures, darkened as the page scrolls by drawing them less opaque over the window's
        // black. That's the same as a black layer on top (the protection below is pure black too,
        // so the two darkenings multiply either way), but without another full-screen pass.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .onSizeChanged {
                        artSize[0] = it.width
                        artSize[1] = it.height
                    }.graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val s = scrollPx().coerceAtLeast(0)
                        alpha = 1f - (s / (GlassLayout.HERO_FIRST_SHELF_SCROLL * px)).coerceIn(0f, 1f) * 0.62f
                    },
        ) {
        slides.forEachIndexed { i, slide ->
            // Only the slide at rest, its neighbours and the slide a change is heading to are
            // composed; positions are read at draw time.
            if (state.isNeighbour(i) && !GlassDebug.skip("heroimg")) {
                val url = remember(slide.item.id) { imageUrlService.heroBackdropUrl(slide.item, screenW, screenH) }
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val o = state.offsetOf(i) * screenW
                                translationX = o
                                clip = true
                            },
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val off = state.offsetOf(i)
                                    // The window moves off × the screen width; the picture inside
                                    // moves only 0.198 as far.
                                    translationX = -off * screenW * (1f - 380f / 1920f)
                                    // The leaving picture darkens by up to 67 %, drawn less opaque
                                    // over the black behind it: the same pixels as a black layer on
                                    // top, without another full-screen pass on every frame.
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                    alpha = 1f - (abs(off) / 1.5f).coerceIn(0f, 0.67f)
                                },
                    ) {
                        GlassImage(url = url, contentScale = ContentScale.Crop, fadeMs = 300)
                    }
                }
            }
        }
        }
        // Protection: black 0 → 60 % from the top-left, bottom-left and bottom-right, and a
        // fade to black under the fold for the shelves. Baked into a picture: drawn live, these
        // gradients cost the TV's GPU more than everything else on Home together.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(if (GlassDebug.skip("scrim")) Modifier else Modifier.bakedShade("hero-protection") { heroProtection() }),
        )
    }
}

/** A slide's full-screen backdrop; the same address whether drawn or loaded ahead. */
private fun ImageUrlService.heroBackdropUrl(
    item: BaseItem,
    screenW: Float,
    screenH: Float,
): String? = glassUrl(item, TileArt.Backdrop, screenW.toInt(), screenH.toInt())

/** A slide's title logo; the same address whether drawn or loaded ahead. */
private fun ImageUrlService.heroLogoUrl(item: BaseItem): String? = glassUrl(item, TileArt.Logo, LOGO_BOX_W, 220)

/**
 * A request that loads [url] into memory exactly as the hero's picture of [w]×[h] pixels asks for
 * it (the same size, scaling and precision), so that picture then finds it there.
 */
private fun warmRequest(
    context: Context,
    url: String,
    w: Int,
    h: Int,
    scale: Scale,
): ImageRequest =
    ImageRequest
        .Builder(context)
        .data(url)
        .size(w, h)
        .scale(scale)
        .precision(Precision.INEXACT)
        .build()

/**
 * The hero's foreground, laid out in the page's scroll column (888 px tall, so the first shelf
 * starts at y = 888): logo, header line, description, buttons and page dots. The text of each
 * slide stays put and cross-fades within 192 px of slide travel.
 *
 * As in the TV app, Left at Play and Right at the last button flip through the titles, with
 * Apple's hero chevrons at the screen edges for a moment. The page dots only show where you are:
 * Down from the buttons goes straight to the first shelf, and Up from the shelves comes back to
 * the button last used.
 */
@Composable
fun HeroForeground(
    slides: List<HeroSlide>,
    state: HeroState,
    onPlay: (HeroSlide) -> Unit,
    onOpen: (HeroSlide) -> Unit,
    onFavorite: (HeroSlide) -> Unit,
    playFocusRequester: FocusRequester,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    /** Down from the buttons: focus the first shelf; false leaves it to the focus search. */
    onDownToShelves: () -> Boolean = { false },
) {
    val scope = rememberCoroutineScope()
    var focusedButton by remember { mutableIntStateOf(0) }
    val buttonsFocus = remember { FocusRequester() }
    // The chevrons show for a moment after each flip.
    var flips by remember { mutableIntStateOf(0) }
    var chevrons by remember { mutableStateOf(false) }
    LaunchedEffect(flips) {
        if (flips > 0) {
            chevrons = true
            delay(1_500)
            chevrons = false
        }
    }
    val current = slides.getOrNull(state.index) ?: return
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(GlassLayout.HERO_SHELF_TOP.ap)
                .focusProperties {
                    // From the shelves, straight back to the buttons rather than the dots.
                    onEnter = {
                        if (requestedFocusDirection == FocusDirection.Up) buttonsFocus.tryRequestFocus()
                    }
                }.focusGroup(),
    ) {
        // Text for every composed slide (see HeroState.isNeighbour), cross-faded by its distance.
        slides.forEachIndexed { i, slide ->
            if (state.isNeighbour(i)) {
                HeroText(
                    slide = slide,
                    alpha = {
                        val travel = abs(state.offsetOf(i)) * GlassLayout.SCREEN_W
                        (1f - travel / 192f).coerceIn(0f, 1f)
                    },
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = GlassLayout.SAFE_X.ap, bottom = (888 - 734).ap),
                )
            }
        }
        // One row of buttons for the slide in front; left at the first and right at the last
        // move the carousel.
        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = GlassLayout.SAFE_X.ap, bottom = (888 - 820).ap)
                    // Coming back up from the shelves lands on the button last used (Play at
                    // first), as the TV app's focus guide does.
                    .focusRequester(buttonsFocus)
                    .focusRestorer(playFocusRequester)
                    .focusGroup()
                    .onPreviewKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        state.keyPresses++
                        when {
                            ev.key == Key.DirectionLeft && focusedButton == 0 -> {
                                flips++
                                scope.launch { state.step(-1) }
                                true
                            }

                            ev.key == Key.DirectionRight && focusedButton == 2 -> {
                                flips++
                                scope.launch { state.step(1) }
                                true
                            }

                            // Down lands on the first shelf (its remembered tile, or the first),
                            // not on whichever tile sits nearest the buttons.
                            ev.key == Key.DirectionDown -> {
                                onDownToShelves()
                            }

                            else -> {
                                false
                            }
                        }
                    },
            horizontalArrangement = Arrangement.spacedBy(24.ap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassButton(
                style = GlassStyle.Inset,
                text = current.playLabel,
                icon = Icons.Filled.PlayArrow,
                onClick = { onPlay(current) },
                focusRequester = playFocusRequester,
                onFocus = {
                    focusedButton = 0
                    onFocus()
                },
            )
            GlassButton(
                style = GlassStyle.Inset,
                text = "More Info",
                icon = Icons.Outlined.Info,
                onClick = { onOpen(current) },
                onFocus = {
                    focusedButton = 1
                    onFocus()
                },
            )
            GlassCircleButton(
                style = GlassStyle.Inset,
                icon = if (current.item.favorite) Icons.Filled.Check else Icons.Filled.Add,
                description = if (current.item.favorite) "In Favourites" else "Add to Favourites",
                onClick = { onFavorite(current) },
                sizePx = 66,
                onFocus = {
                    focusedButton = 2
                    onFocus()
                },
            )
        }
        HeroChevrons(visible = chevrons && slides.size > 1, modifier = Modifier.align(Alignment.Center))
        if (slides.size > 1) {
            PageDots(
                count = slides.size,
                state = state,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (888 - 886).ap),
            )
        }
    }
}

/**
 * Apple's hero chevrons: an 80 px black 50 % platter with a 29 px chevron, one at each screen
 * edge, faded in over 200 ms while Left and Right flip titles.
 */
@Composable
private fun HeroChevrons(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val alpha = animateFloatAsState(if (visible) 1f else 0f, tween(200, easing = LinearEasing), label = "chevrons")
    // The fade itself is read only by the layer, so it redraws without composing again.
    val shown by remember { derivedStateOf { alpha.value > 0f } }
    if (!shown) return
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 40.ap)
                .graphicsLayer { this.alpha = alpha.value },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HeroChevron(pointsRight = false)
        HeroChevron(pointsRight = true)
    }
}

@Composable
private fun HeroChevron(pointsRight: Boolean) {
    Canvas(Modifier.size(80.ap)) {
        drawCircle(Color.Black.copy(alpha = 0.5f))
        val s = 29f * density / 2f
        val cx = size.width / 2f + if (pointsRight) s * 0.12f else -s * 0.12f
        val cy = size.height / 2f
        val dx = if (pointsRight) s * 0.28f else -s * 0.28f
        val p =
            Path().apply {
                moveTo(cx - dx, cy - s / 2f)
                lineTo(cx + dx, cy)
                lineTo(cx - dx, cy + s / 2f)
            }
        drawPath(p, Color.White, style = Stroke(width = 5f * density / 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun HeroText(
    slide: HeroSlide,
    alpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val toggles = LocalInterfaceCustomization.current.enabledDisplayToggles
    val dto = slide.item.data
    val logo = remember(slide.item.id) { imageUrlService.heroLogoUrl(slide.item) }
    Column(
        modifier =
            modifier
                .width(700.ap)
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    this.alpha = alpha()
                },
    ) {
        Box(
            modifier =
                Modifier
                    .widthIn(max = LOGO_BOX_W.ap)
                    .heightIn(max = LOGO_BOX_H.ap)
                    .height(LOGO_BOX_H.ap)
                    .fillMaxWidth(),
            contentAlignment = Alignment.BottomStart,
        ) {
            GlassImage(
                url = logo,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomStart,
                modifier = Modifier.fillMaxSize(),
                fadeMs = 300,
            )
        }
        Row(
            modifier = Modifier.padding(top = 20.ap),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.ap),
        ) {
            Text(
                text = dto.headerLine(),
                style = GlassType.Body.semibold,
                color = GlassColors.Description,
                maxLines = 1,
            )
            // Shown unless Official Rating is unticked under Settings > Advanced > Ratings.
            dto.officialRating
                ?.takeIf { it.isNotBlank() && DisplayToggle.OFFICIAL_RATING in toggles }
                ?.let { RatingBox(it) }
        }
        dto.overview?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = GlassType.Caption1.copy(lineHeight = 30.asp),
                color = GlassColors.Description,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .padding(top = 12.ap)
                        .width(663.ap),
            )
        }
    }
}

/**
 * An outlined age rating box, as Apple draws "15" or "TV-MA" after the header line. The outline
 * is drawn by the label's own node, straight before its letters, so an empty box can't show: no
 * label (blank, or only a country prefix such as "GB-") means no box at all. The outline is the
 * same weight as the badges on title pages.
 */
@Composable
fun RatingBox(
    text: String,
    modifier: Modifier = Modifier,
) {
    val label = remember(text) { ratingLabel(text) }
    if (label.isEmpty()) return
    Text(
        text = label,
        style = GlassType.Caption2.semibold,
        color = GlassColors.Description,
        maxLines = 1,
        modifier =
            modifier
                .drawBehind {
                    val w = 2f * density / 2f
                    drawRoundRect(
                        color = GlassColors.Description.copy(alpha = 0.45f),
                        topLeft = Offset(w / 2f, w / 2f),
                        size = Size(size.width - w, size.height - w),
                        cornerRadius = CornerRadius(5f * density / 2f),
                        style = Stroke(width = w),
                    )
                }.padding(horizontal = 8.ap, vertical = 1.ap),
    )
}

/**
 * "GB-12A" → "12A": a country prefix goes. US ratings that look like one stay whole ("TV-14",
 * "PG-13", "NC-17"). Blank when there's nothing to show.
 */
internal fun ratingLabel(rating: String): String {
    val t = rating.trim()
    val m = Regex("^([A-Z]{2})-(.*)$").find(t) ?: return t
    return if (m.groupValues[1] in NOT_COUNTRIES) t else m.groupValues[2].trim()
}

private val NOT_COUNTRIES = setOf("TV", "PG", "NC")

/**
 * Apple's page control: 10 px dots 12 px apart, the active one a 30 px pill filling white as
 * the slide's timer runs, inactive ones white 25 %, on a black 40 % pill (padding 15 × 8,
 * radius 15). Width changes take 280 ms, moving between dots 200 ms. Not focusable, as on tvOS.
 *
 * All of it is drawn by one node of a fixed size: the dots' animated sizes and the fill are read
 * only while drawing, so a change redraws the dots without composing or laying them out again,
 * and the fill redraws in half-pixel steps (about 7 times a second) rather than on every frame.
 */
@Composable
fun PageDots(
    count: Int,
    state: HeroState,
    modifier: Modifier = Modifier,
) {
    if (count < 2) return
    val active = state.index
    // At most 8 dots (Apple's limit). With more titles the dots are a window that moves along as
    // the titles change, keeping one dot of room either side of the active one where there are
    // more; the end dots shrink when there are more titles beyond them, as iOS's page control does.
    val slots = count.coerceAtMost(MAX_DOTS)
    var windowStart by remember(count) { mutableIntStateOf(0) }
    val start = dotWindowStart(count, active, windowStart)
    SideEffect { windowStart = start }
    val activeSlot = active - start
    val widths =
        List(slots) { slot ->
            val moreBeyond = (slot == 0 && start > 0) || (slot == slots - 1 && start + slots < count)
            animateFloatAsState(if (slot == activeSlot) 30f else if (moreBeyond) 6f else 10f, tween(280, easing = LinearEasing), label = "dot")
        }
    val heights =
        List(slots) { slot ->
            val moreBeyond = (slot == 0 && start > 0) || (slot == slots - 1 && start + slots < count)
            animateFloatAsState(if (moreBeyond && slot != activeSlot) 6f else 10f, tween(280, easing = LinearEasing), label = "dotH")
        }
    val fillStep = remember(state) { derivedStateOf { heroFillStep(state.fill.value) } }
    // The box is as wide as the pill can be (every dot full size); the pill is drawn centred in
    // it at its current width, which only narrows when the end dots shrink.
    val widest = PILL_PAD_X * 2 + 30 + (10 + DOT_GAP) * (slots - 1)
    Box(
        modifier =
            modifier
                .size(width = widest.ap, height = (PILL_PAD_Y * 2 + 10).ap)
                // Its own display list, so a fill step re-records only the dots, not the page.
                .graphicsLayer()
                .drawBehind {
                    val p = density / 2f
                    var pill = PILL_PAD_X * 2f + DOT_GAP * (slots - 1)
                    for (w in widths) pill += w.value
                    val left = (size.width - pill * p) / 2f
                    drawRoundRect(
                        Color.Black.copy(alpha = 0.4f),
                        topLeft = Offset(left, 0f),
                        size = Size(pill * p, size.height),
                        cornerRadius = CornerRadius(15f * p),
                    )
                    var x = left + PILL_PAD_X * p
                    for (slot in 0 until slots) {
                        val w = widths[slot].value * p
                        val h = heights[slot].value * p
                        val y = (size.height - h) / 2f
                        val r = CornerRadius(h / 2f)
                        drawRoundRect(Color.White.copy(alpha = 0.25f), topLeft = Offset(x, y), size = Size(w, h), cornerRadius = r)
                        if (slot == activeSlot) {
                            val f = fillStep.value / FILL_STEPS.toFloat()
                            drawRoundRect(Color.White, topLeft = Offset(x, y), size = Size(h + (w - h) * f, h), cornerRadius = r)
                        }
                        x += w + DOT_GAP * p
                    }
                },
    )
}

/** The page control's padding and the gap between its dots, in Apple px. */
private const val PILL_PAD_X = 15
private const val PILL_PAD_Y = 8
private const val DOT_GAP = 12

/**
 * The first title shown by the page dots: [previous] unless [active] has moved into the window's
 * end dot (or out of it), keeping a dot of room beyond the active one where there are more titles.
 */
internal fun dotWindowStart(
    count: Int,
    active: Int,
    previous: Int,
): Int =
    when {
        count <= MAX_DOTS -> 0
        active < previous + 1 -> (active - 1).coerceAtLeast(0)
        active > previous + MAX_DOTS - 2 -> (active - MAX_DOTS + 2).coerceAtMost(count - MAX_DOTS)
        else -> previous
    }

/** The hero's protection shades, drawn to this scope's size (see [bakedShade]). */
private fun DrawScope.heroProtection() {
    val w = size.width
    val h = size.height
    val bottomLeft =
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = 0.78f),
            0.55f to Color.Black.copy(alpha = 0.45f),
            1f to Color.Transparent,
            center = Offset(0f, h),
            radius = w * 0.72f,
        )
    val topLeft =
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = 0.6f),
            1f to Color.Transparent,
            center = Offset.Zero,
            radius = w * 0.32f,
        )
    val bottomRight =
        Brush.radialGradient(
            0f to Color.Black.copy(alpha = 0.6f),
            1f to Color.Transparent,
            center = Offset(w, h),
            radius = w * 0.4f,
        )
    val fold =
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.62f to Color.Black.copy(alpha = 0.55f),
            1f to Color.Black,
            startY = h * 0.6f,
            endY = h,
        )
    drawRect(topLeft, size = Size(w * 0.32f, w * 0.32f))
    drawRect(bottomLeft, topLeft = Offset(0f, h - w * 0.72f), size = Size(w * 0.72f, w * 0.72f))
    drawRect(bottomRight, topLeft = Offset(w - w * 0.4f, h - w * 0.4f), size = Size(w * 0.4f, w * 0.4f))
    drawRect(fold, topLeft = Offset(0f, h * 0.6f), size = Size(w, h * 0.4f))
}
