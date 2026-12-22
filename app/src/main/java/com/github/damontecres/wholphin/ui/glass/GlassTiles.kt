package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.background
import org.jellyfin.sdk.model.api.ImageType
import com.github.damontecres.wholphin.services.ImageUrlService
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.ui.glass.setup.GlassMonogram
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import org.jellyfin.sdk.model.api.BaseItemKind
import kotlin.math.roundToInt

/**
 * A progress capsule drawn on the art: inset 18 px at the sides and 14 px from the bottom
 * (Apple's tile text inset), 6 px tall, white on white 30 %.
 */
fun Modifier.progressBar(fraction: Float?): Modifier =
    if (fraction == null || fraction <= 0f) {
        this
    } else {
        this.drawWithCache {
            val px = density / 2f
            val h = 6f * px
            val left = 18f * px
            val w = size.width - 2 * left
            val top = size.height - 14f * px - h
            val scrim =
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.55f),
                    startY = size.height * 0.55f,
                    endY = size.height,
                )
            onDrawWithContent {
                drawContent()
                drawRect(scrim, topLeft = Offset(0f, size.height * 0.55f), size = Size(size.width, size.height * 0.45f))
                drawRoundRect(GlassColors.ProgressTrack, Offset(left, top), Size(w, h), CornerRadius(h / 2))
                drawRoundRect(Color.White, Offset(left, top), Size(w * fraction.coerceIn(0.04f, 1f), h), CornerRadius(h / 2))
            }
        }
    }

/** The art's zoom inside a fully focused tile (Lockup draws it at 1.01, +0.015 with focus). */
const val ART_FOCUSED_ZOOM = 1.025f

/**
 * The size in real px a tile's art is fetched and decoded at: the tile fully grown, with the art's
 * own focus zoom, so the focused tile draws its picture about 1:1 instead of enlarging it. Pass
 * the same size to the art's URL and to [GlassImage]'s decodeSize.
 */
fun LockupShape.artSize(density: Float): IntSize {
    val f = scale * ART_FOCUSED_ZOOM * density / 2f
    return IntSize((w * f).roundToInt(), (h * f).roundToInt())
}

/** Title text on the art when there's no picture (Apple's fallback lockup). */
@Composable
private fun TitlePlaceholder(
    title: String,
    style: androidx.compose.ui.text.TextStyle = GlassType.Callout.semibold,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color(0xFF2A2A2C))
                .padding(18.ap),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = title,
            style = style,
            color = GlassColors.LabelSecondary,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Continue Watching / Up Next tile, as the Apple TV app's: the title card, with "S2, E3 · 24 min"
 * and the progress on it. Nothing under it: the card carries the name (written on the tile when
 * there's no card).
 */
@Composable
fun UpNextTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    shape: LockupShape = LockupShape.Landscape,
    focusRequester: FocusRequester? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val artSize = shape.artSize(LocalDensity.current.density)
    val url = remember(item.id, artSize) { imageUrlService.glassUrl(item, TileArt.UpNext, artSize.width, artSize.height) }
    val title = item.tileTitle()
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        description = listOfNotNull(title, item.upNextSubtitle()).joinToString(", "),
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (url != null) {
                GlassImage(url, placeholder = GlassColors.Placeholder, decodeSize = artSize, transformations = FootBlurred)
            } else {
                TitlePlaceholder(title)
            }
            TileFooter(
                text = item.upNextSubtitle(),
                progress = item.progressFraction(),
                title = title.takeIf { url != null && !item.hasTitleCard() },
            )
        }
    }
}

/**
 * A 2:3 poster. No title under it: the poster carries its own (or [TitlePlaceholder] does). Only
 * collections show theirs, on focus, as some of their posters are just a photo of the director.
 */
@Composable
fun PosterTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val shape = LockupShape.Poster
    val artSize = shape.artSize(LocalDensity.current.density)
    val url = remember(item.id, artSize) { imageUrlService.glassUrl(item, TileArt.Poster, artSize.width, artSize.height) }
    val title = item.tileTitle()
    val collection = item.type == BaseItemKind.BOX_SET
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        // Without a poster the name is on the tile already; the room stays, to keep the row level.
        caption = title.takeIf { collection && url != null },
        reserveCaption = collection,
        description = title,
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        Box(Modifier.fillMaxSize().progressBar(item.progressFraction().takeIf { item.type == BaseItemKind.MOVIE })) {
            when {
                url != null -> GlassImage(url, placeholder = GlassColors.Placeholder, decodeSize = artSize)
                collection -> PosterMosaic(item, title, artSize)
                else -> TitlePlaceholder(title)
            }
        }
    }
}

