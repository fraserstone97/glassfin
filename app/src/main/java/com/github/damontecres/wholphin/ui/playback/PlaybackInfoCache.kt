package com.github.damontecres.wholphin.ui.playback

import android.os.SystemClock
import com.github.damontecres.wholphin.preferences.PlayerBackend
import kotlinx.coroutines.Deferred
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import java.util.UUID

/** Everything a PlaybackInfo request asks the server for. An answer is only reused for the very same request. */
internal data class PlaybackInfoKey(
    val itemId: UUID,
    val sourceId: String?,
    val audioIndex: Int?,
    val subtitleIndex: Int?,
    val maxBitrate: Long,
    val backend: PlayerBackend,
    val enableDirectPlay: Boolean,
    val enableDirectStream: Boolean,
)

/**
 * PlaybackInfo answers asked for ahead of need: for the item about to start (while its player is
 * built) and for the next one (while Up Next shows or the end credits run). Each answer is used at
 * most once and only for two minutes, so a play session or stream choice is never stale; anything
 * else asks the server afresh.
 */
internal class PlaybackInfoCache(
    private val maxAgeMs: Long = MAX_AGE_MS,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private class Entry(
        val key: PlaybackInfoKey,
        val answer: Deferred<PlaybackInfoResponse>,
        val item: BaseItemDto?,
        val atMs: Long,
    )

    private val entries = ArrayList<Entry>(MAX_ENTRIES + 1)

    /** Keeps [answer] for [key] in place of any older one, with the freshly fetched [item] it was chosen from, if any. */
    @Synchronized
    fun put(
        key: PlaybackInfoKey,
        answer: Deferred<PlaybackInfoResponse>,
        item: BaseItemDto? = null,
    ) {
        prune()
        entries.removeAll { (it.key == key).also { same -> if (same) it.answer.cancel() } }
        entries += Entry(key, answer, item, clock())
        while (entries.size > MAX_ENTRIES) entries.removeAt(0).answer.cancel()
    }

    /** Whether an answer for exactly [key] is kept and still in time. */
    @Synchronized
    fun contains(key: PlaybackInfoKey): Boolean {
        prune()
        return entries.any { it.key == key }
    }

    /** The answer kept for exactly [key], which is then forgotten; null if there is none in time. */
    @Synchronized
    fun take(key: PlaybackInfoKey): Deferred<PlaybackInfoResponse>? {
        prune()
        val index = entries.indexOfFirst { it.key == key }
        return if (index < 0) null else entries.removeAt(index).answer
    }

    /** The item as fetched with a kept answer for [itemId], if there is one in time. */
    @Synchronized
    fun freshItem(itemId: UUID): BaseItemDto? {
        prune()
        return entries.lastOrNull { it.key.itemId == itemId && it.item != null }?.item
    }

    private fun prune() {
        val now = clock()
        entries.removeAll { (now - it.atMs > maxAgeMs).also { old -> if (old) it.answer.cancel() } }
    }

    companion object {
        const val MAX_AGE_MS = 120_000L
        private const val MAX_ENTRIES = 2
    }
}
