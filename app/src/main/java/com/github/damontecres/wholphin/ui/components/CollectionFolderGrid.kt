package com.github.damontecres.wholphin.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.data.filter.FilterValueOption
import com.github.damontecres.wholphin.data.filter.ItemFilterBy
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.cards.GridCard
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.detail.GridItemDetails
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.ifElse
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ItemSortBy

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionFolderViewScope.CollectionFolderGrid(
    preferences: UserPreferences,
    focusedItem: BaseItem?,
    items: List<BaseItem?>,
    sortAndDirection: SortAndDirection,
    onClickItem: (Int, BaseItem) -> Unit,
    onLongClickItem: (Int, BaseItem) -> Unit,
    letterPosition: suspend (Char) -> Int,
    onClickPlay: (Int, BaseItem) -> Unit,
    initialPosition: Int,
    gridFocusRequester: FocusRequester,
    cardContent: @Composable CollectionFolderViewScope.(GridItemDetails<BaseItem>) -> Unit,
    modifier: Modifier = Modifier,
    positionCallback: ((columns: Int, position: Int) -> Unit)? = null,
    emptyTitle: String = "Nothing Here Yet",
    emptyMessage: String? = null,
) {
    // Glassfin: tvOS's grid of lockups in place of Wholphin's card grid.
    val people = items.firstOrNull { it != null }?.type == org.jellyfin.sdk.model.api.BaseItemKind.PERSON
    val shape =
        if (people) {
            com.github.damontecres.wholphin.ui.glass.LockupShape.Person
        } else {
            when (viewOptions.aspectRatio) {
            com.github.damontecres.wholphin.ui.AspectRatio.TALL -> com.github.damontecres.wholphin.ui.glass.LockupShape.Poster
            com.github.damontecres.wholphin.ui.AspectRatio.SQUARE -> com.github.damontecres.wholphin.ui.glass.LockupShape.Square
            else -> com.github.damontecres.wholphin.ui.glass.LockupShape.Landscape
            }
        }
    com.github.damontecres.wholphin.ui.glass.GlassGrid(
        items = items,
        shape = shape,
        gridFocusRequester = gridFocusRequester,
        initialPosition = initialPosition,
        onPlay = onClickPlay,
        letterPosition = if (sortAndDirection.sort == ItemSortBy.SORT_NAME) letterPosition else null,
        positionCallback = positionCallback,
        emptyText = emptyTitle,
        emptyMessage = emptyMessage,
        sections = directorSection(items, sortAndDirection),
        modifier = modifier,
    ) { index, item, focusRequester, onFocus ->
        com.github.damontecres.wholphin.ui.glass.ItemTile(
            item = item,
            shape = shape,
            onClick = { onClickItem(index, it) },
            onLongClick = { onLongClickItem(index, it) },
            onFocus = onFocus,
            focusRequester = focusRequester,
        )
    }
}

data class PositionItem(
    val position: Int,
    val item: BaseItem,
)

data class CollectionFolderGridParameters(
    val columns: Int = 6,
    val spacing: Dp = 16.dp,
    val cardContent: @Composable (GridItemDetails<BaseItem>) -> Unit = { (item, index, onClick, onLongClick, widthPx, mod) ->
        GridCard(
            item = item,
            onClick = onClick,
            onLongClick = onLongClick,
            imageContentScale = ContentScale.FillBounds,
            fillWidth = widthPx,
            modifier = mod,
        )
    },
) {
    companion object {
        val POSTER =
            CollectionFolderGridParameters(
                columns = 6,
                spacing = 16.dp,
                cardContent = { (item, index, onClick, onLongClick, widthPx, mod) ->
                    GridCard(
                        item = item,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        imageContentScale = ContentScale.FillBounds,
                        imageAspectRatio = AspectRatios.TALL,
                        fillWidth = widthPx,
                        modifier = mod,
                    )
                },
            )
        val WIDE =
            CollectionFolderGridParameters(
                columns = 4,
                spacing = 24.dp,
                cardContent = { (item, index, onClick, onLongClick, widthPx, mod) ->
                    GridCard(
                        item = item,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        imageContentScale = ContentScale.Crop,
                        imageAspectRatio = AspectRatios.WIDE,
                        fillWidth = widthPx,
                        modifier = mod,
                    )
                },
            )
        val SQUARE =
            CollectionFolderGridParameters(
                columns = 6,
                spacing = 16.dp,
                cardContent = { (item, index, onClick, onLongClick, widthPx, mod) ->
                    GridCard(
                        item = item,
                        onClick = onClick,
                        onLongClick = onLongClick,
                        imageContentScale = ContentScale.FillBounds,
                        imageAspectRatio = AspectRatios.SQUARE,
                        fillWidth = widthPx,
                        modifier = mod,
                    )
                },
            )
    }
}

