package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.ui.graphics.CompositingStrategy
import com.github.damontecres.wholphin.ui.glass.bakedShade
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.TrailerDialog
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassColors
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.LocalShelfRestore
import com.github.damontecres.wholphin.ui.glass.GlassMotion
import com.github.damontecres.wholphin.ui.glass.GlassScrollColumn
import com.github.damontecres.wholphin.ui.glass.GlassScrollState
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.home.RatingBox
import com.github.damontecres.wholphin.ui.glass.rememberGlassScrollState
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.tryRequestFocus
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/*
 * The Apple TV app's product page (tvOS 26, research R5): full-bleed key art with the title logo,
 * a header line, the description, a metadata/badge line and one row of buttons bottom-left,
 * "Starring / Director" bottom-right, and the next shelf peeking in at the bottom. Below the fold
 * come the shelves (Episodes, Trailers, Bonus Content, Related, Cast & Crew), then About and
 * Information. The page scrolls itself on Apple's product spring (c 20 / k 100).
 */

/** The hero is this tall, so the first shelf's tiles start at y = 1038 (40 px peek). */
const val PRODUCT_HERO_H = 966

/** Moving down from the hero puts the first shelf's title this far from the top. */
private const val FIRST_SHELF_TOP = 48

/** A section below the hero. [content] gets the modifier that wires it into the page scroll. */
@Stable
class ProductSection(
    val key: String,
    val focusRequester: FocusRequester = FocusRequester(),
    /** Where the section's tiles are centred, measured from its top (shelf header + half a tile). */
    val focusCentrePx: Int,
    /** Hung on the section's shelf's last-focused tile (see [LocalShelfRestore]). */
    val tileFocus: FocusRequester = FocusRequester(),
    /** Puts focus back where it was inside the section, when its own restorer can't (true if done). */
    val restoreFocus: (() -> Boolean)? = null,
    val content: @Composable (Modifier) -> Unit,
)

/**
 * Each section's focus requesters, kept by key. A section list rebuilt when a shelf arrives then
 * hands the shelves the same requesters, so their focus wiring and restore points stay put.
 */
@Stable
class SectionFocus {
    private val requesters = HashMap<String, Pair<FocusRequester, FocusRequester>>()

    /** The section's own requester and the one hung on its last-focused tile. */
    fun of(key: String): Pair<FocusRequester, FocusRequester> = requesters.getOrPut(key) { FocusRequester() to FocusRequester() }

    /** A [ProductSection] using this key's requesters ([tileFocus] replaces the tile one). */
    fun section(
        key: String,
        focusCentrePx: Int,
        tileFocus: FocusRequester? = null,
        restoreFocus: (() -> Boolean)? = null,
        content: @Composable (Modifier) -> Unit,
    ): ProductSection {
        val (own, tile) = of(key)
        return ProductSection(
            key = key,
            focusRequester = own,
            focusCentrePx = focusCentrePx,
            tileFocus = tileFocus ?: tile,
            restoreFocus = restoreFocus,
            content = content,
        )
    }
}

@Composable
fun rememberSectionFocus(): SectionFocus = remember { SectionFocus() }

/**
 * The page frame: art behind, the hero and [sections] in a column that scrolls by itself.
 * [playFocus] gets focus when the page opens (or focus goes back to the section last used).
 */