/**
 * A collection with no poster of its own: four of its titles' posters, 2 x 2, with its name on a
 * shade at the foot, so it sits among the other collections' art instead of as a grey box. With
 * fewer than four posters the first one fills the tile; with none, the name on grey as before.
 */
@Composable
private fun PosterMosaic(
    item: BaseItem,
    title: String,
    artSize: IntSize,
) {
    val imageUrlService = LocalImageUrlService.current
    val posters by produceState(imageUrlService.cachedPosterMosaic(item.id), item.id) {
        if (value == null) value = imageUrlService.posterMosaic(item.id)
    }
    val found = posters ?: return Box(Modifier.fillMaxSize().background(GlassColors.Placeholder))
    if (found.isEmpty()) return TitlePlaceholder(title)
    val grid = found.size >= ImageUrlService.MOSAIC_POSTERS
    val cell = if (grid) IntSize(artSize.width / 2, artSize.height / 2) else artSize
    val urls =
        remember(found, cell) {
            found.take(if (grid) 4 else 1).map { (id, tag) ->
                imageUrlService.getItemImageUrl(
                    itemId = id,
                    imageType = ImageType.PRIMARY,
                    fillWidth = cell.width,
                    fillHeight = cell.height,
                    quality = GLASS_IMAGE_QUALITY,
                    tag = tag,
                )
            }
        }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (grid) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.ap)) {
                for (row in 0..1) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.ap)) {
                        for (col in 0..1) {
                            GlassImage(
                                urls[row * 2 + col],
                                Modifier.weight(1f).fillMaxHeight(),
                                placeholder = GlassColors.Placeholder,
                                decodeSize = cell,
                            )
                        }
                    }
                }
            }
        } else {
            GlassImage(urls.first(), placeholder = GlassColors.Placeholder, decodeSize = cell)
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.45f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                text = title,
                style = GlassType.Callout.semibold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.ap, vertical = 18.ap),
            )
        }
    }
}

/**
 * A 16:9 tile for anything else (genres, collections, extras), caption on focus; a film or show
 * with a title card needs none, and only keeps the room so its shelf stays level.
 */
@Composable
fun LandscapeTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    shape: LockupShape = LockupShape.Landscape,
    caption: String? =
        item.tileTitle().takeUnless {
            (item.type == BaseItemKind.MOVIE || item.type == BaseItemKind.SERIES) && item.hasTitleCard()
        },
    focusRequester: FocusRequester? = null,
    art: TileArt = TileArt.Landscape,
) {
    val imageUrlService = LocalImageUrlService.current
    val artSize = shape.artSize(LocalDensity.current.density)
    val url = remember(item.id, artSize, art) { imageUrlService.glassUrl(item, art, artSize.width, artSize.height) }
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = caption,
        reserveCaption = true,
        description = caption ?: item.tileTitle(),
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        Box(Modifier.fillMaxSize().progressBar(item.progressFraction())) {
            if (url != null) GlassImage(url, placeholder = GlassColors.Placeholder, decodeSize = artSize) else TitlePlaceholder(item.tileTitle())
        }
    }
}

/**
 * A loading tile (Apple's #1D1D1D ground), as wide as [shape] unless [modifier] sets a width, so
 * it holds its place in a shelf. [extraHeightPx] keeps room for text a loaded tile shows under
 * its art (an episode's description), so nothing below moves when it arrives.
 */
@Composable
fun PlaceholderTile(
    shape: LockupShape,
    modifier: Modifier = Modifier,
    /** Room for a caption: every tile keeps it but posters, which have none. */
    reserveCaption: Boolean = shape != LockupShape.Poster,
    extraHeightPx: Int = 0,
) {
    Column(modifier = modifier.width(shape.w.ap)) {
        Box(
            modifier =
                Modifier
                    .height(shape.h.ap)
                    .fillMaxWidth()
                    .background(GlassColors.Placeholder, RoundedCornerShape(shape.radius.ap)),
        )
        if (reserveCaption) Box(Modifier.height(captionReserve("x", null, false).ap))
        if (extraHeightPx > 0) Box(Modifier.height(extraHeightPx.ap))
    }
}

