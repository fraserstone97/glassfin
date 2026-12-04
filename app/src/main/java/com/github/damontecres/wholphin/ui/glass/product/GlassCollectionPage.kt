package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassLayout
import com.github.damontecres.wholphin.ui.glass.GlassShelf
import com.github.damontecres.wholphin.ui.glass.ItemTile
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.appleKind
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.headerLine
import org.jellyfin.sdk.model.api.BaseItemKind

/** One kind of thing in a collection: its shelf title and the items (null while loading). */
data class CollectionShelf(
    val type: BaseItemKind?,
    val items: List<BaseItem?>,
)

/**
 * The Apple TV app's bundle page for a Jellyfin collection: the box set's art and description
 * with Play (everything in order), Shuffle, Favourites and More, then a shelf for each kind of
 * thing in it (films, shows, episodes) and About.
 */
@Composable
fun GlassCollectionContent(
    collection: BaseItem,
    shelves: List<CollectionShelf>,
    playAllOnClick: (shuffle: Boolean) -> Unit,
    overviewOnClick: () -> Unit,
    favoriteOnClick: () -> Unit,
    moreOnClick: () -> Unit,
    onClickItem: (Int, BaseItemKind?, BaseItem) -> Unit,
    onLongClickItem: (Int, BaseItemKind?, BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val dto = collection.data
    val playFocus = remember { FocusRequester() }
    val backdrop =
        remember(collection.id) {
            imageUrlService.glassUrl(collection, TileArt.Backdrop, (GlassLayout.SCREEN_W * density / 2f).toInt(), (GlassLayout.SCREEN_H * density / 2f).toInt())
        }
    val loaded = shelves.flatMap { it.items }.filterNotNull()
    val years = loaded.mapNotNull { it.data.productionYear }
    val yearSpan =
        when {
            years.isEmpty() -> dto.productionYear?.toString()
            years.min() == years.max() -> years.min().toString()
            else -> "${years.min()}–${years.max()}"
        }
    val count = shelves.sumOf { it.items.size }
    val countText =
        shelves.singleOrNull()?.type?.let { countLabel(it, count) }
            ?: if (count > 0) (if (count == 1) "1 Item" else "$count Items") else null

    val sections =
        shelves.map { shelf ->
            val key = shelf.type?.serialName ?: "items"
            val shape = if (shelf.type == BaseItemKind.EPISODE || shelf.type == BaseItemKind.VIDEO) LockupShape.Landscape else LockupShape.Poster
            ProductSection(key, focusCentrePx = shelfCentre(shape)) { mod ->
                GlassShelf(
                    title = shelfTitle(shelf.type, shelves.size),
                    items = shelf.items,
                    shape = shape,
                    modifier = mod,
                ) { i, item, onFocus ->
                    ItemTile(
                        item = item,
                        shape = shape,
                        onClick = { onClickItem(i, shelf.type, it) },
                        onLongClick = { onLongClickItem(i, shelf.type, it) },
                        onFocus = onFocus,
                    )
                }
            }
        } +
            listOfNotNull(
                dto.overview?.takeIf { it.isNotBlank() }?.let {
                    ProductSection("about", focusCentrePx = SHELF_HEAD + 140) { mod ->
                        AboutSection(item = collection, onClick = overviewOnClick, modifier = mod)
                    }
                },
            )

    GlassProductPage(
        backdropUrl = backdrop,
        playFocus = playFocus,
        sections = sections,
        modifier = modifier,
        hero = { mod ->
            ProductHero(
                logoItem = collection,
                title = collection.name ?: "",
                header = dto.headerLine(),
                rating = dto.officialRating?.appleRating(),
                description = dto.overview,
                modifier = mod,
                metadata = {
                    MetadataText(joinDots(yearSpan, countText))
                },
            ) {
                GlassButton(
                    text = "Play",
                    icon = Icons.Filled.PlayArrow,
                    onClick = { playAllOnClick(false) },
                    focusRequester = playFocus,
                )
                GlassCircleButton(
                    icon = GlassIcons.Shuffle,
                    description = "Shuffle",
                    onClick = { playAllOnClick(true) },
                    sizePx = 66,
                )
                GlassCircleButton(
                    icon = if (collection.favorite) Icons.Filled.Check else Icons.Filled.Add,
                    description = if (collection.favorite) "In Favourites" else "Add to Favourites",
                    onClick = favoriteOnClick,
                    sizePx = 66,
                )
                GlassCircleButton(
                    icon = GlassIcons.MoreHoriz,
                    description = "More",
                    onClick = moreOnClick,
                    sizePx = 66,
                )
            }
        },
    )
}

private fun shelfTitle(
    type: BaseItemKind?,
    shelfCount: Int,
): String =
    when (type) {
        BaseItemKind.MOVIE -> "Films"
        BaseItemKind.SERIES -> "TV Shows"
        BaseItemKind.SEASON -> "Seasons"
        BaseItemKind.EPISODE -> "Episodes"
        BaseItemKind.VIDEO -> "Videos"
        BaseItemKind.BOX_SET -> "Collections"
        BaseItemKind.MUSIC_ALBUM -> "Albums"
        BaseItemKind.AUDIO -> "Songs"
        null -> if (shelfCount > 1) "Everything" else "In This Collection"
        else -> type.appleKind()?.let { "${it}s" } ?: "More"
    }

private fun countLabel(
    type: BaseItemKind,
    n: Int,
): String? {
    val (one, many) =
        when (type) {
            BaseItemKind.MOVIE -> "Film" to "Films"
            BaseItemKind.SERIES -> "Show" to "Shows"
            BaseItemKind.EPISODE -> "Episode" to "Episodes"
            BaseItemKind.VIDEO -> "Video" to "Videos"
            else -> "Item" to "Items"
        }
    return if (n <= 0) null else if (n == 1) "1 $one" else "$n $many"
}
