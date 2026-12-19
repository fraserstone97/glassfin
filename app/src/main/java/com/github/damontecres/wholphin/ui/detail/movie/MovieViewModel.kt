package com.github.damontecres.wholphin.ui.detail.movie

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ChosenStreams
import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.ItemPlaybackRepository
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.DiscoverItem
import com.github.damontecres.wholphin.data.model.ItemPlayback
import com.github.damontecres.wholphin.data.model.LocalTrailer
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.ExtrasService
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PeopleFavorites
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.services.StreamChoiceService
import com.github.damontecres.wholphin.services.ThemeSongPlayer
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.ui.ItemRowFields
import com.github.damontecres.wholphin.ui.detail.PAGE_SETTLE_MS
import com.github.damontecres.wholphin.ui.detail.ifDone
import com.github.damontecres.wholphin.ui.detail.lazyLocalTrailers
import com.github.damontecres.wholphin.ui.detail.loadAsync
import com.github.damontecres.wholphin.ui.detail.mergeTrailers
import com.github.damontecres.wholphin.ui.detail.publishTogether
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.DataLoadingState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import timber.log.Timber
import java.util.UUID

@HiltViewModel(assistedFactory = MovieViewModel.Factory::class)
class MovieViewModel
    @AssistedInject
    constructor(
        private val api: ApiClient,
        private val seerrService: SeerrService,
        @param:ApplicationContext private val context: Context,
        private val navigationManager: NavigationManager,
        val serverRepository: ServerRepository,
        val itemPlaybackRepository: ItemPlaybackRepository,
        val streamChoiceService: StreamChoiceService,
        val serverReportService: ServerReportService,
        private val themeSongPlayer: ThemeSongPlayer,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val peopleFavorites: PeopleFavorites,
        private val trailerService: TrailerService,
        private val extrasService: ExtrasService,
        private val userPreferencesService: UserPreferencesService,
        private val backdropService: BackdropService,
        private val mediaManagementService: MediaManagementService,
        @Assisted val itemId: UUID,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(itemId: UUID): MovieViewModel
        }

        private val _state = MutableStateFlow(MovieState())
        val state: StateFlow<MovieState> = _state

        /** Set once the film has been shown: resumes before that change nothing. */
        @Volatile
        private var shown = false
        private var resumes = 0

        /** The film's own trailer files: loaded with the shelves, or sooner if the trailer button is pressed. */
        @Volatile
        private var localTrailers: Deferred<List<Trailer>>? = null

        init {
            viewModelScope.launchDefault { load() }
        }

        private suspend fun getMovie(): BaseItem {
            val item =
                api.userLibraryApi.getItem(itemId).content.let {
                    BaseItem(it)
                }
            return item
        }

        private suspend fun load() {
            val movie =
                try {
                    getMovie()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Failed to fetch movie %s", itemId)
                    _state.update { it.copy(loading = DataLoadingState.Error(ex)) }
                    return
                }
            val chosenStreams =
                itemPlaybackRepository.getSelectedTracks(
                    itemId,
                    movie,
                    userPreferencesService.getCurrent(),
                )
            val remoteTrailers = trailerService.getRemoteTrailers(movie)
            val chapters = Chapter.fromDto(movie.data)
            val local = viewModelScope.lazyLocalTrailers(trailerService, movie)
            localTrailers = local
            _state.update {
                it.copy(
                    loading = DataLoadingState.Success(movie),
                    chosenStreams = chosenStreams,
                    trailers = mergeTrailers(it.trailers, emptyList(), remoteTrailers),
                    // The trailer button keeps its place while the film's own trailers load.
                    trailersPending = local != null,
                    chapters = chapters,
                )
            }
            shown = true
            backdropService.submit(movie)
            loadShelves(movie, remoteTrailers, local)
            // From here on, changes to the film or the media management setting still reach the page.
            viewModelScope.launchDefault {
                mediaManagementService.collectCanDelete(state.map { it.movie }) { canDelete ->
                    _state.update { it.copy(canDelete = canDelete) }
                }
            }
        }

        /**
         * Loads everything under the hero once the page has settled and shows it in one update
         * (see [publishTogether]). Returns after that first update.
         */
        private suspend fun loadShelves(
            movie: BaseItem,
            remoteTrailers: List<Trailer>,
            local: Deferred<List<Trailer>>?,
        ) {
            delay(PAGE_SETTLE_MS)
            val scope = viewModelScope
            local?.start()
            val people = scope.loadAsync("people") { peopleFavorites.getPeopleFor(movie) }
            val extras = scope.loadAsync("extras") { extrasService.getExtras(itemId) }
            val similar =
                if (state.value.similar.isEmpty()) {
                    scope.loadAsync("similar") {
                        api.libraryApi
                            .getSimilarItems(
                                GetSimilarItemsRequest(
                                    userId = serverRepository.currentUser?.id,
                                    itemId = itemId,
                                    fields = ItemRowFields,
                                    limit = 25,
                                ),
                            ).content.items
                            .map { BaseItem(it) }
                    }
                } else {
                    null
                }
            val discovered = scope.loadAsync("discover") { seerrService.similar(movie).orEmpty() }
            val canDelete = scope.loadAsync("canDelete") { mediaManagementService.canDelete(movie) }
            publishTogether(scope, listOfNotNull(local, people, extras, similar, discovered, canDelete)) {
                val localNow = local?.ifDone()
                val peopleNow = people.ifDone()
                val extrasNow = extras.ifDone()
                val similarNow = similar?.ifDone()
                val discoveredNow = discovered.ifDone()
                val canDeleteNow = canDelete.ifDone()
                _state.update { s ->
                    s.copy(
                        people = peopleNow ?: s.people,
                        extras = extrasNow ?: s.extras,
                        similar = similarNow ?: s.similar,
                        discovered = discoveredNow ?: s.discovered,
                        canDelete = canDeleteNow ?: s.canDelete,
                        trailers = localNow?.let { mergeTrailers(s.trailers, it, remoteTrailers) } ?: s.trailers,
                        trailersPending = local != null && localNow == null,
                    )
                }
            }
        }

        /**
         * Called each time the page resumes. The first resume comes as the page opens, and
         * resumes before the film has been shown find nothing to refresh, so those do nothing.
         * Later ones (back from playing, or from a related title) refetch only the film and its
         * chosen tracks, as progress may have changed; the shelves and trailers stay as they are.
         */
        fun onResume() {
            if (resumes++ == 0 || !shown) return
            viewModelScope.launchDefault {
                val movie =
                    try {
                        getMovie()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Failed to refresh movie %s", itemId)
                        return@launchDefault
                    }
                val chosenStreams =
                    itemPlaybackRepository.getSelectedTracks(
                        itemId,
                        movie,
                        userPreferencesService.getCurrent(),
                    )
                _state.update {
                    it.copy(loading = DataLoadingState.Success(movie), chosenStreams = chosenStreams)
                }
            }
        }

        /**
         * All the trailers, waiting for the film's own ones if they are still loading (the trailer
         * button pressed before they arrived).
         */
        suspend fun awaitTrailers(): List<Trailer> {
            val local = localTrailers?.await().orEmpty()
            val current = state.value.trailers
            return mergeTrailers(current, local, current.filterNot { it is LocalTrailer })
        }

        fun setWatched(
            itemId: UUID,
            played: Boolean,
        ) = viewModelScope.launchDefault {
            try {
                favoriteWatchManager.setWatched(itemId, played)
                getMovie().let { movie ->
                    _state.update {
                        it.copy(loading = DataLoadingState.Success(movie))
                    }
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Error updating watch status for movie %s", itemId)
                showToast(context, "Something went wrong...")
            }
        }

        fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
        ) = viewModelScope.launchDefault {
            try {
                favoriteWatchManager.setFavorite(itemId, favorite)
                val movie = getMovie()
                _state.update {
                    it.copy(loading = DataLoadingState.Success(movie))
                }
                if (itemId != movie.id) {
                    viewModelScope.launchIO {
                        val people = peopleFavorites.getPeopleFor(movie)
                        _state.update { it.copy(people = people) }
                    }
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Error updating favorite  %s", itemId)
                showToast(context, "Something went wrong...")
            }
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

        fun maybePlayThemeSong(itemId: UUID) {
            viewModelScope.launchIO {
                themeSongPlayer.playThemeFor(itemId)
                addCloseable {
                    themeSongPlayer.stop()
                }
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
                state.value.movie?.let { item ->
                    val result =
                        itemPlaybackRepository.getSelectedTracks(
                            itemId,
                            item,
                            userPreferencesService.getCurrent(),
                        )
                    _state.update { it.copy(chosenStreams = result) }
                }
            }
        }

        fun deleteItem(item: BaseItem) {
            deleteItem(context, mediaManagementService, item) {
                navigationManager.goBack()
            }
        }
    }

data class MovieState(
    val loading: DataLoadingState<BaseItem> = DataLoadingState.Pending,
    val trailers: List<Trailer> = emptyList(),
    val people: List<Person> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val extras: List<ExtrasItem> = emptyList(),
    val similar: List<BaseItem> = emptyList(),
    val discovered: List<DiscoverItem> = emptyList(),
    val chosenStreams: ChosenStreams? = null,
    val canDelete: Boolean = false,
    /** The film has trailer files of its own that are still loading. */
    val trailersPending: Boolean = false,
) {
    val movie: BaseItem? = (loading as? DataLoadingState.Success<BaseItem>)?.data
}