val CollectionType.baseItemKinds: List<BaseItemKind>
    get() =
        when (this) {
            CollectionType.MOVIES -> {
                listOf(BaseItemKind.MOVIE)
            }

            CollectionType.TVSHOWS -> {
                listOf(BaseItemKind.SERIES, BaseItemKind.SEASON, BaseItemKind.EPISODE)
            }

            CollectionType.PHOTOS,
            CollectionType.HOMEVIDEOS,
            -> {
                listOf(BaseItemKind.VIDEO, BaseItemKind.PHOTO, BaseItemKind.PHOTO_ALBUM)
            }

            CollectionType.MUSIC -> {
                listOf(
                    BaseItemKind.AUDIO,
                    BaseItemKind.MUSIC_ARTIST,
                    BaseItemKind.MUSIC_ALBUM,
                )
            }

            CollectionType.MUSICVIDEOS -> {
                listOf(BaseItemKind.MUSIC_VIDEO)
            }

            CollectionType.BOXSETS -> {
                listOf(BaseItemKind.BOX_SET)
            }

            CollectionType.PLAYLISTS -> {
                listOf(BaseItemKind.PLAYLIST)
            }

            CollectionType.LIVETV -> {
                listOf(
                    BaseItemKind.TV_CHANNEL,
                    BaseItemKind.LIVE_TV_CHANNEL,
                    BaseItemKind.PROGRAM,
                    BaseItemKind.TV_PROGRAM,
                    BaseItemKind.LIVE_TV_PROGRAM,
                )
            }

            CollectionType.TRAILERS -> {
                listOf(BaseItemKind.TRAILER)
            }

            CollectionType.BOOKS -> {
                listOf(BaseItemKind.BOOK)
            }

            CollectionType.FOLDERS -> {
                listOf(BaseItemKind.FOLDER)
            }

            CollectionType.UNKNOWN -> {
                listOf()
            }
        }

@Composable
@NonRestartableComposable
fun GridTitle(
    title: String,
    modifier: Modifier = Modifier,
) = Text(
    // Glassfin: tvOS's page title, large and bold at the safe area's left edge.
    text = title,
    style = com.github.damontecres.wholphin.ui.glass.GlassType.Title2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
    color = com.github.damontecres.wholphin.ui.glass.GlassColors.Label,
    textAlign = TextAlign.Start,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier =
        modifier
            .fillMaxWidth()
            .padding(horizontal = com.github.damontecres.wholphin.ui.glass.GlassLayout.SAFE_X.dp / 2),
)

data class GridClickActions(
    val onClickItem: (Int, BaseItem) -> Unit,
    val onLongClickItem: ((Int, BaseItem) -> Unit)? = null,
    val onClickPlayAll: ((shuffle: Boolean) -> Unit)? = null,
    val onClickPlayRemoteButton: ((Int, BaseItem) -> Unit)? = null,
)

/** The header's buttons: Apple's 66 px, 24 px apart as on the product pages. */
private const val HEADER_BUTTON_SIZE = 66
private const val HEADER_BUTTON_GAP = 24

