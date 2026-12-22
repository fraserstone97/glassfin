package com.github.damontecres.wholphin.services

import android.os.SystemClock
import com.github.damontecres.wholphin.ui.HomeItemFields
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.displayPreferencesApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Glassfin: the Mews suggestion rows for the person signed in ("Top Picks for …", "Because You
 * Watched …", "Watch Again", then categories to browse), which sit under Recently Added on Home.
 *
 * They are worked out on the server for each person from their own viewing (the Mac's recs.py,
 * every 20 minutes) and saved in that person's Jellyfin display preferences ("mews-recs", client
 * "mews"), so they are read here with the person's own sign-in. Home asks for them a slot at a
 * time ([HomeRowConfig.MewsPick]); one read of the saved rows serves all the slots of a load.
 */
@Singleton
class MewsPicksService
    @Inject
    constructor(
        private val api: ApiClient,
    ) {
        @Serializable
        private data class Saved(
            val version: Int = 1,
            val generated: String? = null,
            val rows: List<SavedRow> = emptyList(),
        )

        @Serializable
        private data class SavedRow(
            val id: String,
            val title: String,
            val items: List<String> = emptyList(),
        )

        data class Row(
            val title: String,
            val items: List<BaseItemDto>,
        )

        private val json = Json { ignoreUnknownKeys = true }
        private val lock = Mutex()
        private var cachedFor: UUID? = null
        private var cachedAt = 0L
        private var cached: List<SavedRow> = emptyList()

        private suspend fun saved(userId: UUID): List<SavedRow> =
            lock.withLock {
                val now = SystemClock.elapsedRealtime()
                if (cachedFor == userId && now - cachedAt < CACHE_MS) return cached
                val rows =
                    try {
                        val prefs =
                            api.displayPreferencesApi
                                .getDisplayPreferences(PREF_ID, userId, PREF_CLIENT)
                                .content
                        prefs.customPrefs["rows"]
                            ?.let { json.decodeFromString<Saved>(it).rows }
                            .orEmpty()
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Mews picks: couldn't read the saved rows")
                        emptyList()
                    }
                Timber.i("Mews picks: %d rows saved for this person", rows.size)
                cachedFor = userId
                cachedAt = now
                cached = rows
                rows
            }

        /** The row in [slot] for this person (null when they have fewer rows), its titles in order. */
        suspend fun slot(
            userId: UUID,
            slot: Int,
            limit: Int,
        ): Row? {
            val row = saved(userId).getOrNull(slot) ?: return null
            Timber.d("Mews picks: slot %d is %s (%d titles)", slot, row.title, row.items.size)
            // A limit of 0 is Home's "no limit"
            val ids =
                row.items
                    .mapNotNull { uuidOf(it) }
                    .let { if (limit > 0) it.take(limit) else it }
            if (ids.isEmpty()) return null
            val found =
                api.itemsApi
                    .getItems(
                        GetItemsRequest(
                            userId = userId,
                            ids = ids,
                            fields = HomeItemFields,
                            enableUserData = true,
                            imageTypeLimit = 1,
                        ),
                    ).content.items
                    .associateBy { it.id }
            // In the order the server ranked them; anything no longer visible to them drops out
            return Row(row.title, ids.mapNotNull { found[it] })
        }

        companion object {
            /** Jellyfin's ids come without dashes ("0a1b2c3d4e5f6071…"); UUID.fromString needs them. */
            internal fun uuidOf(id: String): UUID? =
                runCatching {
                    val hex = id.replace("-", "")
                    if (hex.length != 32) return null
                    UUID.fromString(
                        "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
                            "${hex.substring(16, 20)}-${hex.substring(20)}",
                    )
                }.getOrNull()

            const val PREF_ID = "mews-recs"
            const val PREF_CLIENT = "mews"

            /**
             * How many suggestion rows Home leaves room for: the person's own at the top, then
             * categories to browse (the server makes ten to twelve; places left over don't show).
             */
            const val SLOTS = 12

            /** One read of the saved rows serves a whole Home load. */
            private const val CACHE_MS = 30_000L
        }
    }
