package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Person
import dagger.hilt.android.qualifiers.ApplicationContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gets people in media, specifically to check if they are favorited or not
 */
@Singleton
class PeopleFavorites
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
    ) {
        suspend fun getPeopleFor(item: BaseItem): List<Person> {
            val people = item.data.people.orEmpty()
            if (people.isEmpty()) return emptyList()
            val favorites = favoriteIds(people.map { it.id })
            return people.map { Person.fromDto(context, it, it.id in favorites, api) }
        }

        /**
         * Which of [ids] are favourites. Only the favourites are asked for, without images or
         * other fields, so the reply is small (usually empty) even for a long cast.
         */
        private suspend fun favoriteIds(ids: List<UUID>): Set<UUID> =
            ids
                .distinct()
                .chunked(50)
                .flatMap { chunk ->
                    api.itemsApi
                        .getItems(
                            GetItemsRequest(
                                ids = chunk,
                                isFavorite = true,
                                enableImages = false,
                                enableUserData = true,
                                fields = emptyList(),
                                enableTotalRecordCount = false,
                            ),
                        ).content.items
                        // Checked again here, in case a server ignores the favourites filter.
                        .filter { it.userData?.isFavorite == true }
                        .map { it.id }
                }.toSet()
    }