/** Shape for a home row by its kind. */
fun shapeFor(
    items: List<BaseItem?>,
    upNext: Boolean,
): LockupShape =
    when {
        upNext -> LockupShape.Landscape
        items.firstOrNull { it != null }?.type in listOf(BaseItemKind.GENRE, BaseItemKind.STUDIO, BaseItemKind.TV_CHANNEL) -> LockupShape.Landscape
        else -> LockupShape.Poster
    }

/**
 * Any item as a grid or shelf tile of [shape]: posters for 2:3, the item's own picture for
 * squares and circles, landscape art for 16:9. Null items (still loading) are placeholders.
 */
@Composable
fun ItemTile(
    item: BaseItem?,
    shape: LockupShape,
    onClick: (BaseItem) -> Unit,
    onLongClick: ((BaseItem) -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    if (item == null) {
        PlaceholderTile(shape, modifier.tileWidth(shape))
        return
    }
    when (shape) {
        LockupShape.Poster -> {
            PosterTile(
                item = item,
                onClick = { onClick(item) },
                onLongClick = onLongClick?.let { { it(item) } },
                onFocus = onFocus,
                focusRequester = focusRequester,
                modifier = modifier,
            )
        }

        LockupShape.Person -> {
            PersonItemTile(
                item = item,
                onClick = { onClick(item) },
                onLongClick = onLongClick?.let { { it(item) } },
                onFocus = onFocus,
                focusRequester = focusRequester,
                modifier = modifier,
            )
        }

        LockupShape.Square -> {
            LandscapeTile(
                item = item,
                onClick = { onClick(item) },
                onLongClick = onLongClick?.let { { it(item) } },
                onFocus = onFocus,
                shape = shape,
                focusRequester = focusRequester,
                art = TileArt.Poster,
                modifier = modifier,
            )
        }

        else -> {
            LandscapeTile(
                item = item,
                onClick = { onClick(item) },
                onLongClick = onLongClick?.let { { it(item) } },
                onFocus = onFocus,
                shape = shape,
                focusRequester = focusRequester,
                modifier = modifier,
            )
        }
    }
}

private fun Modifier.tileWidth(shape: LockupShape): Modifier = this.then(Modifier.width(shape.w.ap))

/**
 * Apple's category tile (genres, studios): the art darkened, the name centred over it in bold
 * white. 16:9, four across.
 */
@Composable
fun CategoryTile(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    shape: LockupShape = LockupShape.Landscape,
    focusRequester: FocusRequester? = null,
) {
    Lockup(
        shape = shape,
        onClick = onClick,
        onFocus = onFocus,
        description = title,
        reserveCaption = false,
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        // The picture darkened 45 % as it's drawn (no black layer over it) and the grey only until
        // it arrives: one layer per tile, not three, for the TV's GPU.
        Box(Modifier.fillMaxSize()) {
            if (imageUrl != null) {
                GlassImage(imageUrl, colorFilter = CategoryShade, placeholder = CategoryEmpty)
            } else {
                Box(Modifier.fillMaxSize().background(CategoryEmpty))
            }
            CategoryTitle(title, shape)
        }
    }
}

/**
 * A studio or network: its logo art as it comes (the art carries the name), or, without art or
 * if it can't load, the name over a dark tile tinted by [tint], laid out as a [CategoryTile].
 */
@Composable
fun StudioTile(
    name: String,
    imageUrl: String?,
    tint: Color,
    onClick: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    var failed by remember(imageUrl) { mutableStateOf(false) }
    Lockup(
        shape = LockupShape.Landscape,
        onClick = onClick,
        onFocus = onFocus,
        description = name,
        reserveCaption = false,
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (imageUrl != null && !failed) {
                GlassImage(imageUrl, placeholder = CategoryEmpty, onError = { failed = true })
            } else {
                Box(Modifier.fillMaxSize().background(tint))
                CategoryTitle(name, LockupShape.Landscape)
            }
        }
    }
}