@Composable
fun GlassProductPage(
    backdropUrl: String?,
    hero: @Composable (Modifier) -> Unit,
    sections: List<ProductSection>,
    playFocus: FocusRequester,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    scrollState: GlassScrollState = rememberGlassScrollState(),
    /** The hero's height in Apple px ([PRODUCT_HERO_H] for key-art pages). */
    heroHeightPx: Int = PRODUCT_HERO_H,
    /**
     * Where the first section's title goes when it takes focus; null leaves the page where it
     * is (a short header with the first shelf already in full view).
     */
    firstSectionTopPx: Int? = FIRST_SHELF_TOP,
) {
    val px = LocalDensity.current.density / 2f
    val scope = rememberCoroutineScope()
    // Each section's top in the column, by key (filled in as the sections are placed).
    val tops = remember { HashMap<String, Int>() }
    // The section focus was last in, by key: shelves load one by one and can come and go when
    // the page reloads on return, so an index would drift.
    var lastKey by rememberSaveable { mutableStateOf<String?>(null) }
    val currentSections by rememberUpdatedState(sections)

    fun scrollTo(target: Int) {
        scrollState.scrollTo(scope, target.toFloat(), GlassMotion.productScroll(), delayFrames = 4)
    }

    fun targetFor(i: Int): Int {
        val list = currentSections
        val first = firstSectionTopPx?.let { ((heroHeightPx - it) * px).roundToInt() } ?: 0
        if (i == 0) return first
        // The last section shows the bottom of the page (Information under it).
        if (i == list.lastIndex) return Int.MAX_VALUE / 2
        val s = list[i]
        val centre = (tops[s.key] ?: 0) + s.focusCentrePx * px
        return (centre - GlassLayout.FOCUS_CENTRE_Y * px).roundToInt().coerceAtLeast(first)
    }

    // First focus: Play, or back to the section the user left (and the tile in it).
    LaunchedEffect(Unit) {
        val key = lastKey
        val back =
            key?.let { k ->
                withTimeoutOrNull(1500) {
                    snapshotFlow { currentSections.firstOrNull { it.key == k } }.filterNotNull().first()
                }
            }
        if (back != null) withFrameNanos { }
        val restored =
            back != null &&
                (
                    (back.restoreFocus?.invoke() ?: runCatching { back.tileFocus.requestFocus() }.getOrDefault(false)) ||
                        back.focusRequester.tryRequestFocus()
                )
        if (!restored) {
            // A frame first, so a shelf's tiles (laid out lazily) exist when it is the target.
            withFrameNanos { }
            playFocus.tryRequestFocus()
        }
    }

    // A shelf that arrives (or goes) above the section in use moves it down the page: once the
    // page has been laid out again, scroll that section back to where it was.
    val keys = remember(sections) { sections.map { it.key } }
    val keysBefore = remember { arrayOf(keys) }
    LaunchedEffect(keys) {
        val before = keysBefore[0]
        keysBefore[0] = keys
        val k = lastKey ?: return@LaunchedEffect
        val i = keys.indexOf(k)
        if (i >= 0 && before.indexOf(k) >= 0 && i != before.indexOf(k)) {
            withFrameNanos { }
            scrollTo(targetFor(i))
        }
    }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(GlassColors.Background),
    ) {
        if (backdropUrl != null) ProductBackdrop(url = backdropUrl, scrollPx = { scrollState.value })
        GlassScrollColumn(state = scrollState) {
            hero(
                Modifier
                    // The hero fades as it leaves, so no half-cut buttons sit at the top.
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        val gone = (heroHeightPx - (firstSectionTopPx ?: FIRST_SHELF_TOP)) * px
                        alpha = (1f - (scrollState.value - gone * 0.55f) / (gone * 0.4f)).coerceIn(0f, 1f)
                    }.onFocusChanged {
                        if (it.hasFocus) {
                            lastKey = null
                            scrollTo(0)
                        }
                    },
            )
            sections.forEach { section ->
                androidx.compose.runtime.key(section.key) {
                    // Made once per section, so when another shelf arrives an unchanged one is
                    // skipped rather than rebuilt.
                    val wiring =
                        remember(section) {
                            Modifier
                                .padding(bottom = GlassLayout.SHELF_BOTTOM.ap)
                                .onPlaced { tops[section.key] = it.positionInParent().y.roundToInt() }
                                .onFocusChanged {
                                    if (it.hasFocus) {
                                        lastKey = section.key
                                        val i = currentSections.indexOfFirst { s -> s.key == section.key }
                                        if (i >= 0) scrollTo(targetFor(i))
                                    }
                                }.focusRequester(section.focusRequester)
                                .focusRestorer()
                                .focusGroup()
                        }
                    androidx.compose.runtime.CompositionLocalProvider(LocalShelfRestore provides section.tileFocus) {
                        section.content(wiring)
                    }
                }
            }
            footer?.invoke()
            Spacer(Modifier.height(GlassLayout.SAFE_Y.ap))
        }
    }
}

/**
 * Key art behind the page: Apple's dark gradient from the bottom-left (no blur), a fade to black
 * under the fold, and as the page scrolls the art rises by up to 120 px and dims by 75 % (enough
 * for the episode and cast text below to read cleanly over bright art).
 */
@Composable
fun ProductBackdrop(
    url: String?,
    scrollPx: () -> Float,
    modifier: Modifier = Modifier,
) {
    val px = LocalDensity.current.density / 2f
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = scrollPx().coerceAtLeast(0f)
                    translationY = -(s.coerceAtMost(900f * px) / (900f * px)) * 120f * px
                },
    ) {
        // Darkened as the page scrolls by drawing the picture less opaque over the black below
        // (the shades are pure black, so it's the same as a black layer, one pass fewer).
        GlassImage(
            url = url,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            fadeMs = 300,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val s = scrollPx().coerceAtLeast(0f)
                    alpha = 1f - (s / ((PRODUCT_HERO_H - FIRST_SHELF_TOP) * px)).coerceIn(0f, 1f) * 0.75f
                },
        )
        // The text side's shades, baked into a picture (multi-stop gradients are slow on the TV).
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .bakedShade("product-protection") { productProtection() },
        )
    }
}

