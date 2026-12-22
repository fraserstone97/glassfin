package com.github.damontecres.wholphin.ui.main

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.data.model.ServerUserConfig
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.HomePagePreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.DatePlayedService
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.HomeChanges
import com.github.damontecres.wholphin.services.HomeDataService
import com.github.damontecres.wholphin.services.HomePageResolvedSettings
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay
import com.github.damontecres.wholphin.services.HomeSettingsService
import com.github.damontecres.wholphin.services.LatestNextUpService
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.ServerReportService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.services.deleteItem
import com.github.damontecres.wholphin.ui.collectLatestIn
import com.github.damontecres.wholphin.ui.combinePair
import com.github.damontecres.wholphin.ui.data.RowColumn
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.main.settings.Library
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.ui.util.EmptyStringProvider
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.model.api.BaseItemKind
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** Rows loaded this recently are kept as they are when Home shows again, unless something changed. */
private const val FRESH_FOR_MS = 10 * 60 * 1000L

/** Rows this old are all loaded again when Home shows (as the hero's refresh). */
private const val STALE_AFTER_MS = 30 * 60 * 1000L

/** Rows on screen are refreshed only after this long, once the transition into Home has finished. */
private const val REFRESH_DELAY_MS = 350L

/** Home shows once this many rows with something in them have loaded at the top. */
private const val ROWS_BEFORE_SHOWING = 2

/**
 * Whether Home can show while rows are still loading: the leading rows that have finished include
 * the first [ROWS_BEFORE_SHOWING] that show something (an empty row is hidden), so nothing above
 * the fold can still appear or vanish. True once every row has finished.
 */
internal fun topRowsReady(
    rows: List<HomeRowLoadingState>,
    done: BooleanArray,
): Boolean {
    var visible = 0
    for (i in rows.indices) {
        if (!done[i]) return false
        val row = rows[i]
        if (row !is HomeRowLoadingState.Success || row.items.isNotEmpty()) visible++
        if (visible >= ROWS_BEFORE_SHOWING) return true
    }
    return true
}

/**
 * Rows whose items change when something is watched (or, with [includeFavorites], favourited),
 * plus the live TV row of programmes on now, which goes out of date by itself.
 */