/**
 * A category tile's name, centred in bold white. Never splits a word: a word wider than the tile
 * shrinks the whole title to fit. The room is the tile less its 24 px insets, known up front, and
 * one measurer serves every tile.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.CategoryTitle(
    title: String,
    shape: LockupShape,
) {
    val maxW = with(LocalDensity.current) { (shape.w - 2 * CATEGORY_INSET_AP).ap.roundToPx() }
    val measurer = sharedTitleMeasurer()
    val style =
        remember(title, maxW) {
            val base = CategoryTitleStyle
            base.copy(fontSize = base.fontSize * categoryTitleScale(title, maxW) { measurer.measure(it, base).size.width })
        }
    Text(
        text = title,
        style = style,
        color = Color.White,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.Center).padding(horizontal = CATEGORY_INSET_AP.ap),
    )
}

/** A category tile's title inset at each side, in Apple px. */
private const val CATEGORY_INSET_AP = 24

/** A category tile's title at full size. */
private val CategoryTitleStyle = GlassType.Headline.bold

/**
 * How much a category title shrinks (1 = not at all) so its widest word fits [maxW], measured by
 * [wordWidth] at full size. Text width follows the font size, so this is the largest size that
 * fits, less 2 % for rounding.
 */
fun categoryTitleScale(
    title: String,
    maxW: Int,
    wordWidth: (String) -> Int,
): Float {
    if (maxW <= 0) return 1f
    val widest = title.split(' ').filter { it.isNotEmpty() }.maxOfOrNull(wordWidth) ?: 0
    return if (widest > maxW) maxW.toFloat() / widest * 0.98f else 1f
}

/** One text measurer for every category tile, made again only if the fonts, density or direction change. */
private object TitleMeasurer {
    private var measurer: TextMeasurer? = null
    private var resolver: FontFamily.Resolver? = null
    private var density: Density? = null
    private var direction: LayoutDirection? = null

    fun get(
        resolver: FontFamily.Resolver,
        density: Density,
        direction: LayoutDirection,
    ): TextMeasurer {
        val m = measurer
        if (m != null && resolver == this.resolver && density == this.density && direction == this.direction) return m
        return TextMeasurer(resolver, density, direction, cacheSize = 32).also {
            measurer = it
            this.resolver = resolver
            this.density = density
            this.direction = direction
        }
    }
}

@Composable
private fun sharedTitleMeasurer(): TextMeasurer {
    val resolver = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    return remember(resolver, density, direction) { TitleMeasurer.get(resolver, density, direction) }
}

/** Black at 45 % over the picture, as a colour matrix. */
private val CategoryShade =
    androidx.compose.ui.graphics.ColorFilter.colorMatrix(
        androidx.compose.ui.graphics.ColorMatrix().apply { setToScale(0.55f, 0.55f, 0.55f, 1f) },
    )

/** The tile's grey (0x2A2A2C) under the same shade. */
private val CategoryEmpty = Color(0xFF171718)

/** A person: Apple's round portrait (a monogram without a photo) with the name always under it. */
@Composable
fun PersonItemTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val imageUrlService = LocalImageUrlService.current
    val shape = LockupShape.Person
    val artSize = shape.artSize(LocalDensity.current.density)
    val url = remember(item.id, artSize) { imageUrlService.glassUrl(item, TileArt.Poster, artSize.width, artSize.height) }
    val name = item.name ?: ""
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = name,
        captionAlways = true,
        captionAlign = TextAlign.Center,
        description = name,
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        PersonPicture(name = name, url = url, decodeSize = artSize)
    }
}

/**
 * A person's picture for a round tile: the photo, over the tile's grey while it loads, or their
 * monogram (as tvOS shows) when there's no photo or it can't be loaded. Nothing is drawn under a
 * photo once it's there.
 */
@Composable
fun PersonPicture(
    name: String?,
    url: String?,
    decodeSize: IntSize?,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    var failed by remember(url) { mutableStateOf(false) }
    if (url == null || failed) {
        GlassMonogram(name = name, imageUrl = null, modifier = modifier)
    } else {
        GlassImage(url, modifier, placeholder = GlassColors.Placeholder, decodeSize = decodeSize, onError = { failed = true })
    }
}
