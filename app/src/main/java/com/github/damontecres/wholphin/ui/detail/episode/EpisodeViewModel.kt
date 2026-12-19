package com.github.damontecres.wholphin.ui.detail.episode

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.ItemPlaybackRepository
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.ItemPlayback
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PeopleFavorites
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.services.StreamChoiceService
import com.github.damontecres.wholphin.services.ThemeSongPlayer
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.ui.detail.PAGE_SETTLE_MS
import com.github.damontecres.wholphin.ui.detail.ifDone
import com.github.damontecres.wholphin.ui.detail.loadAsync
import com.github.damontecres.wholphin.ui.detail.publishTogether
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.DataLoadingState
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.MediaStreamType
import timber.log.Timber
import java.util.UUID

@HiltViewModel(assistedFactory = EpisodeViewModel.Factory::class)
class EpisodeViewModel
    @AssistedInject
    constructor(
        private val api: ApiClient,
        @param:ApplicationContext private val context: Context,
        private val navigationManager: NavigationManager,
        val serverRepository: ServerRepository,
        val itemPlaybackRepository: ItemPlaybackRepository,
        val streamChoiceService: StreamChoiceService,
        val serverReportService: ServerReportService,
        private val themeSongPlayer: ThemeSongPlayer,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val userPreferencesService: UserPreferencesService,
        private val backdropService: BackdropService,
        private val mediaManagementService: MediaManagementService,
        private val peopleFavorites: PeopleFavorites,
        @Assisted val itemId: UUID,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(itemId: UUID): EpisodeViewModel
        }

        private val _state = MutableStateFlow(EpisodeState())
        val state: StateFlow<EpisodeState> = _state

        val canDelete = MutableStateFlow(false)

        /** Set once the episode has been shown: resumes before that change nothing. */
        @Volatile
        private var shown = false
        private var resumes = 0

        init {
            viewModelScope.launchIO { load() }
        }

        private fun fetchAndSetItem() {
            viewModelScope.launchIO {
                try {
                    val item =
                        api.userLibraryApi.getItem(itemId).content.let {
                            BaseItem.from(it, api)
                        }
                    _state.update { it.copy(episode = DataLoadingState.Success(item)) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error getting episode %s", itemId)
                    showToast(context, "Error updating episode")
                }
            }
        }

        private suspend fun load() {
            val item =
                try {
                    val prefs = userPreferencesService.getCurrent()
                    val item =
                        api.userLibraryApi.getItem(itemId).content.let {
                            BaseItem(it)
                        }
                    val chosenStreams =
                        itemPlaybackRepository.getSelectedTracks(item.id, item, prefs)
                    _state.update {
                        it.copy(
                            episode = DataLoadingState.Success(item),
                            chosenStreams = chosenStreams,
                        )
                    }
                    item
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error getting episode %s", itemId)
                    _state.update { it.copy(episode = DataLoadingState.Error(ex)) }
                    return
                }
            shown = true
            backdropService.submit(item)
            loadShelves(item)
            // From here on, changes to the episode or the media management setting still reach the page.
            viewModelScope.launchDefault {
                mediaManagementService.collectCanDelete(
                    state.map { (it.episode as? DataLoadingState.Success<BaseItem?>)?.data },
                ) { canDelete ->
                    this@EpisodeViewModel.canDelete.update { canDelete }
                }
            }
        }

        /**
         * Glassfin: the season's other episodes and the cast, for the episode page's shelves. They
         * load once the page has settled and are shown together (see [publishTogether]), so More
         * Episodes and Cast & Crew appear in one go, in their final order.
         */
        private suspend fun loadShelves(item: BaseItem) {
            delay(PAGE_SETTLE_MS)
            val scope = viewModelScope
            val people = scope.loadAsync("people") { peopleFavorites.getPeopleFor(item) }
            val seriesId = item.data.seriesId
            val episodes =
                seriesId?.let {
                    scope.loadAsync("episodes") {
                        api.tvShowsApi
                            .getEpisodes(
                                seriesId = seriesId,
                                seasonId = item.data.seasonId,
                                fields = listOf(ItemFields.OVERVIEW, ItemFields.PRIMARY_IMAGE_ASPECT_RATIO),
                            ).content.items
                            .map { BaseItem(it) }
                    }
                }
            val canDelete = scope.loadAsync("canDelete") { mediaManagementService.canDelete(item) }
            publishTogether(scope, listOfNotNull(people, episodes, canDelete)) {
                canDelete.ifDone()?.let { value -> this@EpisodeViewModel.canDelete.update { value } }
                val peopleNow = people.ifDone()
                val episodesNow = episodes?.ifDone()
                _state.update { s ->
                    s.copy(
                        people = peopleNow ?: s.people,
                        episodes = episodesNow ?: s.episodes,
                    )
                }
            }
        }

        /**
         * Called each time the page resumes. The first resume comes as the page opens, and
         * resumes before the episode has been shown find nothing to refresh, so those do
         * nothing. Later ones (back from playing) refetch only the episode and its chosen
         * tracks, as progress may have changed; the shelves stay as they are.
         */
        fun onResume() {
            if (resumes++ == 0 || !shown) return
            viewModelScope.launchIO {
                try {
                    val prefs = userPreferencesService.getCurrent()
                    val item = api.userLibraryApi.getItem(itemId).content.let { BaseItem(it) }
                    val chosenStreams = itemPlaybackRepository.getSelectedTracks(item.id, item, prefs)
                    _state.update {
                        it.copy(episode = DataLoadingState.Success(item), chosenStreams = chosenStreams)
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Error refreshing episode %s", itemId)
                }
            }
        }

        fun setWatched(
            itemId: UUID,
            played: Boolean,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            favoriteWatchManager.setWatched(itemId, played)
            fetchAndSetItem()
        }

        fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            favoriteWatchManager.setFavorite(itemId, favorite)
            fetchAndSetItem()
        }

        fun savePlayVersion(
            item: BaseItem,
            sourceId: UUID,
        ) {
            viewModelScope.launchIO {
                val prefs = userPreferencesService.getCurrent()
                val result = itemPlaybackRepository.savePlayVersion(item.id, sourceId)
                val chosen =
                    result?.let {
                        itemPlaybackRepository.getChosenItemFromPlayback(item, result, prefs)
                    }
                _state.update { it.copy(chosenStreams = chosen) }
            }
        }

        fun saveTrackSelection(
            item: BaseItem,
            itemPlayback: ItemPlayback?,
            trackIndex: Int,
            type: MediaStreamType,
        ) {
            viewModelScope.launchIO {
                val prefs = userPreferencesService.getCurrent()
                val result =
                    itemPlaybackRepository.saveTrackSelection(
                        item = item,
                        itemPlayback = itemPlayback,
                        trackIndex = trackIndex,
                        type = type,
                    )
                val chosen = itemPlaybackRepository.getChosenItemFromPlayback(item, result, prefs)
                _state.update { it.copy(chosenStreams = chosen) }
            }
        }

        fun maybePlayThemeSong(seriesId: UUID) {
            viewModelScope.launchIO {
                themeSongPlayer.playThemeFor(seriesId)
            }
        }

        fun release() {
            themeSongPlayer.stop()
        }

        fun navigateTo(destination: Destination) {
            release()
            navigationManager.navigateTo(destination)
        }

        fun clearChosenStreams(chosenStreams: ChosenStreams?) {
            viewModelScope.launchIO {
                itemPlaybackRepository.deleteChosenStreams(chosenStreams)
                state.value.episode.let { item ->
                    if (item is DataLoadingState.Success<BaseItem>) {
                        val result =
                            itemPlaybackRepository.getSelectedTracks(
                                itemId,
                                item.data,
                                userPreferencesService.getCurrent(),
                            )
                        _state.update { it.copy(chosenStreams = result) }
                    }
                }
            }
        }

        fun deleteItem(item: BaseItem) {
            deleteItem(context, mediaManagementService, item) {
                navigationManager.goBack()
            }
        }
    }

data class EpisodeState(
    val episode: DataLoadingState<BaseItem> = DataLoadingState.Pending,
    val chosenStreams: ChosenStreams? = null,
    val episodes: List<BaseItem> = emptyList(),
    val people: List<Person> = emptyList(),
)