private fun HomeRowConfig.changesWithWatching(includeFavorites: Boolean): Boolean =
    when (this) {
        is HomeRowConfig.ContinueWatching,
        is HomeRowConfig.NextUp,
        is HomeRowConfig.ContinueWatchingCombined,
        is HomeRowConfig.RecentlyAdded,
        is HomeRowConfig.TvPrograms,
        is HomeRowConfig.MewsPick,
        -> true

        is HomeRowConfig.Favorite -> includeFavorites

        else -> false
    }

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        val navigationManager: NavigationManager,
        val serverRepository: ServerRepository,
        val serverReportService: ServerReportService,
        private val navDrawerService: NavDrawerService,
        private val homeSettingsService: HomeSettingsService,
        private val homeDataService: HomeDataService,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val datePlayedService: DatePlayedService,
        private val backdropService: BackdropService,
        private val userPreferencesService: UserPreferencesService,
        private val mediaManagementService: MediaManagementService,
        private val latestNextUpService: LatestNextUpService,
    ) : ViewModel() {
        private val _state = MutableStateFlow(HomeState.EMPTY)
        val state: StateFlow<HomeState> = _state

        @Volatile
        private var dataLoadingJob: Job? = null

        /** When the rows last loaded, in full or in part. */
        @Volatile
        private var lastLoadedAt = 0L

        /** When the rows last loaded in full. */
        @Volatile
        private var lastFullLoadAt = 0L

        /** [DatePlayedService.homeChanges] as it was when the rows last loaded. */
        @Volatile
        private var loadedChanges = HomeChanges()

        /**
         * Set when the last load followed something being watched. Playback sends its final
         * position as it closes, which can reach the server after Home has already refreshed, so
         * the rows that change with watching are fetched once more the next time Home shows.
         */
        @Volatile
        private var recheckAfterWatching = false

        @VisibleForTesting
        internal var now: () -> Long = SystemClock::elapsedRealtime

        init {
            datePlayedService.invalidateAll()
            serverRepository.currentUserDtoFlow
                .combinePair(homeSettingsService.currentSettings)
                .collectLatestIn(viewModelScope) { (userDto, settings) ->
                    Timber.v(
                        "Got new userDto & settings, userId=%s, settings?=%s",
                        userDto?.id,
                        settings != HomePageResolvedSettings.EMPTY,
                    )
//                    Timber.v("userDto=%s", userDto)
                    dataLoadingJob?.cancel()
                    if (userDto == null) {
                        Timber.d("UserDto is null")
                        _state.update { HomeState.EMPTY }
                        return@collectLatestIn
                    }
                    if (settings == HomePageResolvedSettings.EMPTY) {
                        Timber.d("Home settings are empty")
                        _state.update { HomeState.EMPTY }
                        return@collectLatestIn
                    }
                    if (userDto.id != settings.userId) {
                        Timber.d("User IDs don't match: %s vs %s", userDto?.id, settings.userId)
                        _state.update { HomeState.EMPTY }
                        return@collectLatestIn
                    }
                    if (state.value.settings.userId != settings.userId) {
                        Timber.d("User changed")
                        _state.update { HomeState.EMPTY }
                    }
                    dataLoadingJob =
                        viewModelScope.launchIO {
                            loadHomeRows(userDto, settings)
                        }
                }
        }

        /**
         * Called whenever Home shows. Rows loaded under [FRESH_FOR_MS] ago are kept as they are
         * unless something was watched or favourited since. Otherwise only the rows that change
         * with watching (Continue Watching, Next Up, Recently Added, live TV on now, and Favourites
         * after a favourite changed) are fetched again, once the transition into Home has finished.
         * After a refresh that followed watching, they are fetched once more on the next visit.
         * Everything is reloaded only when the rows are [STALE_AFTER_MS] old or the settings changed.
         */
        fun init() {
            // Decided on the main thread, so two quick calls can't both start a load
            viewModelScope.launch(ExceptionHandler()) {
                Timber.d("init HomeViewModel")
                serverRepository.currentUserDto?.let { userDto ->
                    val job = dataLoadingJob
                    // No job yet: the first load is started by the collector above
                    if (job == null || job.isActive) {
                        Timber.v("Data loading job is active")
                        return@launch
                    }
                    val settings =
                        homeSettingsService.currentSettings.first { it != HomePageResolvedSettings.EMPTY }
                    if (userDto.id != settings.userId) {
                        Timber.d(
                            "Init user IDs don't match: %s vs %s",
                            userDto.id,
                            settings.userId,
                        )
                        return@launch
                    }
                    val state = state.value
                    val onScreen = state.loadingState == LoadingState.Success && state.settings == settings
                    // Switched off from adb, Home reloads every row each time it shows, straight
                    // away, as it used to: for comparing frame timings on the TV.
                    val reloadEveryTime = GlassDebug.skip("homefresh")
                    val now = now()
                    when {
                        reloadEveryTime || !onScreen || now - lastFullLoadAt >= STALE_AFTER_MS -> {
                            Timber.i("Reloading all Home rows")
                            dataLoadingJob =
                                viewModelScope.launchIO {
                                    if (onScreen && !reloadEveryTime) delay(REFRESH_DELAY_MS)
                                    loadHomeRows(userDto, settings)
                                }
                        }

                        datePlayedService.homeChanges.value != loadedChanges ||
                            recheckAfterWatching ||
                            now - lastLoadedAt >= FRESH_FOR_MS -> {
                            dataLoadingJob =
                                viewModelScope.launchIO {
                                    delay(REFRESH_DELAY_MS)
                                    refreshChangingRows(userDto, settings)
                                }
                        }

                        else -> {
                            Timber.v("Home rows are up to date")
                        }
                    }
                }
            }
        }

        suspend fun loadHomeRows(
            userDto: ServerUserConfig,
            settings: HomePageResolvedSettings,
        ) {
            Timber.i("Starting loadHomeRows")
            val startedAt = now()
            val changes = datePlayedService.homeChanges.value
            homeDataService.setHomeRowsReady(false)
            try {
                val preferences = userPreferencesService.getCurrent()
                val prefs = preferences.appPreferences.homePagePreferences

                val libraries =
                    navDrawerService.getAllUserLibraries(userDto.id, userDto.tvAccess)

                val state = state.value

                // Refreshing if a load has already occurred and the rows haven't significantly changed
                val refresh =
                    state.loadingState == LoadingState.Success && state.settings == settings
                Timber.v(
                    "refresh=%s, state.loadingState=%s, %s rows",
                    refresh,
                    state.loadingState,
                    settings.rows.size,
                )
                _state.update {
                    it.copy(
                        loadingState = if (refresh) LoadingState.Success else LoadingState.Loading,
                        refreshState = LoadingState.Loading,
                        settings = settings,
                        homeRows =
                            if (refresh) {
                                it.homeRows
                            } else {
                                List(settings.rows.size) {
                                    HomeRowLoadingState.Pending(EmptyStringProvider)
                                }
                            },
                    )
                }

                coroutineScope {
                    val semaphore = Semaphore(4)
                    val deferred =
                        settings.rows.map { row ->
                            async {
                                semaphore.withPermit {
                                    fetchRow(row, prefs, userDto, libraries, isRefresh = refresh)
                                }
                            }
                        }

                    if (refresh) {
                        // The rows are already on screen: swap them all in one update
                        val rows = deferred.awaitAll()
                        _state.update {
                            it.copy(
                                loadingState = LoadingState.Success,
                                refreshState = LoadingState.Success,
                                homeRows = rows,
                            )
                        }
                    } else {
                        // Home shows as soon as the rows at the top are in; the rest fill in
                        // below the fold as they arrive.
                        val rows =
                            MutableList<HomeRowLoadingState>(settings.rows.size) {
                                HomeRowLoadingState.Pending(EmptyStringProvider)
                            }
                        val done = BooleanArray(settings.rows.size)
                        var shown = false
                        val remaining = deferred.withIndex().toMutableList()
                        while (remaining.isNotEmpty()) {
                            val first =
                                select {
                                    // "Return" the first remaining that is completed
                                    remaining.forEach { (rowIndex, deferred) ->
                                        deferred.onAwait { rowIndex }
                                    }
                                }
                            // Take every row that has finished by now, so they go out together
                            val finished = remaining.filter { it.index == first || it.value.isCompleted }
                            remaining.removeAll(finished)
                            finished.forEach { (rowIndex, deferred) ->
                                rows[rowIndex] = deferred.await()
                                done[rowIndex] = true
                            }
                            Timber.v("Got row data index=%s", finished.map { it.index })
                            if (shown) {
                                _state.update { it.copy(homeRows = rows.toList()) }
                            } else if (topRowsReady(rows, done)) {
                                shown = true
                                Timber.i(
                                    "Home rows ready: %s of %s in %s ms",
                                    done.count { it },
                                    rows.size,
                                    now() - startedAt,
                                )
                                _state.update {
                                    it.copy(
                                        loadingState = LoadingState.Success,
                                        homeRows = rows.toList(),
                                    )
                                }
                            }
                        }
                        Timber.v("Got all rows")
                        _state.update {
                            it.copy(
                                loadingState = LoadingState.Success,
                                refreshState = LoadingState.Success,
                                homeRows = rows.toList(),
                            )
                        }
                    }
                }
                lastLoadedAt = now()
                lastFullLoadAt = lastLoadedAt
                recheckAfterWatching = changes.watched != loadedChanges.watched
                loadedChanges = changes
                Timber.d("Home page load complete")
                homeDataService.setHomeRowsReady(true)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Exception during home page loading")
                homeDataService.setHomeRowsReady(true)
                if (state.value.loadingState == LoadingState.Success) {
                    showToast(context, "Error refreshing home: ${ex.localizedMessage}")
                    _state.update { it.copy(refreshState = LoadingState.Error(ex)) }
                } else {
                    _state.update {
                        it.copy(loadingState = LoadingState.Error(ex))
                    }
                }
            }
        }

        /**
         * Fetches again only the rows that change with watching, and puts them on screen in one
         * update. A row that fails keeps what it showed.
         */
        private suspend fun refreshChangingRows(
            userDto: ServerUserConfig,
            settings: HomePageResolvedSettings,
        ) {
            val changes = datePlayedService.homeChanges.value
            val includeFavorites = changes.favorites != loadedChanges.favorites
            val indices =
                settings.rows.indices.filter { settings.rows[it].config.changesWithWatching(includeFavorites) }
            Timber.i("Refreshing %s Home rows (favourites: %s)", indices.size, includeFavorites)
            if (indices.isNotEmpty()) {
                homeDataService.setHomeRowsReady(false)
                try {
                    val prefs = userPreferencesService.getCurrent().appPreferences.homePagePreferences
                    val libraries = navDrawerService.getAllUserLibraries(userDto.id, userDto.tvAccess)
                    val refreshed =
                        coroutineScope {
                            val semaphore = Semaphore(4)
                            indices
                                .map { index ->
                                    async {
                                        semaphore.withPermit {
                                            val row = settings.rows[index]
                                            index to fetchRow(row, prefs, userDto, libraries, isRefresh = true)
                                        }
                                    }
                                }.awaitAll()
                        }
                    _state.update { state ->
                        if (state.settings != settings || state.homeRows.size != settings.rows.size) {
                            return@update state
                        }
                        val rows = state.homeRows.toMutableList()
                        refreshed.forEach { (index, row) ->
                            if (row !is HomeRowLoadingState.Error) rows[index] = row
                        }
                        state.copy(homeRows = rows)
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    // The rows on screen stay as they were; the next visit tries again
                    Timber.e(ex, "Exception refreshing home rows")
                    homeDataService.setHomeRowsReady(true)
                    return
                }
                homeDataService.setHomeRowsReady(true)
            }
            lastLoadedAt = now()
            recheckAfterWatching = changes.watched != loadedChanges.watched
            loadedChanges = changes
        }

        private suspend fun fetchRow(
            row: HomeRowConfigDisplay,
            prefs: HomePagePreferences,
            userDto: ServerUserConfig,
            libraries: List<Library>,
            isRefresh: Boolean,
        ): HomeRowLoadingState {
            Timber.v("Fetching row: %s", row)
            return try {
                homeDataService.fetchDataForRow(
                    row = row.config,
                    scope = viewModelScope,
                    prefs = prefs,
                    userDto = userDto,
                    libraries = libraries,
                    limit = prefs.maxItemsPerRow,
                    isRefresh = isRefresh,
                )
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: InvalidStatusException) {
                if (ex.status == 404) {
                    Timber.w(ex, "404 on row %s", row)
                    HomeRowLoadingState.Success(
                        row.title,
                        emptyList(),
                    )
                } else {
                    Timber.e(
                        ex,
                        "Error %s on row %s",
                        ex.status,
                        row,
                    )
                    HomeRowLoadingState.Error(
                        row.title,
                        exception = ex,
                    )
                }
            } catch (ex: Exception) {
                Timber.e(ex, "Error on row %s", row)
                HomeRowLoadingState.Error(
                    row.title,
                    exception = ex,
                )
            }
        }

        fun setWatched(
            itemId: UUID,
            played: Boolean,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            favoriteWatchManager.setWatched(itemId, played)
            withContext(WholphinDispatchers.Main) {
                init()
            }
        }

        fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
        ) = viewModelScope.launch(ExceptionHandler() + WholphinDispatchers.IO) {
            favoriteWatchManager.setFavorite(itemId, favorite)
            withContext(WholphinDispatchers.Main) {
                init()
            }
        }

        fun updateBackdrop(item: BaseItem) {
            viewModelScope.launchIO {
                backdropService.submit(item)
            }
        }

        fun deleteItem(
            position: RowColumn,
            item: BaseItem,
        ) {
            deleteItem(context, mediaManagementService, item) {
                viewModelScope.launchDefault {
                    val row = state.value.homeRows.getOrNull(position.row)
                    if (row is HomeRowLoadingState.Success) {
                        _state.update {
                            val newRow =
                                row.items.toMutableList().apply {
                                    removeAt(position.column)
                                }
                            it.copy(
                                homeRows =
                                    it.homeRows.toMutableList().apply {
                                        set(position.row, row.copy(items = newRow))
                                    },
                            )
                        }
                    }
                }
            }
        }

        fun canDelete(
            item: BaseItem,
            appPreferences: AppPreferences,
        ): Boolean = mediaManagementService.canDelete(item, appPreferences)

        fun removeFromNextUp(item: BaseItem) {
            if (item.type == BaseItemKind.EPISODE) {
                viewModelScope.launchDefault {
                    serverRepository.currentUser?.id?.let { userId ->
                        latestNextUpService.removeFromNextUp(userId, item)
                        init()
                    }
                }
            } else {
                Timber.w("Item is not an episode %s", item.id)
            }
        }
    }

data class HomeState(
    val loadingState: LoadingState,
    val refreshState: LoadingState,
    val homeRows: List<HomeRowLoadingState>,
    val settings: HomePageResolvedSettings,
) {
    companion object {
        val EMPTY =
            HomeState(
                LoadingState.Pending,
                LoadingState.Pending,
                emptyList(),
                HomePageResolvedSettings.EMPTY,
            )
    }
}

