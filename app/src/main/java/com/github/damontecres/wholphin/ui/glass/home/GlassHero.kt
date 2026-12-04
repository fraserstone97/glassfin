package com.github.damontecres.wholphin.ui.glass.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.bakedShade
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassSounds
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.headerLine
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

    val index: Int get() = if (count == 0) 0 else Math.floorMod(pos.targetValue.roundToInt(), count)

    /** Signed distance of slide i from the current position, wrapped round the carousel. */
    fun offsetOf(i: Int): Float {
        if (count == 0) return 0f
        var d = (i - pos.value) % count
        if (d > count / 2f) d -= count
        if (d < -count / 2f) d += count
        return d
    }

    /** This slide or either neighbour of the one in front (by target, so it changes per step). */
    fun isNeighbour(i: Int): Boolean {
        if (count <= 3) return true
        val d = Math.floorMod(i - index, count)
        return d == 0 || d == 1 || d == count - 1
    }

    suspend fun step(by: Int) {
        if (count < 2) return
        fill.snapTo(0f)
        val target = floor(pos.targetValue + 0.5f) + by
        pos.animateTo(target, GlassMotion.productScroll())
        // Keep the number small so wrapping never drifts.
        if (abs(pos.value) > count * 100) pos.snapTo(Math.floorMod(pos.value.roundToInt(), count).toFloat())
    }

    /** Finishes a change that was cut off partway, so two titles are never left half-blended. */
    suspend fun settle() {
        if (count < 2 || pos.isRunning) return
        val whole = floor(pos.value + 0.5f)
        if (pos.value != whole) pos.animateTo(whole, GlassMotion.productScroll())
    }
}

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
    val density = LocalDensity.current.density
    val px = density / 2f
    val screenW = GlassLayout.SCREEN_W * px
    val screenH = GlassLayout.SCREEN_H * px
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
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val s = scrollPx().coerceAtLeast(0)
                        alpha = 1f - (s / (GlassLayout.HERO_FIRST_SHELF_SCROLL * px)).coerceIn(0f, 1f) * 0.62f
                    },
        ) {
        slides.forEachIndexed { i, slide ->
            // Only this slide and its neighbours are composed; positions are read at draw time.
            if (state.isNeighbour(i) && !GlassDebug.skip("heroimg")) {
                val url = remember(slide.item.id) { imageUrlService.glassUrl(slide.item, TileArt.Backdrop, screenW.toInt(), screenH.toInt()) }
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
                                    val o = state.offsetOf(i) * screenW
                                    // The window moves o; the picture inside moves only 0.198 o.
                                    translationX = -o * (1f - 380f / 1920f)
                                }.drawWithCache {
                                    onDrawWithContent {
                                        drawContent()
                                        val dim = (abs(state.offsetOf(i)) / 1.5f).coerceIn(0f, 0.67f)
                                        if (dim > 0f) drawRect(Color.Black, alpha = dim)
                                    }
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

/**
 * The hero's foreground, laid out in the page's scroll column (888 px tall, so the first shelf
 * starts at y = 888): logo, header line, description, buttons and page dots. The text of each
 * slide stays put and cross-fades within 192 px of slide travel.
 *
 * Moving between titles (stepping right across the buttons to reach the next title was clumsy):
 * Down from the buttons lands on the page dots, where Left and Right flip through the
 * titles, with Apple's hero chevrons at the screen edges while the dots have focus. Left at Play
 * and Right at the last button still flip too. Up from the shelves skips the dots and lands on the
 * button last used.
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
    /** Down from the page dots: focus the first shelf; false leaves it to the focus search. */
    onDownFromDots: () -> Boolean = { false },
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var focusedButton by remember { mutableIntStateOf(0) }
    val buttonsFocus = remember { FocusRequester() }
    var dotsFocused by remember { mutableStateOf(false) }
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
        // Text for every nearby slide, cross-faded by its distance.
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
                                scope.launch { state.step(-1) }
                                true
                            }

                            ev.key == Key.DirectionRight && focusedButton == 2 -> {
                                scope.launch { state.step(1) }
                                true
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
                text = "More Info",
                icon = Icons.Outlined.Info,
                onClick = { onOpen(current) },
                onFocus = {
                    focusedButton = 1
                    onFocus()
                },
            )
            GlassCircleButton(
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
        HeroChevrons(visible = dotsFocused && slides.size > 1, modifier = Modifier.align(Alignment.Center))
        if (slides.size > 1) {
            PageDots(
                count = slides.size,
                state = state,
                focused = dotsFocused,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = (888 - 886).ap)
                        .onFocusChanged { dotsFocused = it.isFocused }
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val by =
                                when (ev.key) {
                                    Key.DirectionLeft -> -1
                                    Key.DirectionRight -> 1
                                    // Down always lands on the first shelf (its remembered tile, or
                                    // the first), not on whichever tile sits nearest the dots.
                                    Key.DirectionDown -> return@onPreviewKeyEvent onDownFromDots()
                                    else -> return@onPreviewKeyEvent false
                                }
                            state.keyPresses++
                            GlassSounds.move(context, if (by < 0) 0.3f else 0.7f)
                            scope.launch { state.step(by) }
                            true
                        }.focusable(),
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
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(200, easing = LinearEasing), label = "chevrons")
    if (alpha == 0f) return
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 40.ap)
                .graphicsLayer { this.alpha = alpha },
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
    val dto = slide.item.data
    val logo = remember(slide.item.id) { imageUrlService.glassUrl(slide.item, TileArt.Logo, 600, 220) }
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
                    .widthIn(max = 600.ap)
                    .heightIn(max = 200.ap)
                    .height(200.ap)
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
            dto.officialRating?.takeIf { it.isNotBlank() }?.let { RatingBox(it) }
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

/** An outlined age rating box, as Apple draws "15" or "TV-MA" after the header line. */
@Composable
fun RatingBox(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .border(2.ap, GlassColors.Description, RoundedCornerShape(5.ap))
                .padding(horizontal = 8.ap, vertical = 1.ap),
    ) {
        Text(
            text = text.replace(Regex("^[A-Z]{2}-"), ""),
            style = GlassType.Caption2.semibold,
            color = GlassColors.Description,
            maxLines = 1,
        )
    }
}