/**
 * The hero block: [PRODUCT_HERO_H] tall, laid out bottom-up so the buttons always sit at
 * y 890–956 whatever the description's length. Logo (or bold title) → header line and age box →
 * description (60 % white, up to 4 lines, 663 px wide) → metadata and badges → buttons.
 * "Starring / Director" goes bottom-right.
 */
@Composable
fun ProductHero(
    logoItem: BaseItem,
    title: String,
    header: String?,
    rating: String?,
    description: String?,
    modifier: Modifier = Modifier,
    above: (@Composable () -> Unit)? = null,
    metadata: (@Composable RowScope.() -> Unit)? = null,
    credits: List<Pair<String, String>> = emptyList(),
    descriptionLines: Int = 4,
    buttons: @Composable RowScope.() -> Unit,
) {
    val imageUrlService = LocalImageUrlService.current
    // The Home hero's size, so arriving from it the logo is already in memory (the box is 560 x 190).
    val logo = remember(logoItem.id) { imageUrlService.glassUrl(logoItem, TileArt.Logo, 600, 220) }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(PRODUCT_HERO_H.ap),
    ) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = GlassLayout.SAFE_X.ap, bottom = (PRODUCT_HERO_H - 956).ap),
        ) {
            Box(
                modifier =
                    // A logo fits Apple's box; a text title may run wider so names stay whole.
                    if (logo != null) Modifier.width(560.ap).heightIn(max = 190.ap) else Modifier.widthIn(max = 1100.ap),
                contentAlignment = Alignment.BottomStart,
            ) {
                if (logo != null) {
                    GlassImage(
                        url = logo,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        modifier = Modifier.fillMaxWidth().height(190.ap),
                        fadeMs = 300,
                    )
                } else {
                    Text(
                        text = title,
                        style = GlassType.Title1.bold,
                        color = GlassColors.Label,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            above?.invoke()
            if (!header.isNullOrBlank() || !rating.isNullOrBlank()) {
                Row(
                    modifier = Modifier.padding(top = 18.ap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.ap),
                ) {
                    if (!header.isNullOrBlank()) {
                        Text(
                            text = header,
                            style = GlassType.Body.semibold,
                            color = GlassColors.Description,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 1000.ap),
                        )
                    }
                    if (!rating.isNullOrBlank()) RatingBox(rating)
                }
            }
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = GlassType.Caption1.copy(lineHeight = 30.asp),
                    color = GlassColors.Description,
                    maxLines = descriptionLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .padding(top = 22.ap)
                            .width(663.ap),
                )
            }
            if (metadata != null) {
                Row(
                    modifier = Modifier.padding(top = 24.ap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.ap),
                    content = metadata,
                )
            }
            Row(
                modifier =
                    Modifier
                        .padding(top = 36.ap)
                        // Back up from a shelf returns to the button you left, as tvOS does,
                        // not whichever sits nearest above the tile.
                        .focusRestorer()
                        .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(24.ap),
                verticalAlignment = Alignment.CenterVertically,
                content = buttons,
            )
        }
        if (credits.isNotEmpty()) {
            Column(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = GlassLayout.SAFE_X.ap, bottom = (PRODUCT_HERO_H - 956).ap)
                        .widthIn(max = 780.ap),
                verticalArrangement = Arrangement.spacedBy(6.ap),
            ) {
                credits.forEach { (label, names) ->
                    Text(
                        text = creditLine(label, names),
                        style = GlassType.Caption1,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun creditLine(
    label: String,
    names: String,
): AnnotatedString =
    buildAnnotatedString {
        withStyle(SpanStyle(color = GlassColors.Description, fontWeight = FontWeight.SemiBold)) { append(label) }
        append("  ")
        withStyle(SpanStyle(color = GlassColors.Label.copy(alpha = 0.85f))) { append(names) }
    }

/** Metadata text in the badge line ("2016 · 1 hr 57 min"). */
@Composable
fun MetadataText(text: String) {
    Text(text = text, style = GlassType.Caption1.semibold, color = GlassColors.Description, maxLines = 1)
}

/** One of Apple's outlined badges ("4K", "Dolby Vision", "CC"), with a soft 45 % outline. */
@Composable
fun ProductBadge(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .border(2.ap, GlassColors.Description.copy(alpha = 0.45f), RoundedCornerShape(5.ap))
                .padding(horizontal = 8.ap, vertical = 1.ap),
    ) {
        Text(text = text, style = GlassType.Caption2.semibold, color = GlassColors.Description, maxLines = 1)
    }
}

/** A critic score: a small red tomato disc and "94%", as Apple shows Rotten Tomatoes. */
@Composable
fun CriticScore(percent: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.ap)) {
        Box(
            modifier =
                Modifier
                    .width(22.ap)
                    .height(22.ap)
                    .drawWithCache {
                        val fresh = percent >= 60
                        val c = if (fresh) Color(0xFFFA320A) else Color(0xFF0AC855)
                        onDrawBehind {
                            drawCircle(c, radius = size.minDimension / 2f)
                            if (fresh) {
                                drawCircle(Color(0xFF00912D), radius = size.minDimension / 6f, center = Offset(size.width / 2f, size.height * 0.12f))
                            }
                        }
                    },
        )
        MetadataText("$percent%")
    }
}

