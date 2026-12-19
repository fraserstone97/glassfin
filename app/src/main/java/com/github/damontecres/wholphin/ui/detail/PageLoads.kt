package com.github.damontecres.wholphin.ui.detail

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.LocalTrailer
import com.github.damontecres.wholphin.data.model.Trailer
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/*
 * Title pages (film, show, episode) show their main item first and load the shelves under it
 * afterwards. The shelves wait for the push and the fade-in to finish, then load together and
 * land in one update, so the page is laid out once more instead of once per shelf.
 */

/** How long a title page waits after its first content before loading the shelves. */
const val PAGE_SETTLE_MS = 350L

/** How long the shelves wait for each other before the ones that have arrived are shown. */
const val PAGE_BATCH_MS = 500L

/** Starts [block] on the IO dispatcher. A failure is logged and gives null, so a batch never fails. */
fun <T> CoroutineScope.loadAsync(
    what: String,
    block: suspend () -> T,
): Deferred<T?> =
    async(WholphinDispatchers.IO) {
        try {
            block()
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.e(ex, "Error loading %s", what)
            null
        }
    }

/** The result if this has finished without failing, else null, without waiting. */
@OptIn(ExperimentalCoroutinesApi::class)
fun <T> Deferred<T>.ifDone(): T? = if (isCompleted && getCompletionExceptionOrNull() == null) getCompleted() else null

/**
 * Waits up to [PAGE_BATCH_MS] for all of [loads], then calls [publish] once with whatever has
 * arrived. If anything was slower, [publish] runs once more in [scope] when the rest are in,
 * so the caller can carry on meanwhile.
 */
suspend fun publishTogether(
    scope: CoroutineScope,
    loads: List<Deferred<*>>,
    publish: () -> Unit,
) {
    withTimeoutOrNull(PAGE_BATCH_MS) { loads.awaitAll() }
    // Taken before publishing, so a load that finishes in between is never left out.
    val late = loads.filterNot { it.isCompleted }
    publish()
    if (late.isNotEmpty()) {
        scope.launch(WholphinDispatchers.Default) {
            late.awaitAll()
            publish()
        }
    }
}

/**
 * The trailers to show once the title's own (local) trailers are known: those first, then the
 * remote ones. Local trailers found earlier are kept when [local] is empty, so a refresh never
 * makes the list shorter.
 */
fun mergeTrailers(
    current: List<Trailer>,
    local: List<Trailer>,
    remote: List<Trailer>,
): List<Trailer> = local.ifEmpty { current.filterIsInstance<LocalTrailer>() } + remote

/**
 * The title's own trailer files, if it has any: a load that starts when first started or awaited
 * (the shelves, or the trailer button pressed before them). A failure gives an empty list.
 */
fun CoroutineScope.lazyLocalTrailers(
    trailerService: TrailerService,
    item: BaseItem,
): Deferred<List<Trailer>>? {
    if ((item.data.localTrailerCount ?: 0) <= 0) return null
    return async(WholphinDispatchers.IO, start = CoroutineStart.LAZY) {
        try {
            trailerService.getLocalTrailers(item)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Exception) {
            Timber.e(ex, "Error fetching local trailers for %s", item.id)
            emptyList()
        }
    }
}
