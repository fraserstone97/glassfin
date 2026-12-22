package com.github.damontecres.wholphin.ui.glass

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.transform.Transformation
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.ImageUrlService
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType

/** Image quality, as in Glass Home: quick but high-res. */
const val GLASS_IMAGE_QUALITY = 88

/**
 * Art for tiles, heroes and pages. New images fade in over Apple's 240 ms (linear); ones already
 * in memory appear at once.
 */
@Composable
fun GlassImage(
    url: String?,
    modifier: Modifier = Modifier.fillMaxSize(),
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    fadeMs: Int = GlassMotion.IMAGE_FADE_MS,
    contentDescription: String? = null,
    transformations: List<Transformation> = emptyList(),
    /** Applied as the picture is drawn: a shade costs nothing extra this way. */
    colorFilter: ColorFilter? = null,
    /** Shown until the picture arrives (and if it can't), so the tile needs no fill under it. */
    placeholder: Color? = null,
    /**
     * The size in real px to decode the picture at: the size its URL asks the server for, so the
     * download is used as it comes instead of being scaled down to the layout size. Null decodes
     * at the layout size.
     */
    decodeSize: IntSize? = null,
    /** Called if the picture can't be loaded. */
    onError: (() -> Unit)? = null,
) {
    if (url == null) return
    val context = LocalContext.current
    val request =
        remember(url, fadeMs, transformations, decodeSize, contentScale) {
            ImageRequest
                .Builder(context)
                .data(url)
                .crossfade(fadeMs)
                .apply { if (transformations.isNotEmpty()) transformations(transformations) }
                .apply {
                    if (decodeSize != null && decodeSize.width > 0 && decodeSize.height > 0) {
                        size(decodeSize.width, decodeSize.height)
                        precision(Precision.EXACT)
                        scale(if (contentScale == ContentScale.Fit || contentScale == ContentScale.Inside) Scale.FIT else Scale.FILL)
                    }
                }.build()
        }
    val fill = remember(placeholder) { placeholder?.let { ColorPainter(it) } }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        contentScale = contentScale,
        alignment = alignment,
        modifier = modifier,
        placeholder = fill,
        error = fill,
        onError = if (onError != null) { _ -> onError() } else null,
        colorFilter = colorFilter,
    )
}

/** Which art a tile shows. */
enum class TileArt {
    /** 2:3 poster (Primary; series poster for episodes). */
    Poster,

    /** 16:9 landscape: Thumb, else backdrop; episodes and extras their own still. */
    Landscape,

    /** 16:9 for Continue Watching: the title card (for an episode, its show's), else [Landscape]. */
    UpNext,

    /** Full-screen backdrop. */
    Backdrop,

    /** Transparent title logo. */
    Logo,
}

/** Whether [TileArt.UpNext] finds a title card (a Thumb, which carries the name) for this item. */
fun BaseItem.hasTitleCard(): Boolean =
    if (type == BaseItemKind.EPISODE) {
        data.seriesThumbImageTag != null || data.parentThumbImageTag != null
    } else {
        data.imageTags?.get(ImageType.THUMB) != null
    }

/**
 * URL for an item's art, sized for where it's drawn ([w]×[h] real px) at Glassfin's quality.
 */
