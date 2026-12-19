package com.github.damontecres.wholphin.ui.glass.home

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.FavoriteWatchManager
import com.github.damontecres.wholphin.services.HomeDataService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.appleSeasonEpisode
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.sockets.subscribe
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.LibraryChangedMessage
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetLatestMediaRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** How long Home waits for the hero before showing without it. */
private const val HERO_WAIT_MS = 4000L

/**
 * Coming back to Home after this long reloads the hero, so titles added while the app sat in the
 * background (a TV app can run for days) appear without restarting it.
 */
private const val REFRESH_AFTER_MS = 30 * 60 * 1000L

/**
 * How long after Jellyfin's last "library changed" message the hero reloads: the sorter files a
 * film and its subtitles, or several films, in a burst of messages, and one reload covers them.
 */
private const val LIBRARY_SETTLE_MS = 5_000L

/** Slides whose Play button is worked out before the hero first shows (the first and its neighbours). */
private const val RESOLVE_FIRST = 3

/** How long the remaining Play buttons wait for Home's rows to finish loading before going ahead. */
private const val ROWS_WAIT_MS = 10_000L

/** How many shows' Play buttons are worked out at once after the first few. */
private const val RESOLVE_REST_AT_ONCE = 2

/**
 * The hero's titles from the Recently Added rows' items: an episode or season stands for its show
 * (from [series]), each title once, only those with a logo and a backdrop, newest first (films by
 * when they were added, shows by their newest episode).
 */
internal fun heroTitles(
    latest: List<BaseItemDto>,
    series: Map<UUID, BaseItemDto>,
): List<BaseItemDto> =
    latest
        .mapNotNull {
            when (it.type) {
                BaseItemKind.EPISODE, BaseItemKind.SEASON -> series[it.seriesId] ?: latest.firstOrNull { s -> s.id == it.seriesId }
                else -> it
            }
        }.distinctBy { it.id }
        .filter { it.imageTags?.containsKey(ImageType.LOGO) == true && !it.backdropImageTags.isNullOrEmpty() }
        .sortedByDescending { if (it.type == BaseItemKind.SERIES) it.dateLastMediaAdded ?: it.dateCreated else it.dateCreated }

/**
 * One slide of Home's hero ("EpicStage"): a recently added film or show with a title logo and
 * backdrop, and what its Play button plays.
 */
data class HeroSlide(
    val item: BaseItem,
    /** The film itself, or the show's next episode; null for a show not worked out yet. */
    val playTarget: BaseItem?,
    /** "Play", "Resume", "Play S1, E1", "Resume S2, E3". */
    val playLabel: String,
)

