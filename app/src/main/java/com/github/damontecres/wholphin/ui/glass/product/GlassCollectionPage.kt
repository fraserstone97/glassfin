package com.github.damontecres.wholphin.ui.glass.product

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalDensity
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassStyle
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
class CollectionShelf(
    val type: BaseItemKind?,
    val items: List<BaseItem?>,
) {
    // The same list counts as the same shelf. Comparing a paged list item by item would fetch
    // every page of it.
    override fun equals(other: Any?): Boolean = other is CollectionShelf && other.type == type && other.items === items

    override fun hashCode(): Int = 31 * (type?.hashCode() ?: 0) + System.identityHashCode(items)
}

/** How many of a shelf's first titles are looked at for a backdrop, all on its first page. */
private const val BACKDROP_LOOKAHEAD = 12

/**
 * The Apple TV app's bundle page for a Jellyfin collection: the box set's art and description
 * with Play (everything in order), Shuffle, Favourites and More, then a shelf for each kind of
 * thing in it (films, shows, episodes) and About. [yearSpan] and [itemCount] make the line
 * under the title.
 */
@Composable
fun GlassCollectionContent(
    collection: BaseItem,
    shelves: List<CollectionShelf>,
    yearSpan: String?,
    itemCount: Int,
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
    // The collection's own backdrop; without one (a director's collection often has only a
    // portrait, which would fill the screen as a close-up), the first of its titles that has one,
    // once the shelves are in.
    val backdrop =
        remember(collection.id, shelves) {
            val w = (GlassLayout.SCREEN_W * density / 2f).toInt()
            val h = (GlassLayout.SCREEN_H * density / 2f).toInt()
            when {
                !dto.backdropImageTags.isNullOrEmpty() -> {
                    imageUrlService.glassUrl(collection, TileArt.Backdrop, w, h)
                }

                shelves.isEmpty() -> {
                    null
                }

                else -> {
                    shelves
                        .asSequence()
                        .flatMap { it.items.take(BACKDROP_LOOKAHEAD).asSequence() }
                        .firstOrNull { !it?.data?.backdropImageTags.isNullOrEmpty() }
                        ?.let { imageUrlService.glassUrl(it, TileArt.Backdrop, w, h) }
                        ?: imageUrlService.glassUrl(collection, TileArt.Backdrop, w, h)
                }
            }
        }
    val countText =
        shelves.singleOrNull()?.type?.let { countLabel(it, itemCount) }
            ?: if (itemCount > 0) (if (itemCount == 1) "1 Item" else "$itemCount Items") else null

    val currentOnClickItem by rememberUpdatedState(onClickItem)
    val currentOnLongClickItem by rememberUpdatedState(onLongClickItem)
    val currentOverviewOnClick by rememberUpdatedState(overviewOnClick)
    // Each section keeps its focus requesters for as long as the page is open, so focus can go
    // back to the shelf and tile it was on after the shelves are rebuilt.
    val sectionFocus = remember { HashMap<String, FocusRequester>() }
    val tileFocus = remember { HashMap<String, FocusRequester>() }
    val sections =
        remember(shelves, collection) {
            shelves.map { shelf ->
                val key = shelf.type?.serialName ?: "items"
                val shape = if (shelf.type == BaseItemKind.EPISODE || shelf.type == BaseItemKind.VIDEO) LockupShape.Landscape else LockupShape.Poster
                ProductSection(
                    key,
                    focusRequester = sectionFocus.getOrPut(key) { FocusRequester() },
                    focusCentrePx = shelfCentre(shape),
                    tileFocus = tileFocus.getOrPut(key) { FocusRequester() },
                ) { mod ->
                    GlassShelf(
                        title = shelfTitle(shelf.type, shelves.size),
                        items = shelf.items,
                        shape = shape,
                        modifier = mod,
                    ) { i, item, onFocus ->
                        ItemTile(
                            item = item,
                            shape = shape,
                            onClick = { currentOnClickItem(i, shelf.type, it) },
                            onLongClick = { currentOnLongClickItem(i, shelf.type, it) },
                            onFocus = onFocus,
                        )
                    }
                }
            } +
                listOfNotNull(
                    dto.overview?.takeIf { it.isNotBlank() }?.let {
                        ProductSection(
                            "about",
                            focusRequester = sectionFocus.getOrPut("about") { FocusRequester() },
                            focusCentrePx = SHELF_HEAD + 140,
                            tileFocus = tileFocus.getOrPut("about") { FocusRequester() },
                        ) { mod ->
                            AboutSection(item = collection, onClick = { currentOverviewOnClick() }, modifier = mod)
                        }
                    },
                )
        }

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
                    style = GlassStyle.Inset,
                    text = "Play",
                    icon = Icons.Filled.PlayArrow,
                    onClick = { playAllOnClick(false) },
                    focusRequester = playFocus,
                )
                GlassCircleButton(
                    style = GlassStyle.Inset,
                    icon = GlassIcons.Shuffle,
                    description = "Shuffle",
                    onClick = { playAllOnClick(true) },
                    sizePx = 66,
                )
                GlassCircleButton(
                    style = GlassStyle.Inset,
                    icon = if (collection.favorite) Icons.Filled.Check else Icons.Filled.Add,
                    description = if (collection.favorite) "In Favourites" else "Add to Favourites",
                    onClick = favoriteOnClick,
                    sizePx = 66,
                )
                GlassCircleButton(
                    style = GlassStyle.Inset,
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
            BaseItemKind.SERIES -> "TV Show" to "TV Shows"
            BaseItemKind.EPISODE -> "Episode" to "Episodes"
            BaseItemKind.VIDEO -> "Video" to "Videos"
            else -> "Item" to "Items"
        }
    return if (n <= 0) null else if (n == 1) "1 $one" else "$n $many"
}
