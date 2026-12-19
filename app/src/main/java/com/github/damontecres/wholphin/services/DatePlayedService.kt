package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.services.hilt.IoCoroutineScope
import com.github.damontecres.wholphin.ui.collectLatestIn
import com.github.damontecres.wholphin.util.GetEpisodesRequestHandler
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.google.common.cache.CacheBuilder
import dagger.hilt.android.qualifiers.ActivityContext
import dagger.hilt.android.scopes.ActivityScoped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Caches when media was lasted played. This is mostly used by the combined Continue Watching & Next Up home row.
 *
 * Also counts the watched and favourite changes that leave Home's rows out of date ([homeChanges]).
 */
@Singleton
class DatePlayedService
    @Inject
    constructor(
        private val api: ApiClient,
        @param:IoCoroutineScope private val scope: CoroutineScope,
    ) {
        private val datePlayedCache =
            CacheBuilder
                .newBuilder()
                .maximumSize(AppPreference.HomePageItems.max)
                .expireAfterWrite(2, TimeUnit.HOURS)
                .build<SeriesItemId, Deferred<LocalDateTime>>()

        private val _homeChanges = MutableStateFlow(HomeChanges())

        /**
         * Counts the changes that can alter Home's rows. Home remembers the value it loaded with
         * and fetches the affected rows again when it differs.
         */
        val homeChanges: StateFlow<HomeChanges> = _homeChanges

        /** Records that something's watched state may have changed (playback, marked watched). */
        fun markWatchedChanged() {
            _homeChanges.update { it.copy(watched = it.watched + 1) }
        }

        /** Records that something was added to or removed from the favourites. */
        fun markFavoriteChanged() {
            _homeChanges.update { it.copy(favorites = it.favorites + 1) }
        }

        private fun getLastPlayed(
            seriesId: UUID,
            item: BaseItem,
        ): Deferred<LocalDateTime> {
            val request =
                GetEpisodesRequest(
                    seriesId = seriesId,
                    adjacentTo = item.id,
                    limit = 1,
                )
            return scope.async(WholphinDispatchers.IO) {
                val premiereDate = item.data.premiereDate
                try {
                    val result =
                        GetEpisodesRequestHandler
                            .execute(
                                api,
                                request,
                            ).content.items
                            .firstOrNull()
                            ?.userData
                            ?.lastPlayedDate ?: LocalDateTime.MIN
                    if (premiereDate != null && result.isBefore(premiereDate)) {
                        premiereDate
                    } else {
                        result
                    }
                } catch (ex: InvalidStatusException) {
                    Timber.w(
                        "Error fetching series=%s, item=%s: %s",
                        seriesId,
                        item.id,
                        ex.localizedMessage,
                    )
                    LocalDateTime.MIN.coerceAtLeast(premiereDate ?: LocalDateTime.MIN)
                }
            }
        }

        /**
         * Get the logical timestamp when the item was last played.
         *
         * This is calculated using lastest of the actual last played timestamp of the item,
         * the previous episode's last played timestamp, and the episode's premiere date
         */
        suspend fun getLastPlayed(item: BaseItem): LocalDateTime? =
            withContext(WholphinDispatchers.IO) {
                val seriesId = item.data.seriesId
                return@withContext if (seriesId != null) {
                    datePlayedCache
                        .get(SeriesItemId(seriesId, item.id)) {
                            getLastPlayed(seriesId, item)
                        }.await()
                } else {
                    null
                }
            }

        /**
         * When each series was last played, from one request for the user's most recently played
         * episodes. Series with no episode among them are left out. Null if the request failed.
         */
        suspend fun getSeriesLastPlayed(userId: UUID): Map<UUID, LocalDateTime>? =
            withContext(WholphinDispatchers.IO) {
                try {
                    val episodes =
                        api.itemsApi
                            .getItems(
                                GetItemsRequest(
                                    userId = userId,
                                    recursive = true,
                                    includeItemTypes = listOf(BaseItemKind.EPISODE),
                                    isPlayed = true,
                                    sortBy = listOf(ItemSortBy.DATE_PLAYED),
                                    sortOrder = listOf(SortOrder.DESCENDING),
                                    limit = RECENT_EPISODES,
                                    enableImages = false,
                                    enableUserData = true,
                                    fields = emptyList(),
                                    enableTotalRecordCount = false,
                                ),
                            ).content.items
                    val lastPlayed = mutableMapOf<UUID, LocalDateTime>()
                    episodes.forEach { episode ->
                        val seriesId = episode.seriesId ?: return@forEach
                        val played = episode.userData?.lastPlayedDate ?: return@forEach
                        lastPlayed.merge(seriesId, played) { a, b -> maxOf(a, b) }
                    }
                    lastPlayed
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Error fetching recently played episodes")
                    null
                }
            }

        /**
         * The item's logical last-played time (see [getLastPlayed]) worked out from
         * [seriesLastPlayed], or null if its series isn't in there.
         */
        fun lastPlayedFrom(
            seriesLastPlayed: Map<UUID, LocalDateTime>?,
            item: BaseItem,
        ): LocalDateTime? {
            val played = item.data.seriesId?.let { seriesLastPlayed?.get(it) } ?: return null
            val premiereDate = item.data.premiereDate
            return if (premiereDate != null && played.isBefore(premiereDate)) premiereDate else played
        }

        /**
         * Remove the cached last date played for the given item's series
         *
         * Used for when a user plays this item
         */
        fun invalidate(item: BaseItem) {
            markWatchedChanged()
            item.data.seriesId?.let { seriesId ->
                Timber.d("Invalidating %s", seriesId)
                datePlayedCache.asMap().keys.removeIf { it.seriesId == seriesId }
            }
        }

        /**
         * Remove the cached last data played for the given item or its series
         */
        suspend fun invalidate(itemId: UUID) {
            markWatchedChanged()
            val seriesId =
                api.userLibraryApi.getItem(itemId = itemId).content.let {
                    if (it.type == BaseItemKind.SERIES) {
                        itemId
                    } else {
                        it.seriesId
                    }
                }
            if (seriesId != null) {
                Timber.d("Invalidating %s", seriesId)
                datePlayedCache.asMap().keys.removeIf { it.seriesId == seriesId }
            }
        }

        fun invalidateAll() {
            Timber.d("invalidateAll")
            datePlayedCache.invalidateAll()
        }

        companion object {
            /** How many of the most recently played episodes the one-request lookup reads. */
            const val RECENT_EPISODES = 100
        }
    }

/**
 * How many times watched state and favourites have changed in this session, so Home can tell
 * which of its rows are out of date.
 */
data class HomeChanges(
    val watched: Int = 0,
    val favorites: Int = 0,
)

/**
 * Invalidates the date played cached when the current user changes
 */
@ActivityScoped
class DatePlayedInvalidationService
    @Inject
    constructor(
        @param:ActivityContext private val context: Context,
        private val serverRepository: ServerRepository,
        private val datePlayedService: DatePlayedService,
    ) {
        private val activity = (context as AppCompatActivity)

        init {
            serverRepository.current.collectLatestIn(activity.lifecycleScope) {
                datePlayedService.invalidateAll()
            }
        }
    }

private data class SeriesItemId(
    val seriesId: UUID,
    val itemId: UUID,
)
