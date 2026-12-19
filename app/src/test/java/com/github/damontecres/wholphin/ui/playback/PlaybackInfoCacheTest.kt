package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.preferences.PlayerBackend
import kotlinx.coroutines.CompletableDeferred
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class PlaybackInfoCacheTest {
    private var now = 0L
    private val cache = PlaybackInfoCache(clock = { now })

    private val key =
        PlaybackInfoKey(
            itemId = UUID.randomUUID(),
            sourceId = "source",
            audioIndex = 1,
            subtitleIndex = 3,
            maxBitrate = 120_000_000L,
            backend = PlayerBackend.EXO_PLAYER,
            enableDirectPlay = true,
            enableDirectStream = true,
        )

    private fun answer() = CompletableDeferred(PlaybackInfoResponse(mediaSources = emptyList(), playSessionId = "session"))

    /** An answer still on its way, which can be dropped. */
    private fun pending() = CompletableDeferred<PlaybackInfoResponse>()

    @Test
    fun `an answer is used once, for the very same request`() {
        val answer = answer()
        cache.put(key, answer)

        assertNull(cache.take(key.copy(audioIndex = 2)))
        assertNull(cache.take(key.copy(subtitleIndex = null)))
        assertNull(cache.take(key.copy(maxBitrate = 8_000_000L)))
        assertNull(cache.take(key.copy(backend = PlayerBackend.MPV)))
        assertNull(cache.take(key.copy(enableDirectPlay = false)))
        assertTrue(cache.contains(key))
        assertSame(answer, cache.take(key))
        assertNull(cache.take(key))
    }

    @Test
    fun `an answer lasts two minutes`() {
        val answer = pending()
        cache.put(key, answer)

        now += PlaybackInfoCache.MAX_AGE_MS
        assertTrue(cache.contains(key))
        now += 1
        assertFalse(cache.contains(key))
        assertNull(cache.take(key))
        assertTrue(answer.isCancelled)
    }

    @Test
    fun `a newer answer replaces the older one`() {
        val old = pending()
        val new = answer()
        cache.put(key, old)
        cache.put(key, new)

        assertTrue(old.isCancelled)
        assertSame(new, cache.take(key))
    }

    @Test
    fun `the item fetched with an answer is kept with it`() {
        val item = BaseItemDto(id = key.itemId, type = BaseItemKind.EPISODE)
        cache.put(key, answer(), item)

        assertSame(item, cache.freshItem(key.itemId))
        assertNull(cache.freshItem(UUID.randomUUID()))
        assertNotNull(cache.take(key))
        assertNull(cache.freshItem(key.itemId))
    }
}
