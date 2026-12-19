package com.github.damontecres.wholphin.services

import android.content.Context
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import com.github.damontecres.wholphin.data.ServerPreferencesDao
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.NavPinType
import com.github.damontecres.wholphin.data.model.ServerUserConfig
import com.github.damontecres.wholphin.services.hilt.DefaultCoroutineScope
import com.github.damontecres.wholphin.ui.collectLatestIn
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.main.settings.Library
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.nav.NavDrawerItem
import com.github.damontecres.wholphin.ui.nav.ServerNavDrawerItem
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.supportedCollectionTypes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.UserDto
import timber.log.Timber
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.hours

/**
 * Gets the items to show in the nav drawer
 */
@Singleton
class NavDrawerService
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        @param:DefaultCoroutineScope private val coroutineScope: CoroutineScope,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val serverPreferencesDao: ServerPreferencesDao,
        private val seerrServerRepository: SeerrServerRepository,
        private val musicService: MusicService,
    ) {
        private val _state = MutableStateFlow(NavDrawerItemState())
        val state: StateFlow<NavDrawerItemState> = _state

        /** The current user's libraries, shared by Home, the hero, Home settings and the drawer. */
        private val libraries = MutableStateFlow<UserLibraries?>(null)
        private val librariesLock = Mutex()

        /** Bumped whenever the cached libraries are dropped, so a fetch already out doesn't refill them. */
        private val librariesGeneration = AtomicInteger()

        @VisibleForTesting
        internal var now: () -> Long = SystemClock::elapsedRealtime

        init {
            var lastUserId: UUID? = null
            var lastUserDto: ServerUserConfig? = null
            // Handle updating the nav drawer when the user changes
            combine(
                serverRepository.currentUserFlow,
                serverRepository.currentUserDtoFlow,
                seerrServerRepository.active,
            ) { user, userDto, discoverActive ->
                Triple(user, userDto, discoverActive)
            }.collectLatestIn(coroutineScope) { (user, userDto, discoverActive) ->
                Timber.d(
                    "User updated: user=%s, userDto=%s, discoverActive=%s",
                    user?.id,
                    userDto?.id,
                    discoverActive,
                )
                // Another user, or a change to this user's server settings (which libraries they
                // can see, and in what order), means the libraries must be fetched again.
                val previousDto = lastUserDto
                if (lastUserId != null && user?.id != lastUserId) {
                    invalidateLibraries()
                } else if (
                    previousDto != null &&
                    userDto != null &&
                    previousDto.id == userDto.id &&
                    previousDto != userDto
                ) {
                    invalidateLibraries()
                }
                lastUserId = user?.id
                if (userDto != null) lastUserDto = userDto
                try {
                    if (user != null && userDto != null && user.id == userDto.id) {
                        updateNavDrawer(user, userDto, discoverActive)
                    } else {
                        _state.update { NavDrawerItemState() }
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Error updating nav drawer")
                    showToast(context, "Error fetching user's views")
                }
            }

            // Handle when music is actively playing or not
            coroutineScope.launchDefault {
                musicService.state.collectLatest { music ->
                    Timber.v("MusicService updated")
                    when (music.status) {
                        NowPlayingStatus.PLAYING -> {
                            _state.update {
                                it.copy(
                                    nowPlayingEnabled = true,
                                    nowPlayingTitle = music.currentItemTitle,
                                )
                            }
                        }

                        NowPlayingStatus.IDLE -> {
                            _state.update {
                                it.copy(
                                    nowPlayingEnabled = false,
                                    nowPlayingTitle = null,
                                )
                            }
                        }

                        NowPlayingStatus.PAUSED -> {
                            delay(2.hours)
                            _state.update {
                                it.copy(
                                    nowPlayingEnabled = false,
                                    nowPlayingTitle = null,
                                )
                            }
                        }
                    }
                }
            }
        }

        /**
         * Get all the libraries the user has access to
         *
         * Fetched once and kept for the session: callers asking at the same time share one
         * request. The list is fetched again after [LIBRARIES_MAX_AGE_MS], for another user, or
         * after [invalidateLibraries].
         */
        suspend fun getAllUserLibraries(
            userId: UUID,
            tvAccess: Boolean,
        ): List<Library> =
            librariesLock.withLock {
                libraries.value
                    ?.takeIf {
                        it.userId == userId &&
                            it.tvAccess == tvAccess &&
                            now() - it.fetchedAt < LIBRARIES_MAX_AGE_MS
                    }?.let { return@withLock it.libraries }
                val generation = librariesGeneration.get()
                val fetched = fetchAllUserLibraries(userId, tvAccess)
                if (generation == librariesGeneration.get()) {
                    libraries.value = UserLibraries(userId, tvAccess, fetched, now())
                }
                fetched
            }

        /**
         * Drops the cached libraries, so the next request fetches them again
         */
        fun invalidateLibraries() {
            librariesGeneration.incrementAndGet()
            libraries.value = null
        }

        private suspend fun fetchAllUserLibraries(
            userId: UUID,
            tvAccess: Boolean,
        ): List<Library> =
            coroutineScope {
                // Both requests go out together
                val recordingFoldersAsync =
                    async {
                        if (tvAccess) {
                            try {
                                api.liveTvApi
                                    .getRecordingFolders(userId = userId)
                                    .content.items
                                    .map { it.id }
                                    .toSet()
                            } catch (ex: InvalidStatusException) {
                                if (ex.status == 401 || ex.status == 403) {
                                    Timber.w("Got HTTP %s querying for recording folders", ex.status)
                                    emptySet()
                                } else {
                                    throw ex
                                }
                            }
                        } else {
                            emptySet()
                        }
                    }
                val userViews =
                    api.userViewsApi
                        .getUserViews(userId = userId)
                        .content.items
                val recordingFolders = recordingFoldersAsync.await()
                userViews
                    .filter { it.collectionType in supportedCollectionTypes || it.id in recordingFolders }
                    .map {
                        Library(
                            itemId = it.id,
                            name = it.name ?: "",
                            type = it.type,
                            collectionType = it.collectionType ?: CollectionType.UNKNOWN,
                            isRecordingFolder = it.id in recordingFolders,
                        )
                    }
            }

        /**
         * Get the libraries that the user has not "pinned". These will show in the More section.
         */
        suspend fun getFilteredUserLibraries(
            user: JellyfinUser,
            tvAccess: Boolean,
        ): List<Library> {
            val pins =
                serverPreferencesDao
                    .getNavDrawerPinnedItems(user)
                    .associateBy { it.itemId }
            val libraries =
                getAllUserLibraries(user.id, tvAccess)
                    .filterNot { pins[ServerNavDrawerItem.getId(it.itemId)]?.type == NavPinType.UNPINNED }
            return libraries
        }

        /**
         * Update the current state of the nav drawer items
         */
        suspend fun updateNavDrawer(
            user: JellyfinUser,
            userDto: ServerUserConfig,
            discoverActive: Boolean,
        ) {
            val builtins =
                buildList {
                    add(NavDrawerItem.Favorites)
                    if (discoverActive) add(NavDrawerItem.Discover)
                }
            val allLibraries = getAllUserLibraries(user.id, userDto.tvAccess)
            val libraries =
                allLibraries
                    .map {
                        val destination =
                            if (it.isRecordingFolder) {
                                Destination.Recordings(it.itemId)
                            } else {
                                Destination.MediaItem(
                                    it.itemId,
                                    it.type,
                                    it.collectionType,
                                )
                            }
                        ServerNavDrawerItem(
                            itemId = it.itemId,
                            name = it.name,
                            destination = destination,
                            type = it.collectionType,
                        )
                    }
            val allItems = builtins + libraries

            val navDrawerPins =
                withContext(WholphinDispatchers.IO) {
                    serverPreferencesDao.getNavDrawerPinnedItems(user).associateBy { it.itemId }
                }

            val items = mutableListOf<NavDrawerItem>()
            val moreItems = mutableListOf<NavDrawerItem>()
            allItems
                // Sort by order if non-default, existing items before customize will have -1 value
                // New items from the server will get Int.MAX_VALUE
                // Items the user doesn't have access to anymore will be skipped
                .sortedBy { navDrawerPins[it.id]?.order?.takeIf { it >= 0 } ?: Int.MAX_VALUE }
                .forEach {
                    // Assume pinned if unknown
                    val pinned = navDrawerPins[it.id]?.type ?: NavPinType.PINNED
                    if (pinned == NavPinType.PINNED) {
                        items.add(it)
                    } else {
                        moreItems.add(it)
                    }
                }

            _state.update {
                it.copy(
                    items = items,
                    moreItems = moreItems,
                    allLibraries = allLibraries,
                )
            }
        }
    }

/** The libraries fetched for a user, and when. */
private data class UserLibraries(
    val userId: UUID,
    val tvAccess: Boolean,
    val libraries: List<Library>,
    val fetchedAt: Long,
)

/** How long the cached libraries are used before being fetched again (as Home's full reload). */
private const val LIBRARIES_MAX_AGE_MS = 30 * 60 * 1000L

data class NavDrawerItemState(
    val items: List<NavDrawerItem> = emptyList(),
    val moreItems: List<NavDrawerItem> = emptyList(),
    val nowPlayingEnabled: Boolean = false,
    val nowPlayingTitle: String? = null,
    val allLibraries: List<Library> = emptyList(),
)

val UserDto.tvAccess: Boolean get() = policy?.enableLiveTvAccess == true
