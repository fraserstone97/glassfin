package com.github.damontecres.wholphin.services

import android.os.SystemClock
import com.github.damontecres.wholphin.util.audio.AudioSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.displayPreferencesApi
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Glassfin: the Audio Sync measured on the server for episodes and films whose sound is out of
 * step in the file itself. It's saved in each person's Jellyfin display preferences
 * ("mews-audio-sync", client "mews") as a map of version id to ms, the way the Mews suggestions
 * are. What's picked by hand on this TV always wins over it.
 */
@Singleton
class AudioSyncService
    @Inject
    constructor(
        private val api: ApiClient,
    ) {
        private val lock = Mutex()
        private var cachedFor: UUID? = null
        private var cachedAt = 0L
        private var cached: Map<String, Int> = emptyMap()

        /** The measured Audio Sync for a version ([key] from [keyOf]), or null when it has none. */
        suspend fun measuredMs(
            userId: UUID,
            key: String,
        ): Int? =
            lock.withLock {
                val now = SystemClock.elapsedRealtime()
                if (cachedFor != userId || now - cachedAt > CACHE_MS) {
                    try {
                        val saved =
                            api.displayPreferencesApi
                                .getDisplayPreferences(PREF_ID, userId, PREF_CLIENT)
                                .content.customPrefs[PREF_KEY]
                        cached = parse(saved)
                        cachedFor = userId
                        cachedAt = now
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: Exception) {
                        Timber.w(ex, "Audio Sync: couldn't read the measured values")
                        // Another person's values never apply; this person's last ones still do
                        if (cachedFor != userId) return null
                    }
                }
                cached[key]
            }

        companion object {
            const val PREF_ID = "mews-audio-sync"
            const val PREF_CLIENT = "mews"
            const val PREF_KEY = "offsets"
            private const val CACHE_MS = 10 * 60_000L

            /** Ids come with or without dashes, so they are compared without. */
            fun keyOf(id: String): String = id.replace("-", "").lowercase()

            /** The saved map, leaving out anything Audio Sync couldn't be set to by hand. */
            internal fun parse(saved: String?): Map<String, Int> =
                if (saved.isNullOrBlank()) {
                    emptyMap()
                } else {
                    Json
                        .decodeFromString<Map<String, Int>>(saved)
                        .filterValues { it in AudioSync.rangeMs }
                        .mapKeys { keyOf(it.key) }
                }
        }
    }
