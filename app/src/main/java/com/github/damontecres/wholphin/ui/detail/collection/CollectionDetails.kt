package com.github.damontecres.wholphin.ui.detail.collection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.GetItemsFilter
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.ui.components.ContextMenu
import com.github.damontecres.wholphin.ui.components.ContextMenuActions
import com.github.damontecres.wholphin.ui.components.ContextMenuDialog
import com.github.damontecres.wholphin.ui.components.DelayedLoadingPage
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.Optional
import com.github.damontecres.wholphin.ui.components.PAGE_SPINNER_DELAY
import com.github.damontecres.wholphin.ui.components.fadeInWhenLoaded
import com.github.damontecres.wholphin.ui.data.AddPlaylistViewModel
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialog
import com.github.damontecres.wholphin.ui.data.ItemDetailsDialogInfo
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.data.SortAndDirection
import com.github.damontecres.wholphin.ui.detail.PlaylistDialog
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import com.github.damontecres.wholphin.ui.glass.product.CollectionShelf
import com.github.damontecres.wholphin.ui.glass.product.GlassCollectionContent
import org.jellyfin.sdk.model.api.BaseItemKind
import com.github.damontecres.wholphin.util.LoadingState
import java.util.UUID

@Composable
fun CollectionDetails(
    preferences: UserPreferences,
    itemId: UUID,
    modifier: Modifier = Modifier,
    viewModel: CollectionViewModel =
        hiltViewModel<CollectionViewModel, CollectionViewModel.Factory>(
            creationCallback = { it.create(itemId) },
        ),
    playlistViewModel: AddPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()

    // Dialogs
    var showContextMenu by remember { mutableStateOf<ContextMenu?>(null) }
    var showPlaylistDialog by remember { mutableStateOf<Optional<UUID>>(Optional.absent()) }
    val playlistState by playlistViewModel.playlistState.collectAsState()
    var showViewOptionsDialog by remember { mutableStateOf(false) }
    var overviewDialog by remember { mutableStateOf<ItemDetailsDialogInfo?>(null) }

    fun contextActionsFor(position: RowColumn?) =
        ContextMenuActions(
            navigateTo = viewModel::navigateTo,
            onClickWatch = { itemId, watched ->
                viewModel.setWatched(itemId, watched, position)
            },
            onClickFavorite = { itemId, favorite ->
                viewModel.setFavorite(itemId, favorite, position)
            },
            onClickAddPlaylist = { itemId ->
                playlistViewModel.loadPlaylists()
                showPlaylistDialog.makePresent(itemId)
            },
            onSendMediaInfo = viewModel.serverReportService::sendMediaReportFor,
            onDeleteItem = { viewModel.deleteItem(it, position) },
            onShowOverview = { overviewDialog = ItemDetailsDialogInfo(it) },
            onChooseVersion = { _, _ ->
                // Not supported on this page
            },
            onChooseTracks = { result ->
                // Not supported on this page
            },
            onClearChosenStreams = {
                // Not supported on this page
            },
        )

    // Actions
    val onClickItem =
        remember {
            { _: RowColumn, item: BaseItem -> viewModel.navigateTo(item.destination()) }
        }
    val onLongClickItem =
        remember {
            { position: RowColumn, item: BaseItem ->
                showContextMenu =
                    ContextMenu.ForBaseItem(
                        fromLongClick = true,
                        item = item,
                        chosenStreams = null,
                        showGoTo = true,
                        showStreamChoices = false,
                        canDelete = viewModel.canDelete(item, preferences.appPreferences),
                        canRemoveContinueWatching = false,
                        canRemoveNextUp = false,
                        actions = contextActionsFor(position),
                    )
            }
        }
    val onSortChange =
        remember {
            { sort: SortAndDirection -> viewModel.changeSort(sort) }
        }
    val onFilterChange =
        remember {
            { filter: GetItemsFilter -> viewModel.changeFilter(filter) }
        }
    val onClickPlay = { _: RowColumn, item: BaseItem ->
        viewModel.navigateTo(Destination.Playback(item = item))
    }
    val onClickPlayAll =
        remember {
            { shuffle: Boolean ->
                val dest =
                    Destination.PlaybackList(
                        itemId = itemId,
                        startIndex = 0,
                        shuffle = shuffle,
                        recursive = true,
                        sortAndDirection = state.sortAndDirection,
                        filter = state.itemFilter,
                    )
                viewModel.navigateTo(dest)
            }
        }
    val onClickViewOptions = remember { { showViewOptionsDialog = true } }

    val pageModifier = modifier.fadeInWhenLoaded(state.loadingState == LoadingState.Success)

    when (val s = state.loadingState) {
        is LoadingState.Error -> {
            ErrorMessage(s, modifier)
        }

        LoadingState.Loading,
        LoadingState.Pending,
        -> {
            DelayedLoadingPage(modifier, delay = PAGE_SPINNER_DELAY)
        }

        LoadingState.Success -> {
            val collection = state.collection!!
            val keys = state.separateItems.keys.toList()
            val shelves =
                if (state.viewOptions.separateTypes) {
                    state.separateItems.mapNotNull { (type, row) ->
                        (row as? HomeRowLoadingState.Success)?.let { CollectionShelf(type, it.items) }
                    }
                } else {
                    listOf(CollectionShelf(null, state.items)).filter { it.items.isNotEmpty() }
                }
            fun position(
                index: Int,
                type: BaseItemKind?,
            ) = RowColumn(if (type == null) 0 else keys.indexOf(type), index)
            GlassCollectionContent(
                collection = collection,
                shelves = shelves,
                yearSpan = state.summary.yearSpan,
                itemCount = state.summary.itemCount,
                playAllOnClick = onClickPlayAll,
                overviewOnClick = { overviewDialog = ItemDetailsDialogInfo(collection) },
                favoriteOnClick = { viewModel.setFavorite(collection.id, !collection.favorite, null) },
                moreOnClick = {
                    showContextMenu =
                        ContextMenu.ForBaseItem(
                            fromLongClick = false,
                            item = collection,
                            chosenStreams = null,
                            showGoTo = false,
                            showStreamChoices = false,
                            canDelete = viewModel.canDelete(collection, preferences.appPreferences),
                            canRemoveContinueWatching = false,
                            canRemoveNextUp = false,
                            actions = contextActionsFor(null),
                        )
                },
                onClickItem = { i, type, item -> onClickItem(position(i, type), item) },
                onLongClickItem = { i, type, item -> onLongClickItem(position(i, type), item) },
                modifier = pageModifier,
            )
        }
    }
    if (showViewOptionsDialog) {
        CollectionViewOptionsDialog(
            viewOptions = state.viewOptions,
            onDismissRequest = { showViewOptionsDialog = false },
            onViewOptionsChange = viewModel::changeViewOptions,
        )
    }
    overviewDialog?.let { info ->
        ItemDetailsDialog(
            info = info,
            showFilePath =
                viewModel.serverRepository.currentUserDto
                    ?.policy
                    ?.isAdministrator == true,
            onDismissRequest = { overviewDialog = null },
        )
    }
    showContextMenu?.let { contextMenu ->
        ContextMenuDialog(
            onDismissRequest = { showContextMenu = null },
            getMediaSource = null,
            contextMenu = contextMenu,
            preferredSubtitleLanguage = null,
        )
    }
    showPlaylistDialog.compose { itemId ->
        PlaylistDialog(
            title = stringResource(R.string.add_to_playlist),
            state = playlistState,
            onDismissRequest = { showPlaylistDialog.makeAbsent() },
            onClick = {
                playlistViewModel.addToPlaylist(it.id, itemId)
                showPlaylistDialog.makeAbsent()
            },
            createEnabled = true,
            onCreatePlaylist = {
                playlistViewModel.createPlaylistAndAddItem(it, itemId)
                showPlaylistDialog.makeAbsent()
            },
            onSearch = playlistViewModel::loadPlaylists,
            elevation = 3.dp,
        )
    }
}