/**
 * The hero's trailer button. It is there from the first frame when the title has trailers, even
 * while the title's own trailer files are still loading ([pending]), so the buttons beside it
 * never shift; a press then waits for them. One trailer plays at once, several open a menu.
 */
@Composable
fun HeroTrailerButton(
    trailers: List<Trailer>,
    pending: Boolean,
    awaitTrailers: suspend () -> List<Trailer>,
    trailerOnClick: (Trailer) -> Unit,
) {
    if (trailers.isEmpty() && !pending) return
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf<List<Trailer>>(emptyList()) }
    var waiting by remember { mutableStateOf(false) }

    fun open(list: List<Trailer>) {
        when {
            list.size == 1 -> trailerOnClick(list.first())
            list.size > 1 -> choosing = list
        }
    }
    GlassCircleButton(
        style = GlassStyle.Inset,
        icon = GlassIcons.Film,
        description = if (trailers.size > 1) "Trailers" else "Trailer",
        onClick = {
            if (!pending) {
                open(trailers)
            } else if (!waiting) {
                waiting = true
                scope.launch {
                    try {
                        open(awaitTrailers())
                    } finally {
                        waiting = false
                    }
                }
            }
        },
        sizePx = 66,
    )
    if (choosing.isNotEmpty()) {
        TrailerDialog(
            onDismissRequest = { choosing = emptyList() },
            trailers = choosing,
            onClick = {
                choosing = emptyList()
                trailerOnClick(it)
            },
        )
    }
}

/** A plain section title (Apple's shelf header) for blocks that aren't rows. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = GlassType.Callout.bold,
        color = GlassColors.Label,
        maxLines = 1,
        modifier =
            modifier.padding(
                start = GlassLayout.SAFE_X.ap,
                top = GlassLayout.SHELF_HEADER_TOP.ap,
                bottom = GlassLayout.SHELF_HEADER_BOTTOM.ap,
            ),
    )
}

/** Apple's "Information" block: label over value, in up to four columns. */
@Composable
fun InformationBlock(
    title: String,
    rows: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
) {
    if (rows.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth().padding(top = 30.ap)) {
        SectionTitle(title)
        val columns = 4
        val perColumn = (rows.size + columns - 1) / columns
        Row(
            modifier = Modifier.padding(horizontal = GlassLayout.SAFE_X.ap),
            horizontalArrangement = Arrangement.spacedBy(40.ap),
        ) {
            rows.chunked(perColumn.coerceAtLeast(1)).forEach { chunk ->
                Column(
                    modifier = Modifier.width(410.ap),
                    verticalArrangement = Arrangement.spacedBy(24.ap),
                ) {
                    chunk.forEach { (label, value) ->
                        Column {
                            Text(label, style = GlassType.Caption1.semibold, color = GlassColors.Label, maxLines = 1)
                            Text(
                                value,
                                style = GlassType.Caption1,
                                color = GlassColors.LabelSecondary,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.ap),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Glass platter used for About and ratings cards. */
fun Modifier.platter(radiusPx: Int = 20): Modifier =
    this.background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(radiusPx.ap))

/** The product page's shades, drawn to this scope's size (see [bakedShade]). */
private fun DrawScope.productProtection() {
    val w = size.width
    val h = size.height
    // The text side: black 80 % at the left fading out by 60 % across.
    val left =
        Brush.horizontalGradient(
            0f to Color.Black.copy(alpha = 0.80f),
            0.35f to Color.Black.copy(alpha = 0.55f),
            0.62f to Color.Transparent,
            endX = w,
        )
    val bottom =
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.55f to Color.Black.copy(alpha = 0.55f),
            1f to Color.Black.copy(alpha = 0.92f),
            startY = h * 0.45f,
            endY = h,
        )
    val top =
        Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.35f),
            1f to Color.Transparent,
            endY = h * 0.22f,
        )
    drawRect(top, size = Size(w, h * 0.22f))
    drawRect(left)
    drawRect(bottom, topLeft = Offset(0f, h * 0.45f), size = Size(w, h * 0.55f))
}