/**
 * Feeds the hero with everything in Home's Recently Added rows for films and shows (the same
 * request and length), newest first: films by when they were added, shows by their newest
 * episode. Titles without a logo or a backdrop are left out, and a show appears once.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class GlassHeroViewModel
    @Inject
    constructor(
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val userPreferencesService: UserPreferencesService,
        private val favoriteWatchManager: FavoriteWatchManager,
        private val navDrawerService: NavDrawerService,
        private val homeDataService: HomeDataService,
        val navigationManager: NavigationManager,
    ) : ViewModel() {
        private val _slides = MutableStateFlow<List<HeroSlide>?>(null)
        val slides: StateFlow<List<HeroSlide>?> = _slides

        private var loadedFor: UUID? = null
        private var loadedAt = 0L
        private var loadJob: Job? = null

        init {
            // New titles join the hero as soon as Jellyfin has them, instead of after the half
            // hour load() otherwise waits. Jellyfin tells its clients whenever items are added or removed;
            // the reload happens behind the hero already showing, so nothing flickers. Collected on
            // the main thread, like Home's own calls to load().
            viewModelScope.launch {
                api.webSocket
                    .subscribe<LibraryChangedMessage>()
                    .filter { msg ->
                        Timber.d(
                            "Hero: library changed message (%d added, %d removed, %d updated)",
                            msg.data?.itemsAdded?.size ?: 0,
                            msg.data?.itemsRemoved?.size ?: 0,
                            msg.data?.itemsUpdated?.size ?: 0,
                        )
                        val info = msg.data
                        !info?.itemsAdded.isNullOrEmpty() || !info?.itemsRemoved.isNullOrEmpty()
                    }.debounce(LIBRARY_SETTLE_MS)
                    .catch { ex -> Timber.w(ex, "Hero: library change messages stopped; Home's half-hourly reload still applies") }
                    .collect {
                        if (loadedFor != null) {
                            Timber.i("Hero: library changed, reloading")
                            load(force = true)
                        }
                    }
            }
        }

        /** Loads the hero, or reloads it if it is older than [REFRESH_AFTER_MS]; call when Home shows. */
        fun load(force: Boolean = false) {
            val userId = serverRepository.currentUser?.id ?: return
            val fresh = loadedFor == userId && _slides.value != null && SystemClock.elapsedRealtime() - loadedAt < REFRESH_AFTER_MS
            if (!force && (fresh || loadJob?.isActive == true)) return
            if (force) loadJob?.cancel()
            if (loadedFor != userId) _slides.value = null
            loadedFor = userId
            loadJob =
                viewModelScope.launchIO {
                    try {
                        val first = _slides.value == null
                        // Home waits for the hero the first time, so a slow server mustn't hold it
                        // up for long; a refresh happens behind a hero already showing.
                        val slides = if (first) withTimeoutOrNull(HERO_WAIT_MS) { fetch(userId) } else fetch(userId)
                        if (slides != null) {
                            _slides.value = slides
                            loadedAt = SystemClock.elapsedRealtime()
                            resolveRest(userId)
                        } else if (_slides.value == null) {
                            _slides.value = emptyList()
                        }
                    } catch (ex: Exception) {
                        if (ex is CancellationException) throw ex
                        Timber.e(ex, "Hero load failed")
                        if (_slides.value == null) _slides.value = emptyList()
                    }
                }
        }

        private suspend fun fetch(userId: UUID): List<HeroSlide> {
            val limit =
                userPreferencesService
                    .getCurrent()
                    .appPreferences.homePagePreferences.maxItemsPerRow
                    .takeIf { it > 0 } ?: 25
            // No cast (PEOPLE): the hero doesn't show it, and it's most of the response.
            val fields =
                listOf(
                    ItemFields.OVERVIEW,
                    ItemFields.GENRES,
                    ItemFields.CHILD_COUNT,
                    ItemFields.DATE_CREATED,
                    ItemFields.DATE_LAST_MEDIA_ADDED,
                )
            val images = listOf(ImageType.LOGO, ImageType.BACKDROP)
            // The same library list Home and the sidebar use (shared, not fetched again)
            val tvAccess = serverRepository.currentUserDto?.takeIf { it.id == userId }?.tvAccess ?: false
            val views =
                navDrawerService
                    .getAllUserLibraries(userId, tvAccess)
                    .filter { it.collectionType == CollectionType.MOVIES || it.collectionType == CollectionType.TVSHOWS }
            val latest =
                coroutineScope {
                    views
                        .map { view ->
                            async {
                                api.userLibraryApi
                                    .getLatestMedia(
                                        GetLatestMediaRequest(
                                            userId = userId,
                                            parentId = view.itemId,
                                            fields = fields,
                                            enableImageTypes = images,
                                            imageTypeLimit = 1,
                                            enableUserData = true,
                                            groupItems = true,
                                            limit = limit,
                                        ),
                                    ).content
                            }
                        }.awaitAll()
                        .flatten()
                }
            // An episode or season in the shows row stands for its show.
            val seriesIds =
                latest
                    .filter { it.type == BaseItemKind.EPISODE || it.type == BaseItemKind.SEASON }
                    .mapNotNull { it.seriesId }
                    .distinct()
                    .filter { id -> latest.none { it.id == id } }
            val series =
                if (seriesIds.isEmpty()) {
                    emptyMap()
                } else {
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                userId = userId,
                                ids = seriesIds,
                                fields = fields,
                                enableImageTypes = images,
                                imageTypeLimit = 1,
                                enableUserData = true,
                            ),
                        ).content.items
                        .associateBy { it.id }
                }
            val chosen = heroTitles(latest, series)
            val slides =
                chosen.map { dto ->
                    val item = BaseItem(dto, false)
                    if (dto.type == BaseItemKind.SERIES) {
                        // Kept from the last load until worked out again, so a refresh doesn't flicker.
                        _slides.value?.firstOrNull { it.item.id == dto.id }?.copy(item = item) ?: HeroSlide(item, null, "Play")
                    } else {
                        val resume = (dto.userData?.playbackPositionTicks ?: 0L) > 0L
                        HeroSlide(item, item, if (resume) "Resume" else "Play")
                    }
                }
            // The first few shows' Play buttons are worked out before the hero shows; the rest
            // follow straight after (resolveRest).
            return coroutineScope {
                slides
                    .mapIndexed { i, slide ->
                        async { if (i < RESOLVE_FIRST) resolve(userId, slide) else slide }
                    }.awaitAll()
            }
        }

        /**
         * Works out the Play button of every show not done yet, then updates the hero once. Waits
         * for Home's rows to finish loading first, and asks for two shows at a time, so these
         * requests never hold up the rows.
         */
        private suspend fun resolveRest(userId: UUID) {
            if (_slides.value?.drop(RESOLVE_FIRST)?.any { it.item.type == BaseItemKind.SERIES } != true) return
            // Switched off from adb, they all go out at once straight away, as they used to: for
            // comparing timings on the TV.
            val holdBack = !GlassDebug.skip("herodefer")
            if (holdBack) withTimeoutOrNull(ROWS_WAIT_MS) { homeDataService.homeRowsReady.first { it } }
            val current = _slides.value ?: return
            val semaphore = Semaphore(RESOLVE_REST_AT_ONCE)
            val resolved =
                coroutineScope {
                    current
                        .drop(RESOLVE_FIRST)
                        .map {
                            async {
                                if (holdBack) semaphore.withPermit { resolve(userId, it) } else resolve(userId, it)
                            }
                        }.awaitAll()
                }
            _slides.update { list ->
                if (list == null) return@update null
                val byId = resolved.associateBy { it.item.id }
                list.map { slide -> byId[slide.item.id]?.takeIf { slide.item.type == BaseItemKind.SERIES } ?: slide }
            }
        }

        /** A show's slide with what Play plays: its next episode, or the first if not started. */
        private suspend fun resolve(
            userId: UUID,
            slide: HeroSlide,
        ): HeroSlide {
            if (slide.item.type != BaseItemKind.SERIES) return slide
            val seriesId = slide.item.id
            return coroutineScope {
                // Ask for the first episode at the same time, for shows not started
                val first = async { firstEpisode(userId, seriesId) }
                val next =
                    try {
                        api.tvShowsApi
                            .getNextUp(
                                GetNextUpRequest(
                                    userId = userId,
                                    seriesId = seriesId,
                                    limit = 1,
                                    enableResumable = true,
                                    enableRewatching = false,
                                    enableUserData = true,
                                    fields = listOf(ItemFields.OVERVIEW),
                                ),
                            ).content.items
                            .firstOrNull()
                    } catch (ex: Exception) {
                        if (ex is CancellationException) throw ex
                        null
                    }
                val ep = next ?: first.await()
                if (next != null) first.cancel()
                val se = ep?.appleSeasonEpisode()
                val resume = (ep?.userData?.playbackPositionTicks ?: 0L) > 0L
                slide.copy(
                    playTarget = ep?.let { BaseItem(it, false) },
                    playLabel =
                        when {
                            se == null -> "Play"
                            resume -> "Resume $se"
                            else -> "Play $se"
                        },
                )
            }
        }

        private suspend fun firstEpisode(
            userId: UUID,
            seriesId: UUID,
        ) = try {
            api.itemsApi
                .getItems(
                    GetItemsRequest(
                        userId = userId,
                        parentId = seriesId,
                        includeItemTypes = listOf(BaseItemKind.EPISODE),
                        recursive = true,
                        sortBy = listOf(ItemSortBy.PARENT_INDEX_NUMBER, ItemSortBy.INDEX_NUMBER),
                        sortOrder = listOf(SortOrder.ASCENDING, SortOrder.ASCENDING),
                        limit = 1,
                        enableUserData = true,
                    ),
                ).content.items
                .firstOrNull()
        } catch (ex: Exception) {
            null
        }

        fun play(slide: HeroSlide) {
            slide.playTarget?.let { return navigationManager.navigateTo(Destination.Playback(it)) }
            // A show whose next episode isn't known yet: work it out now.
            val userId = serverRepository.currentUser?.id ?: return open(slide)
            viewModelScope.launchIO {
                val target = resolve(userId, slide).playTarget
                withContext(Dispatchers.Main) {
                    if (target != null) navigationManager.navigateTo(Destination.Playback(target)) else open(slide)
                }
            }
        }

        fun open(slide: HeroSlide) {
            navigationManager.navigateTo(slide.item.destination())
        }

        fun toggleFavorite(slide: HeroSlide) {
            val newValue = !slide.item.favorite
            viewModelScope.launchIO {
                favoriteWatchManager.setFavorite(slide.item.id, newValue)
                _slides.update { list ->
                    list?.map {
                        if (it.item.id == slide.item.id) {
                            it.copy(
                                item =
                                    BaseItem(
                                        it.item.data.copy(userData = it.item.data.userData?.copy(isFavorite = newValue)),
                                        false,
                                    ),
                            )
                        } else {
                            it
                        }
                    }
                }
            }
        }
    }