@Composable
fun CollectionFolderHeader(
    listIsNotEmpty: Boolean,
    showHeader: Boolean,
    showTitle: Boolean,
    playEnabled: Boolean,
    title: String,
    sortAndDirection: SortAndDirection,
    onSortChange: (SortAndDirection) -> Unit,
    sortOptions: List<ItemSortBy>,
    getPossibleFilterValues: suspend (ItemFilterBy<*>) -> List<FilterValueOption>,
    onClickShowViewOptions: () -> Unit,
    onClickPlayAll: (Boolean) -> Unit,
    onClickRandom: () -> Unit,
    modifier: Modifier = Modifier,
    currentFilter: GetItemsFilter = GetItemsFilter(),
    filterOptions: List<ItemFilterBy<*>> = listOf(),
    onFilterChange: (GetItemsFilter) -> Unit = {},
    onShowFilterDropdown: ((Boolean) -> Unit)? = null,
    filterButtonFocusRequester: FocusRequester = remember { FocusRequester() },
    randomButtonFocusRequester: FocusRequester = remember { FocusRequester() },
) {
    AnimatedVisibility(
        showHeader,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier,
    ) {
        val focusRequester = remember { FocusRequester() }
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (showTitle) {
                // Glassfin: on a top-level page the sidebar's pill already names it, top left;
                // the title's line stays empty so the buttons below clear the pill
                if (com.github.damontecres.wholphin.ui.glass.nav.LocalGlassChrome.current.pill) {
                    Spacer(Modifier.height(com.github.damontecres.wholphin.ui.glass.GlassType.Title2.lineHeight.value.dp))
                } else {
                    GridTitle(title)
                }
            }
            // Glassfin: the controls line up with the grid's safe area (no letter bar to clear).
            val safeX = com.github.damontecres.wholphin.ui.glass.GlassLayout.SAFE_X.dp / 2

            // Glassfin: tvOS buttons, as on the product pages: Sort as a capsule naming the current
            // sort, the rest 66 px glass circles that grow and turn white on focus.
            Row(
                horizontalArrangement = Arrangement.spacedBy(HEADER_BUTTON_GAP.ap),
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .padding(start = safeX, end = safeX)
                        .fillMaxWidth(),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(HEADER_BUTTON_GAP.ap),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier,
                ) {
                    if (sortOptions.isNotEmpty()) {
                        SortByButton(
                            sortOptions = sortOptions,
                            current = sortAndDirection,
                            onSortChange = onSortChange,
                            modifier = Modifier.focusRequester(focusRequester),
                        )
                    }
                    if (filterOptions.isNotEmpty()) {
                        FilterByButton(
                            filterOptions = filterOptions,
                            current = currentFilter,
                            onFilterChange = onFilterChange,
                            getPossibleValues = getPossibleFilterValues,
                            modifier =
                                Modifier
                                    .focusRequester(filterButtonFocusRequester)
                                    .ifElse(
                                        sortOptions.isEmpty(),
                                        Modifier.focusRequester(focusRequester),
                                    ),
                            onShow = onShowFilterDropdown,
                        )
                    }
                    GlassCircleButton(
                        icon = GlassIcons.MoreHoriz,
                        description = "View Options",
                        onClick = onClickShowViewOptions,
                        sizePx = HEADER_BUTTON_SIZE,
                        modifier =
                            Modifier.ifElse(
                                sortOptions.isEmpty() && filterOptions.isEmpty(),
                                Modifier.focusRequester(focusRequester),
                            ),
                    )
                }

                Spacer(Modifier.weight(1f))

                // Apple leaves out what can't be used: nothing to pick from or play while empty.
                if (listIsNotEmpty) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(HEADER_BUTTON_GAP.ap),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier,
                    ) {
                        GlassCircleButton(
                            icon = GlassIcons.Dice,
                            description = "Random",
                            onClick = onClickRandom,
                            sizePx = HEADER_BUTTON_SIZE,
                            focusRequester = randomButtonFocusRequester,
                        )
                        if (playEnabled) {
                            GlassCircleButton(
                                icon = GlassIcons.Play,
                                description = "Play",
                                onClick = { onClickPlayAll.invoke(false) },
                                sizePx = HEADER_BUTTON_SIZE,
                            )
                            GlassCircleButton(
                                icon = GlassIcons.Shuffle,
                                description = "Shuffle",
                                onClick = { onClickPlayAll.invoke(true) },
                                sizePx = HEADER_BUTTON_SIZE,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Glassfin: the Collections tab lists directors' collections after the rest, under their own heading.
 * They're marked on the server by a sort name starting "zz director", which also
 * puts them last; the heading shows only while the grid is in name order with them all at the end.
 */
private fun directorSection(
    items: List<com.github.damontecres.wholphin.data.model.BaseItem?>,
    sortAndDirection: SortAndDirection,
): Map<Int, String> {
    if (sortAndDirection.sort != ItemSortBy.SORT_NAME || items.any { it == null }) return emptyMap()
    fun director(it: com.github.damontecres.wholphin.data.model.BaseItem?) =
        it?.type == BaseItemKind.BOX_SET && it.data.sortName.orEmpty().startsWith("zz director")
    val first = items.indexOfFirst { director(it) }
    if (first <= 0 || items.drop(first).any { !director(it) }) return emptyMap()
    return mapOf(first to "Directors")
}
