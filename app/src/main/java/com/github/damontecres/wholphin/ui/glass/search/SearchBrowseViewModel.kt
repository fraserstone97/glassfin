package com.github.damontecres.wholphin.ui.glass.search

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.createGenreDestination
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.ui.components.GENRE_ART_CANDIDATES
import com.github.damontecres.wholphin.ui.components.pickDistinct
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.genresApi
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.ItemFields
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber

/** A Browse tile: a 2:3 picture with its name inside it, as tvOS 26's. */
data class BrowseTile(
    val key: String,
    val title: String,
    val imageUrl: String?,
    val destination: Destination,
)

/**
 * What Search shows before anything is typed: Recently Searched (titles opened from search, kept
 * on this TV: ten, each for thirty days, as Glass Home keeps them) and the Browse grid (the film
 * and TV libraries, then their main genres).
 */
@HiltViewModel
class SearchBrowseViewModel
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val api: ApiClient,
        private val serverRepository: ServerRepository,
        private val navDrawerService: NavDrawerService,
        private val imageUrlService: ImageUrlService,
    ) : ViewModel() {
        private val _browse = MutableStateFlow<List<BrowseTile>>(emptyList())
        val browse: StateFlow<List<BrowseTile>> = _browse
        private val _recent = MutableStateFlow<List<BaseItem>>(emptyList())
        val recent: StateFlow<List<BaseItem>> = _recent

        private val prefs get() = context.getSharedPreferences("glassfin_search", Context.MODE_PRIVATE)
        private val recentKey get() = "recent_" + (serverRepository.currentUser?.id?.toString() ?: "none")

        init {
            loadBrowse()
            loadRecent()
        }

        /** (id, time opened), newest first, within thirty days. */
        private fun readRecent(): List<Pair<UUID, Long>> {
            val now = System.currentTimeMillis()
            return prefs
                .getString(recentKey, "")
                .orEmpty()
                .split(',')
                .mapNotNull { e ->
                    val parts = e.split('|')
                    val id = parts.getOrNull(0)?.toUUIDOrNull() ?: return@mapNotNull null
                    val at = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                    (id to at).takeIf { now - at < RECENT_MS }
                }.sortedByDescending { it.second }
                .distinctBy { it.first }
                .take(RECENT)
        }

        private fun writeRecent(list: List<Pair<UUID, Long>>) {
            prefs.edit().putString(recentKey, list.joinToString(",") { "${it.first}|${it.second}" }).apply()
        }

        fun loadRecent() {
            viewModelScope.launchIO {
                val ids = readRecent().map { it.first }
                if (ids.isEmpty()) {
                    _recent.value = emptyList()
                    return@launchIO
                }
                try {
                    val items =
                        api.itemsApi
                            .getItems(
                                GetItemsRequest(
                                    userId = serverRepository.currentUser?.id,
                                    ids = ids,
                                    fields = listOf(ItemFields.GENRES, ItemFields.OVERVIEW, ItemFields.PRIMARY_IMAGE_ASPECT_RATIO),
                                ),
                            ).content.items
                            .associateBy { it.id }
                    _recent.value = ids.mapNotNull { items[it] }.map { BaseItem(it) }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Recently Searched")
                }
            }
        }

        /** A title opened from search goes to the front of Recently Searched. */
        fun opened(item: BaseItem) {
            val list = listOf(item.id to System.currentTimeMillis()) + readRecent().filter { it.first != item.id }
            writeRecent(list.take(RECENT))
            val now = listOf(item) + _recent.value.filter { it.id != item.id }
            _recent.value = now.take(RECENT)
        }

        fun clearRecent() {
            prefs.edit().remove(recentKey).apply()
            _recent.value = emptyList()
        }

        private fun loadBrowse() {
            viewModelScope.launchIO {
                try {
                    val libraries =
                        navDrawerService.state
                            .filter { it.allLibraries.isNotEmpty() }
                            .first()
                            .allLibraries
                            .filter { !it.isRecordingFolder }
                    val films = libraries.firstOrNull { it.collectionType == CollectionType.MOVIES }
                    val shows = libraries.firstOrNull { it.collectionType == CollectionType.TVSHOWS }
                    val userId = serverRepository.currentUser?.id
                    val tiles = mutableListOf<BrowseTile>()
                    for (lib in listOfNotNull(films, shows)) {
                        val kind = if (lib == films) BaseItemKind.MOVIE else BaseItemKind.SERIES
                        val art =
                            api.itemsApi
                                .getItems(
                                    GetItemsRequest(
                                        userId = userId,
                                        parentId = lib.itemId,
                                        recursive = true,
                                        includeItemTypes = listOf(kind),
                                        sortBy = listOf(ItemSortBy.RANDOM),
                                        imageTypes = listOf(ImageType.BACKDROP),
                                        limit = 1,
                                        enableTotalRecordCount = false,
                                    ),
                                ).content.items
                                .firstOrNull()
                        tiles +=
                            BrowseTile(
                                key = "lib_${lib.itemId}",
                                title = if (lib == films) "Films" else "TV Shows",
                                imageUrl = art?.let { backdrop(it.id, it.backdropImageTags?.firstOrNull()) },
                                destination = Destination.MediaItem(lib.itemId, lib.type, lib.collectionType),
                            )
                    }
                    _browse.value = tiles.toList()

                    val genreTiles =
                        listOfNotNull(films, shows).map { lib ->
                            val isFilms = lib == films
                            val kind = if (isFilms) BaseItemKind.MOVIE else BaseItemKind.SERIES
                            val genres =
                                api.genresApi
                                    .getGenres(
                                        userId = userId,
                                        parentId = lib.itemId,
                                        includeItemTypes = listOf(kind),
                                    ).content.items
                                    .filter { !it.name.isNullOrBlank() }
                            val order = if (isFilms) FILM_GENRES else TV_GENRES
                            val picked =
                                genres
                                    .filter { g -> order.any { it.equals(g.name, true) } }
                                    .sortedBy { g -> order.indexOfFirst { it.equals(g.name, true) } }
                                    .take(GENRES_EACH)
                            // Own lookup, not getGenreImageMap: that one caches per library, so a
                            // map of just these genres would leave the library's Genres page blank.
                            val art =
                                pickDistinct(
                                    picked
                                        .map { g -> viewModelScope.async { genreArt(userId, lib.itemId, kind, g.id) } }
                                        .awaitAll(),
                                ) { it.id }
                            val urls =
                                picked.indices.associate { i ->
                                    picked[i].id to art[i]?.let { backdrop(it.id, it.backdropImageTags?.firstOrNull()) }
                                }
                            picked.map { g ->
                                BrowseTile(
                                    key = "genre_${lib.itemId}_${g.id}",
                                    title = if (isFilms) filmLabel(g.name!!) else tvLabel(g.name!!),
                                    imageUrl = urls[g.id],
                                    destination =
                                        createGenreDestination(
                                            genreId = g.id,
                                            genreName = g.name!!,
                                            parentId = lib.itemId,
                                            parentName = lib.name,
                                            includeItemTypes = listOf(kind),
                                            collectionType = lib.collectionType,
                                        ),
                                )
                            }
                        }
                    // Films' and TV's genres taken in turn, so neither has all of the first row.
                    val a = genreTiles.getOrNull(0).orEmpty()
                    val b = genreTiles.getOrNull(1).orEmpty()
                    val mixed = (0 until maxOf(a.size, b.size)).flatMap { listOfNotNull(a.getOrNull(it), b.getOrNull(it)) }
                    _browse.value = tiles + mixed
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Browse")
                }
            }
        }

        /** A few random titles with backdrops from the genre in this library, for its art. */
        private suspend fun genreArt(
            userId: UUID?,
            parentId: UUID,
            kind: BaseItemKind,
            genreId: UUID,
        ): List<BaseItemDto> =
            try {
                api.itemsApi
                    .getItems(
                        GetItemsRequest(
                            userId = userId,
                            parentId = parentId,
                            recursive = true,
                            includeItemTypes = listOf(kind),
                            genreIds = listOf(genreId),
                            sortBy = listOf(ItemSortBy.RANDOM),
                            imageTypes = listOf(ImageType.BACKDROP),
                            imageTypeLimit = 1,
                            limit = GENRE_ART_CANDIDATES,
                            enableTotalRecordCount = false,
                        ),
                    ).content.items
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Genre art")
                emptyList()
            }

        private fun backdrop(
            id: UUID,
            tag: String?,
        ): String? =
            imageUrlService.getItemImageUrl(
                itemId = id,
                imageType = ImageType.BACKDROP,
                fillWidth = 700,
                fillHeight = 394,
                tag = tag,
                imageIndex = 0,
            )

        companion object {
            const val RECENT = 10
            const val RECENT_MS = 30L * 24 * 60 * 60 * 1000
            private const val GENRES_EACH = 8

            private val FILM_GENRES =
                listOf(
                    "Drama", "Comedy", "Thriller", "Action", "Science Fiction", "Crime", "Horror", "Romance",
                    "Animation", "Documentary", "Family", "Adventure", "Mystery", "Fantasy", "War", "History",
                    "Music", "Western",
                )
            private val TV_GENRES =
                listOf(
                    "Drama", "Comedy", "Crime", "Sci-Fi & Fantasy", "Science Fiction", "Documentary", "Mystery",
                    "Thriller", "Animation", "Action & Adventure", "Reality", "Kids", "Family", "War & Politics",
                    "Talk", "History",
                )

            fun filmLabel(name: String): String =
                when (name.lowercase()) {
                    "drama" -> "Dramas"
                    "comedy" -> "Comedies"
                    "thriller" -> "Thrillers"
                    "science fiction" -> "Sci-Fi"
                    "documentary" -> "Documentaries"
                    "family" -> "Kids & Family"
                    "mystery" -> "Mysteries"
                    "western" -> "Westerns"
                    else -> name
                }

            fun tvLabel(name: String): String =
                when (name.lowercase()) {
                    "sci-fi & fantasy", "science fiction" -> "Sci-Fi Series"
                    "animation" -> "Animated Series"
                    "reality" -> "Reality TV"
                    "documentary" -> "Docuseries"
                    "kids" -> "Kids' TV"
                    "action & adventure" -> "Action Series"
                    "war & politics" -> "War & Politics"
                    "talk" -> "Talk Shows"
                    else -> "$name Series"
                }
        }
    }