/**
 * Apple's page control: 10 px dots 12 px apart, the active one a 30 px pill filling white as
 * the slide's timer runs, inactive ones white 25 %, on a black 40 % pill (padding 15 × 8,
 * radius 15). Width changes take 280 ms, moving between dots 200 ms. Focused (Glassfin: the dots
 * flip titles), the pill grows 15 % and turns frosted white, like a focused glass button.
 */
@Composable
fun PageDots(
    count: Int,
    state: HeroState,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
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
    val lift by animateFloatAsState(
        if (focused) 1f else 0f,
        tween(if (focused) GlassMotion.BUTTON_IN_MS else GlassMotion.BUTTON_OUT_MS),
        label = "dotsFocus",
    )
    Row(
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = 1f + 0.15f * lift
                    scaleY = 1f + 0.15f * lift
                }.drawWithCache {
                    val r = androidx.compose.ui.geometry.CornerRadius(15f * density / 2f)
                    onDrawBehind {
                        drawRoundRect(Color.Black.copy(alpha = 0.4f * (1f - lift)), cornerRadius = r)
                        if (lift > 0f) drawRoundRect(Color.White.copy(alpha = 0.28f * lift), cornerRadius = r)
                    }
                }.padding(horizontal = 15.ap, vertical = 8.ap),
        horizontalArrangement = Arrangement.spacedBy(12.ap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(slots) { slot ->
            val i = start + slot
            val isActive = i == active
            val moreBeyond = (slot == 0 && start > 0) || (slot == slots - 1 && start + slots < count)
            val w by animateFloatAsState(if (isActive) 30f else if (moreBeyond) 6f else 10f, tween(280, easing = LinearEasing), label = "dot")
            val h by animateFloatAsState(if (moreBeyond && !isActive) 6f else 10f, tween(280, easing = LinearEasing), label = "dotH")
            Box(
                modifier =
                    Modifier
                        .size(width = w.ap, height = h.ap)
                        .drawWithCache {
                            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                            onDrawBehind {
                                drawRoundRect(Color.White.copy(alpha = 0.25f), cornerRadius = r)
                                if (isActive) {
                                    val f = state.fill.value.coerceIn(0f, 1f)
                                    drawRoundRect(
                                        Color.White,
                                        size = Size(size.height + (size.width - size.height) * f, size.height),
                                        cornerRadius = r,
                                    )
                                }
                            }
                        },
            )
        }
    }
}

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
