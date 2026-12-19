package com.github.damontecres.wholphin.ui.detail

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.services.DeletedItem
import com.github.damontecres.wholphin.services.ExtrasService
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.PeopleFavorites
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.ui.detail.series.EpisodeList
import com.github.damontecres.wholphin.ui.detail.series.SeasonEpisodeIds
import com.github.damontecres.wholphin.ui.detail.series.SeriesPageType
import com.github.damontecres.wholphin.ui.detail.series.SeriesViewModel
import com.github.damontecres.wholphin.ui.detail.series.initialSeasonIndex
import com.github.damontecres.wholphin.ui.successQueryResult
import com.github.damontecres.wholphin.ui.successResponse
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import com.github.damontecres.wholphin.util.successValue
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.operations.ItemsApi
import org.jellyfin.sdk.api.operations.LibraryApi
import org.jellyfin.sdk.api.operations.TvShowsApi
import org.jellyfin.sdk.api.operations.UserLibraryApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

/**
 * The show page loads its seasons and next-up episode alongside the show, opens on the right
 * season, and keeps each season's episodes so going back to one is instant.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesViewModelLoadTest {
    private val testDispatcher = StandardTestDispatcher()

    private val api = mockk<ApiClient>(relaxed = true)
    private val userLibraryApi = mockk<UserLibraryApi>()
    private val itemsApi = mockk<ItemsApi>()
    private val tvShowsApi = mockk<TvShowsApi>()
    private val libraryApi = mockk<LibraryApi>()
    private val serverRepository = mockk<ServerRepository>(relaxed = true)
    private val peopleFavorites = mockk<PeopleFavorites>()
    private val trailerService = mockk<TrailerService>()
    private val extrasService = mockk<ExtrasService>()
    private val seerrService = mockk<SeerrService>(relaxed = true)
    private val mediaManagementService = mockk<MediaManagementService>(relaxed = true)

    private val seriesId = UUID.randomUUID()
    private val seriesDto = BaseItemDto(id = seriesId, type = BaseItemKind.SERIES, name = "Show")
    private val seasons = (1..3).map { season(it) }
    private val episodes = seasons.associate { s -> s.id to (1..4).map { episode(s, it) } }

    /** When each request started, in virtual time. */
    private val started = mutableMapOf<String, Long>()

    private fun season(n: Int) =
        BaseItemDto(id = UUID.randomUUID(), type = BaseItemKind.SEASON, name = "Season $n", indexNumber = n, seriesId = seriesId)

    private fun episode(
        season: BaseItemDto,
        n: Int,
    ) = BaseItemDto(
        id = UUID.randomUUID(),
        type = BaseItemKind.EPISODE,
        name = "Episode $n",
        indexNumber = n,
        parentIndexNumber = season.indexNumber,
        seasonId = season.id,
        parentId = season.id,
        seriesId = seriesId,
    )

    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        every { api.userLibraryApi } returns userLibraryApi
        every { api.itemsApi } returns itemsApi
        every { api.tvShowsApi } returns tvShowsApi
        every { api.libraryApi } returns libraryApi
        every { serverRepository.currentUser } returns null

        coEvery { userLibraryApi.getItem(seriesId) } coAnswers {
            started.putIfAbsent("series", testDispatcher.scheduler.currentTime)
            delay(300)
            successResponse(seriesDto)
        }
        coEvery { itemsApi.getItems(any<GetItemsRequest>()) } coAnswers {
            started.putIfAbsent("seasons", testDispatcher.scheduler.currentTime)
            delay(100)
            successQueryResult(seasons)
        }
        stubNextUp(null)
        coEvery { tvShowsApi.getEpisodes(any<GetEpisodesRequest>()) } coAnswers {
            val request = firstArg<GetEpisodesRequest>()
            delay(150)
            successQueryResult(episodes.getValue(request.seasonId!!))
        }
        coEvery { tvShowsApi.getEpisodes(seriesId = seriesId, limit = 1, fields = any()) } returns
            successQueryResult(listOf(episodes.getValue(seasons[0].id)[0]))
        coEvery { libraryApi.getSimilarItems(any<GetSimilarItemsRequest>()) } returns successQueryResult()
        coEvery { peopleFavorites.getPeopleFor(any()) } returns emptyList()
        coEvery { extrasService.getExtras(any()) } returns emptyList()
        every { trailerService.getRemoteTrailers(any()) } returns emptyList()
        coEvery { trailerService.getLocalTrailers(any()) } returns emptyList()
        coEvery { seerrService.similar(any()) } returns emptyList()
        every { seerrService.active } returns flowOf(false)
        every { mediaManagementService.deletedItemFlow } returns MutableSharedFlow<DeletedItem>()
    }

    @After
    fun tearDown() {
        WholphinDispatchers.reset()
    }

    private fun stubNextUp(next: BaseItemDto?) {
        coEvery { tvShowsApi.getNextUp(seriesId = seriesId, fields = any(), enableResumable = true) } coAnswers {
            started.putIfAbsent("nextUp", testDispatcher.scheduler.currentTime)
            delay(100)
            successQueryResult(listOfNotNull(next))
        }
    }

    private fun createViewModel(asked: SeasonEpisodeIds? = null) =
        SeriesViewModel(
            api = api,
            context = mockk(relaxed = true),
            serverRepository = serverRepository,
            navigationManager = mockk(relaxed = true),
            itemPlaybackRepository = mockk(relaxed = true),
            themeSongPlayer = mockk(relaxed = true),
            favoriteWatchManager = mockk(relaxed = true),
            peopleFavorites = peopleFavorites,
            trailerService = trailerService,
            extrasService = extrasService,
            streamChoiceService = mockk(relaxed = true),
            serverReportService = mockk(relaxed = true),
            userPreferencesService = mockk(relaxed = true),
            backdropService = mockk(relaxed = true),
            seerrService = seerrService,
            mediaManagementService = mediaManagementService,
            seriesId = seriesId,
            seasonEpisodeIds = asked,
            seriesPageType = SeriesPageType.DETAILS,
        )

    private fun shownSeason(viewModel: SeriesViewModel) = (viewModel.state.value.episodes as? EpisodeList.Success)?.seasonId

    @Test
    fun `seasons and next up load alongside the show`() =
        runTest(testDispatcher) {
            stubNextUp(episodes.getValue(seasons[1].id)[2])
            val viewModel = createViewModel()
            advanceUntilIdle()

            val seriesStart = started.getValue("series")
            assertEquals(seriesStart, started.getValue("seasons"))
            assertEquals(seriesStart, started.getValue("nextUp"))
            assertTrue(viewModel.state.value.series.successValue != null)
            assertEquals(seasons[1].id, viewModel.nextUp.value?.data?.seasonId)
        }

    @Test
    fun `the page opens on the next-up episode's season`() =
        runTest(testDispatcher) {
            stubNextUp(episodes.getValue(seasons[1].id)[2])
            val viewModel = createViewModel()
            advanceUntilIdle()

            assertEquals(1, viewModel.state.value.initialSeasonIndex)
            assertEquals(seasons[1].id, shownSeason(viewModel))
            assertEquals(2, (viewModel.state.value.episodes as EpisodeList.Success).initialEpisodeIndex)
            coVerify(exactly = 0) { tvShowsApi.getEpisodes(match<GetEpisodesRequest> { it.seasonId == seasons[0].id }) }
        }

    @Test
    fun `the page opens on the asked-for episode's season`() =
        runTest(testDispatcher) {
            stubNextUp(episodes.getValue(seasons[1].id)[2])
            val asked = episodes.getValue(seasons[2].id)[1]
            coEvery { userLibraryApi.getItem(asked.id) } returns successResponse(asked)
            val viewModel = createViewModel(SeasonEpisodeIds(seasons[2].id, 3, asked.id, 2))
            advanceUntilIdle()

            assertEquals(2, viewModel.state.value.initialSeasonIndex)
            assertEquals(seasons[2].id, shownSeason(viewModel))
            assertEquals(1, (viewModel.state.value.episodes as EpisodeList.Success).initialEpisodeIndex)
        }

    @Test
    fun `the first season is chosen when nothing points elsewhere`() {
        val items = seasons.map { BaseItem(it) }
        val nextUp = BaseItem(episodes.getValue(seasons[1].id)[0])
        assertEquals(0, initialSeasonIndex(items, null, null))
        assertEquals(1, initialSeasonIndex(items, null, nextUp))
        assertEquals(2, initialSeasonIndex(items, SeasonEpisodeIds(seasons[2].id, 3, null, null), nextUp))
        // An asked-for season matched by number when its id is not in the list.
        assertEquals(2, initialSeasonIndex(items, SeasonEpisodeIds(UUID.randomUUID(), 3, null, null), nextUp))
        // Next up in a season that is not listed.
        assertEquals(0, initialSeasonIndex(items, null, BaseItem(episode(season(9), 1))))
    }

    @Test
    fun `going back to a season uses the episodes already loaded`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(seasons[0].id, shownSeason(viewModel))

            viewModel.loadEpisodesAt(seasons[1].id, 2, null, null)
            // The previous season stays on show until the new one has loaded.
            assertEquals(seasons[0].id, shownSeason(viewModel))
            advanceUntilIdle()
            assertEquals(seasons[1].id, shownSeason(viewModel))

            viewModel.loadEpisodesAt(seasons[0].id, 1, null, null)
            // Already loaded, so shown at once.
            assertEquals(seasons[0].id, shownSeason(viewModel))
            advanceUntilIdle()

            coVerify(exactly = 1) { tvShowsApi.getEpisodes(match<GetEpisodesRequest> { it.seasonId == seasons[0].id }) }
            coVerify(exactly = 1) { tvShowsApi.getEpisodes(match<GetEpisodesRequest> { it.seasonId == seasons[1].id }) }
        }

    @Test
    fun `a season prefetched from its tab is shown at once when chosen`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.prefetchEpisodes(seasons[2].id, 3, null, null)
            advanceUntilIdle()
            assertEquals(seasons[0].id, shownSeason(viewModel))

            viewModel.loadEpisodesAt(seasons[2].id, 3, null, null)
            assertEquals(seasons[2].id, shownSeason(viewModel))
            coVerify(exactly = 1) { tvShowsApi.getEpisodes(match<GetEpisodesRequest> { it.seasonId == seasons[2].id }) }
        }

    @Test
    fun `a season chosen and left before it loads is not shown`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.loadEpisodesAt(seasons[1].id, 2, null, null)
            viewModel.loadEpisodesAt(seasons[2].id, 3, null, null)
            advanceUntilIdle()

            assertEquals(seasons[2].id, shownSeason(viewModel))
        }

    @Test
    fun `a season chosen while the row refreshes after playing keeps its own row`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(seasons[0].id, shownSeason(viewModel))

            // Back from playing: the season on show refreshes, slowly.
            coEvery { tvShowsApi.getEpisodes(match<GetEpisodesRequest> { it.seasonId == seasons[0].id }) } coAnswers {
                delay(1000)
                successQueryResult(episodes.getValue(seasons[0].id))
            }
            viewModel.onResumePage()
            viewModel.onResumePage()
            // Another season is chosen before that refresh is back.
            viewModel.loadEpisodesAt(seasons[1].id, 2, null, null)
            advanceUntilIdle()

            assertEquals(seasons[1].id, shownSeason(viewModel))
        }
}
