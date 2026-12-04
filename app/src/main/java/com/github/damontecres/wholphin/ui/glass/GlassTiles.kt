package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import org.jellyfin.sdk.model.api.BaseItemKind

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
 * Continue Watching / Up Next tile: 16:9 art (episode still or the show's art), progress bar,
 * and title + "S2, E3 · 24 min left" under it, always shown.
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
    val density = LocalDensity.current.density
    val url =
        remember(item.id, shape) {
            imageUrlService.glassUrl(item, TileArt.UpNext, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt())
        }
    val title = item.tileTitle()
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = title,
        subcaption = item.upNextSubtitle() ?: item.data.productionYear?.toString(),
        captionAlways = true,
        description = listOfNotNull(title, item.upNextSubtitle()).joinToString(", "),
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        Box(Modifier.fillMaxSize().progressBar(item.progressFraction())) {
            if (url != null) GlassImage(url, placeholder = GlassColors.Placeholder) else TitlePlaceholder(title)
        }
    }
}

/** A 2:3 poster; its title fades in under it on focus (Apple's "title only" style). */
@Composable
fun PosterTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    showCaption: Boolean = true,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val shape = LockupShape.Poster
    val url =
        remember(item.id) {
            imageUrlService.glassUrl(item, TileArt.Poster, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt())
        }
    val title = item.tileTitle()
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = if (showCaption) title else null,
        reserveCaption = showCaption,
        description = title,
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        Box(Modifier.fillMaxSize().progressBar(item.progressFraction().takeIf { item.type == BaseItemKind.MOVIE })) {
            if (url != null) GlassImage(url, placeholder = GlassColors.Placeholder) else TitlePlaceholder(title)
        }
    }
}

/** A 16:9 tile for anything else (genres, collections, extras), caption on focus. */
@Composable
fun LandscapeTile(
    item: BaseItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier,
    shape: LockupShape = LockupShape.Landscape,
    caption: String? = item.tileTitle(),
    focusRequester: FocusRequester? = null,
    art: TileArt = TileArt.Landscape,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val url =
        remember(item.id, shape, art) {
            imageUrlService.glassUrl(item, art, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt())
        }
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = caption,
        description = caption ?: item.tileTitle(),
        focusRequester = focusRequester,
        modifier = modifier,
        fill = false,
    ) {
        Box(Modifier.fillMaxSize().progressBar(item.progressFraction())) {
            if (url != null) GlassImage(url, placeholder = GlassColors.Placeholder) else TitlePlaceholder(item.tileTitle())
        }
    }
}

/** A loading tile (Apple's #1D1D1D ground). */
@Composable
fun PlaceholderTile(
    shape: LockupShape,
    modifier: Modifier = Modifier,
    reserveCaption: Boolean = true,
) {
    androidx.compose.foundation.layout.Column(modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .height(shape.h.ap)
                    .fillMaxWidth()
                    .background(GlassColors.Placeholder, RoundedCornerShape(shape.radius.ap)),
        )
        if (reserveCaption) Box(Modifier.height(captionReserve("x", null, false).ap))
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
            BoxWithConstraints(Modifier.align(Alignment.Center).padding(horizontal = 24.ap)) {
                // Never split a word: a word wider than the tile shrinks the whole title to fit.
                val measurer = rememberTextMeasurer()
                val base = GlassType.Headline.bold
                val maxW = constraints.maxWidth
                val style =
                    remember(title, maxW) {
                        val widest = title.split(' ').filter { it.isNotEmpty() }.maxOfOrNull { measurer.measure(it, base).size.width } ?: 0
                        if (widest > maxW && maxW > 0) base.copy(fontSize = base.fontSize * (maxW.toFloat() / widest) * 0.98f) else base
                    }
                Text(
                    text = title,
                    style = style,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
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
    val density = LocalDensity.current.density
    val shape = LockupShape.Person
    val url =
        remember(item.id) {
            imageUrlService.glassUrl(item, TileArt.Poster, (shape.w * 1.1f * density / 2f).toInt(), (shape.h * 1.1f * density / 2f).toInt())
        }
    val name = item.name ?: ""
    Lockup(
        shape = shape,
        onClick = onClick,
        onLongClick = onLongClick,
        onFocus = onFocus,
        caption = name,
        captionAlways = true,
        captionAlign = androidx.compose.ui.text.style.TextAlign.Center,
        description = name,
        focusRequester = focusRequester,
        modifier = modifier,
    ) {
        com.github.damontecres.wholphin.ui.glass.setup.GlassMonogram(name = name, imageUrl = url, modifier = Modifier.fillMaxSize())
    }
}