fun ImageUrlService.glassUrl(
    item: BaseItem,
    art: TileArt,
    w: Int,
    h: Int,
): String? {
    val dto = item.data
    fun url(
        id: java.util.UUID?,
        type: ImageType,
        tag: String?,
        index: Int? = null,
    ): String? =
        id?.let {
            getItemImageUrl(
                itemId = it,
                imageType = type,
                fillWidth = w,
                fillHeight = h,
                quality = GLASS_IMAGE_QUALITY,
                tag = tag,
                imageIndex = index,
            )
        }

    val isEpisode = item.type == BaseItemKind.EPISODE || item.type == BaseItemKind.SEASON
    return when (art) {
        TileArt.Poster -> {
            if (isEpisode && dto.seriesId != null) {
                url(dto.seriesId, ImageType.PRIMARY, dto.seriesPrimaryImageTag)
            } else if (dto.imageTags?.get(ImageType.PRIMARY) != null) {
                url(dto.id, ImageType.PRIMARY, dto.imageTags?.get(ImageType.PRIMARY))
            } else {
                null
            }
        }

        TileArt.UpNext -> {
            when {
                item.type == BaseItemKind.EPISODE && dto.seriesId != null && dto.seriesThumbImageTag != null -> {
                    url(dto.seriesId, ImageType.THUMB, dto.seriesThumbImageTag)
                }

                item.type == BaseItemKind.EPISODE && dto.parentThumbItemId != null && dto.parentThumbImageTag != null -> {
                    url(dto.parentThumbItemId, ImageType.THUMB, dto.parentThumbImageTag)
                }

                else -> {
                    glassUrl(item, TileArt.Landscape, w, h)
                }
            }
        }

        TileArt.Landscape -> {
            // Episodes and extras (featurettes, interviews, plain videos) have a frame of their
            // own as Primary: that, not the show's art, which every one of them would share.
            val ownFrame = item.type == BaseItemKind.EPISODE || item.type == BaseItemKind.VIDEO || dto.extraType != null
            when {
                ownFrame && dto.imageTags?.get(ImageType.PRIMARY) != null -> {
                    url(dto.id, ImageType.PRIMARY, dto.imageTags?.get(ImageType.PRIMARY))
                }

                dto.imageTags?.get(ImageType.THUMB) != null -> {
                    url(dto.id, ImageType.THUMB, dto.imageTags?.get(ImageType.THUMB))
                }

                dto.parentThumbItemId != null && dto.parentThumbImageTag != null -> {
                    url(dto.parentThumbItemId, ImageType.THUMB, dto.parentThumbImageTag)
                }

                !dto.backdropImageTags.isNullOrEmpty() -> {
                    url(dto.id, ImageType.BACKDROP, dto.backdropImageTags?.firstOrNull(), 0)
                }

                dto.parentBackdropItemId != null && !dto.parentBackdropImageTags.isNullOrEmpty() -> {
                    url(dto.parentBackdropItemId, ImageType.BACKDROP, dto.parentBackdropImageTags?.firstOrNull(), 0)
                }

                dto.imageTags?.get(ImageType.PRIMARY) != null -> {
                    url(dto.id, ImageType.PRIMARY, dto.imageTags?.get(ImageType.PRIMARY))
                }

                else -> {
                    null
                }
            }
        }

        TileArt.Backdrop -> {
            when {
                !dto.backdropImageTags.isNullOrEmpty() -> {
                    url(dto.id, ImageType.BACKDROP, dto.backdropImageTags?.firstOrNull(), 0)
                }

                dto.parentBackdropItemId != null && !dto.parentBackdropImageTags.isNullOrEmpty() -> {
                    url(dto.parentBackdropItemId, ImageType.BACKDROP, dto.parentBackdropImageTags?.firstOrNull(), 0)
                }

                isEpisode && dto.seriesId != null -> {
                    url(dto.seriesId, ImageType.BACKDROP, null, 0)
                }

                dto.imageTags?.get(ImageType.PRIMARY) != null -> {
                    url(dto.id, ImageType.PRIMARY, dto.imageTags?.get(ImageType.PRIMARY))
                }

                else -> {
                    null
                }
            }
        }

        TileArt.Logo -> {
            when {
                dto.imageTags?.get(ImageType.LOGO) != null -> {
                    getItemImageUrl(
                        itemId = dto.id,
                        imageType = ImageType.LOGO,
                        maxWidth = w,
                        maxHeight = h,
                        quality = GLASS_IMAGE_QUALITY,
                        tag = dto.imageTags?.get(ImageType.LOGO),
                    )
                }

                dto.parentLogoItemId != null && dto.parentLogoImageTag != null -> {
                    getItemImageUrl(
                        itemId = dto.parentLogoItemId!!,
                        imageType = ImageType.LOGO,
                        maxWidth = w,
                        maxHeight = h,
                        quality = GLASS_IMAGE_QUALITY,
                        tag = dto.parentLogoImageTag,
                    )
                }

                isEpisode && dto.seriesId != null -> {
                    getItemImageUrl(
                        itemId = dto.seriesId!!,
                        imageType = ImageType.LOGO,
                        maxWidth = w,
                        maxHeight = h,
                        quality = GLASS_IMAGE_QUALITY,
                    )
                }

                else -> {
                    null
                }
            }
        }
    }
}
