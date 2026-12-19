package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.playStateApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.model.api.UserItemDataDto
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles toggling media as favorited or watched
 */
@Singleton
class FavoriteWatchManager
    @Inject
    constructor(
        private val api: ApiClient,
        private val datePlayedService: DatePlayedService,
    ) {
        suspend fun setWatched(
            itemId: UUID,
            played: Boolean,
        ): UserItemDataDto {
            datePlayedService.invalidate(itemId)
            val result =
                if (played) {
                    api.playStateApi.markPlayedItem(itemId).content
                } else {
                    api.playStateApi.markUnplayedItem(itemId).content
                }
            // Counted again now the server has it, in case Home refreshed while the call was out
            datePlayedService.markWatchedChanged()
            return result
        }

        suspend fun setFavorite(
            itemId: UUID,
            favorite: Boolean,
        ): UserItemDataDto {
            val result =
                if (favorite) {
                    api.userLibraryApi.markFavoriteItem(itemId).content
                } else {
                    api.userLibraryApi.unmarkFavoriteItem(itemId).content
                }
            // Home's favourites rows need fetching again
            datePlayedService.markFavoriteChanged()
            return result
        }

        suspend fun removeContinueWatching(item: BaseItem) {
        }
    }
