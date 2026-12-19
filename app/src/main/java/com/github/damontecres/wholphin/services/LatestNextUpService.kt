@file:UseSerializers(
    UUIDSerializer::class,
    LocalDateTimeSerializer::class,
)

package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.SlimItemFields
import com.github.damontecres.wholphin.util.LocalDateTimeSerializer
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.api.request.GetResumeItemsRequest
import org.jellyfin.sdk.model.serializer.UUIDSerializer
import timber.log.Timber
import java.time.LocalDateTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/**
 * Get continue watching and next up items for users
 */
@Singleton
class LatestNextUpService
    @Inject
    constructor(
        private val api: ApiClient,
        private val datePlayedService: DatePlayedService,
        private val displayPreferencesService: DisplayPreferencesService,
        private val favoriteWatchManager: FavoriteWatchManager,
    ) {
        /**
         * Get resume (continue watching) items for a user
         */
        suspend fun getResume(
            userId: UUID,
            limit: Int,
            includeEpisodes: Boolean,
            useSeriesForPrimary: Boolean = true,
        ): List<BaseItem> {
            val request =
                GetResumeItemsRequest(
                    userId = userId,
                    fields = SlimItemFields,
                    limit = limit,
                    mediaTypes = listOf(MediaType.VIDEO),
                    excludeItemTypes = if (!includeEpisodes) listOf(BaseItemKind.EPISODE) else null,
                    enableTotalRecordCount = false,
                )
            val items =
                api.itemsApi
                    .getResumeItems(request.copy(limit = limit + ONE_PER_SHOW_SPARE))
                    .content
                    .items
                    .map { BaseItem(it, useSeriesForPrimary) }
            return onePerShow(items) { it }.take(limit)
        }

        /**
         * Get next up items for a user
         */
        suspend fun getNextUp(
            userId: UUID,
            limit: Int,
            enableRewatching: Boolean,
            enableResumable: Boolean,
            maxDays: Int,
            useSeriesForPrimary: Boolean = true,
        ): List<BaseItem> =
            coroutineScope {
                // The removed-series list is read alongside the Next Up request
                val removed = async { getRemovedFromNextUp(userId) }
                val nextUp =
                    fetchNextUp(userId, limit, enableRewatching, enableResumable, maxDays, useSeriesForPrimary)
                val removedSeries = removed.await()
                nextUp.filter {
                    val seriesId = it.data.seriesId
                    if (seriesId != null && seriesId in removedSeries) {
                        // User has previously removed the series
                        val lastPlayedDate = it.data.userData?.lastPlayedDate
                        if (lastPlayedDate != null) {
                            // If item played it after it was removed, should include it
                            lastPlayedDate > removedSeries[seriesId]
                        } else {
                            // If unknown last played, filter out
                            false
                        }
                    } else {
                        true
                    }
                }
            }

        private suspend fun fetchNextUp(
            userId: UUID,
            limit: Int,
            enableRewatching: Boolean,
            enableResumable: Boolean,
            maxDays: Int,
            useSeriesForPrimary: Boolean,
        ): List<BaseItem> {
            val nextUpDateCutoff =
                maxDays.takeIf { it > 0 }?.let { LocalDateTime.now().minusDays(it.toLong()) }
            val request =
                GetNextUpRequest(
                    userId = userId,
                    fields = SlimItemFields,
                    imageTypeLimit = 1,
                    parentId = null,
                    limit = limit,
                    enableResumable = enableResumable,
                    enableUserData = true,
                    enableRewatching = enableRewatching,
                    nextUpDateCutoff = nextUpDateCutoff,
                    enableTotalRecordCount = false,
                )
            return api.tvShowsApi
                .getNextUp(request)
                .content
                .items
                .map { BaseItem(it, useSeriesForPrimary) }
        }

        /**
         * The combined Continue Watching & Next Up items. The resume items, the Next Up items and
         * when each series was last played are all fetched at the same time.
         */
        suspend fun getCombined(
            userId: UUID,
            limit: Int,
            enableRewatching: Boolean,
            maxDays: Int,
            useSeriesForPrimary: Boolean = true,
        ): List<BaseItem> =
            coroutineScope {
                val resume = async { getResume(userId, limit, true, useSeriesForPrimary) }
                val nextUp =
                    async { getNextUp(userId, limit, enableRewatching, false, maxDays, useSeriesForPrimary) }
                val seriesLastPlayed = async { datePlayedService.getSeriesLastPlayed(userId) }
                buildCombined(resume.await(), nextUp.await(), seriesLastPlayed.await())
            }

        /**
         * Create the combined Continue Watching & Next Up items
         *
         * A Next Up item is placed by when its series was last played (or its premiere, if
         * later). [seriesLastPlayed] answers most series at once; the rest are looked up one by one.
         *
         * @see [DatePlayedService]
         */
        suspend fun buildCombined(
            resume: List<BaseItem>,
            nextUp: List<BaseItem>,
            seriesLastPlayed: Map<UUID, LocalDateTime>? = null,
        ): List<BaseItem> =
            withContext(WholphinDispatchers.IO) {
                val start = System.currentTimeMillis()
                val semaphore = Semaphore(3)
                val nextUpLastPlayed =
                    nextUp
                        .map { item ->
                            async(WholphinDispatchers.IO) {
                                datePlayedService.lastPlayedFrom(seriesLastPlayed, item)
                                    ?: try {
                                        semaphore.withPermit {
                                            datePlayedService.getLastPlayed(item)
                                        }
                                    } catch (ex: CancellationException) {
                                        throw ex
                                    } catch (ex: Exception) {
                                        Timber.e(ex, "Error fetching %s", item.id)
                                        null
                                    }
                            }
                        }.awaitAll()
                val timestamps = mutableMapOf<UUID, LocalDateTime?>()
                nextUp.forEachIndexed { index, item -> timestamps[item.id] = nextUpLastPlayed[index] }
                resume.forEach { timestamps[it.id] = it.data.userData?.lastPlayedDate }
                val result = onePerShow((resume + nextUp).sortedByDescending { timestamps[it.id] }) { it }
                val duration = (System.currentTimeMillis() - start).milliseconds
                Timber.v("buildCombined took %s", duration)
                return@withContext result
            }

        /**
         * Remove a series from next up
         */
        suspend fun removeFromNextUp(
            userId: UUID,
            episode: BaseItem,
        ) {
            favoriteWatchManager.setWatched(episode.id, false)
            episode.data.seriesId?.let { seriesId ->
                displayPreferencesService.updateDisplayPreferences(userId) {
                    val removedIds =
                        get(REMOVED_KEY)
                            ?.let {
                                Json.decodeFromString<RemovedSeriesIds>(it).value
                            }.orEmpty()
                            .toMutableMap()
                    removedIds[seriesId] = LocalDateTime.now()
                    put(
                        REMOVED_KEY,
                        Json.encodeToString(RemovedSeriesIds(removedIds)),
                    )
                }
            }
        }

        /**
         * Get when series were removed from next up
         */
        suspend fun getRemovedFromNextUp(userId: UUID): Map<UUID, LocalDateTime> =
            displayPreferencesService
                .getDisplayPreferences(userId)
                .customPrefs[REMOVED_KEY]
                ?.let {
                    Json.decodeFromString<RemovedSeriesIds>(it).value
                }.orEmpty()

        suspend fun allowSeriesRemovedFromNextUp(
            userId: UUID,
            seriesId: UUID,
        ) {
            displayPreferencesService.updateDisplayPreferences(userId) {
                val ids =
                    get(REMOVED_KEY)
                        ?.let {
                            Json.decodeFromString<RemovedSeriesIds>(it).value
                        }.orEmpty()
                        .toMutableMap()
                ids.remove(seriesId)
                put(
                    REMOVED_KEY,
                    Json.encodeToString(RemovedSeriesIds(ids)),
                )
            }
        }

        /**
         * Check if user has watched a series since removing it
         */
        suspend fun updateRemovedFromNextUp(userId: UUID) {
            val removed = getRemovedFromNextUp(userId)
            val newRemoved = removed.toMutableMap()
            var changed = false
            removed.forEach { (seriesId, timestamp) ->
                val item =
                    api.itemsApi
                        .getItems(
                            userId = userId,
                            parentId = seriesId,
                            recursive = true,
                            includeItemTypes = listOf(BaseItemKind.EPISODE),
                            sortBy = listOf(ItemSortBy.DATE_PLAYED),
                            sortOrder = listOf(SortOrder.DESCENDING),
                            limit = 1,
                        ).content.items
                        .firstOrNull()
                if (item != null) {
                    val lastPlayed = item.userData?.lastPlayedDate
                    if (lastPlayed != null && lastPlayed > timestamp) {
                        Timber.v("Updating removed next up for series %s", seriesId)
                        newRemoved.remove(seriesId)
                        changed = true
                    }
                } else {
                    // Series doesn't exist anymore
                    Timber.v("Updating removed next up for missing series %s", seriesId)
                    newRemoved.remove(seriesId)
                    changed = true
                }
            }
            if (changed) {
                displayPreferencesService.updateDisplayPreferences(userId) {
                    put(
                        REMOVED_KEY,
                        Json.encodeToString(RemovedSeriesIds(newRemoved)),
                    )
                }
            }
        }

        companion object {
            const val REMOVED_KEY = "removeNextUp"
        }
    }

@Serializable
data class RemovedSeriesIds(
    val value: Map<UUID, LocalDateTime>,
)

/** Glassfin: extra resume items asked for, so a row is still full after [onePerShow] drops repeats. */
private const val ONE_PER_SHOW_SPARE = 10

/**
 * Glassfin: one tile per show, as the Apple TV app's Up Next has. Keeps each show's first item in
 * [items] (they come most recent first), so an episode left part-watched weeks ago doesn't sit
 * beside the one being watched now. Films and anything without a show are kept as they are.
 */
fun <T> onePerShow(
    items: List<T>,
    item: (T) -> BaseItem?,
): List<T> {
    val seen = HashSet<java.util.UUID>()
    return items.filter { t ->
        val seriesId = item(t)?.data?.seriesId
        seriesId == null || seen.add(seriesId)
    }
}
