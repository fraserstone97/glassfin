package com.github.damontecres.wholphin.ui.detail

import com.github.damontecres.wholphin.data.ExtrasItem
import com.github.damontecres.wholphin.data.ItemPlaybackRepository
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.LocalTrailer
import com.github.damontecres.wholphin.data.model.Person
import com.github.damontecres.wholphin.data.model.RemoteTrailer
import com.github.damontecres.wholphin.services.ExtrasService
import com.github.damontecres.wholphin.services.MediaManagementService
import com.github.damontecres.wholphin.services.PeopleFavorites
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.services.TrailerService
import com.github.damontecres.wholphin.test.movie
import com.github.damontecres.wholphin.ui.detail.movie.MovieState
import com.github.damontecres.wholphin.ui.detail.movie.MovieViewModel
import com.github.damontecres.wholphin.ui.successQueryResult
import com.github.damontecres.wholphin.ui.successResponse
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.libraryApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.operations.LibraryApi
import org.jellyfin.sdk.api.operations.UserLibraryApi
import org.jellyfin.sdk.model.api.PersonKind
import org.jellyfin.sdk.model.api.request.GetSimilarItemsRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

/**
 * The film page shows the film first, then everything under it in one update once the page has
 * settled, and coming back to the page refetches only what playing can change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MovieViewModelLoadTest {
    private val testDispatcher = StandardTestDispatcher()

    private val api = mockk<ApiClient>(relaxed = true)
    private val userLibraryApi = mockk<UserLibraryApi>()
    private val libraryApi = mockk<LibraryApi>()
    private val serverRepository = mockk<ServerRepository>(relaxed = true)
    private val itemPlaybackRepository = mockk<ItemPlaybackRepository>()
    private val peopleFavorites = mockk<PeopleFavorites>()
    private val trailerService = mockk<TrailerService>()
    private val extrasService = mockk<ExtrasService>()
    private val seerrService = mockk<SeerrService>(relaxed = true)
    private val mediaManagementService = mockk<MediaManagementService>(relaxed = true)

    private val movieId = UUID.randomUUID()
    private val movieDto = movie(id = movieId).copy(localTrailerCount = 1)
    private val person = Person(UUID.randomUUID(), "Actor", "Role", PersonKind.ACTOR, null, false)
    private val extra = mockk<ExtrasItem>()
    private val similarDto = movie(name = "Similar")
    private val localTrailer = LocalTrailer(BaseItem(movie(name = "Trailer")))
    private val remoteTrailer = RemoteTrailer("Trailer", "https://example.invalid/trailer", null)

    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        every { api.userLibraryApi } returns userLibraryApi
        every { api.libraryApi } returns libraryApi
        every { serverRepository.currentUser } returns null
        coEvery { userLibraryApi.getItem(movieId) } coAnswers {
            delay(200)
            successResponse(movieDto)
        }
        coEvery { itemPlaybackRepository.getSelectedTracks(any(), any(), any()) } returns null
        coEvery { peopleFavorites.getPeopleFor(any()) } coAnswers {
            delay(200)
            listOf(person)
        }
        coEvery { extrasService.getExtras(movieId) } coAnswers {
            delay(100)
            listOf(extra)
        }
        stubSimilar(300)
        every { trailerService.getRemoteTrailers(any()) } returns listOf(remoteTrailer)
        coEvery { trailerService.getLocalTrailers(any()) } coAnswers {
            delay(150)
            listOf(localTrailer)
        }
        coEvery { seerrService.similar(any()) } returns emptyList()
        coEvery { mediaManagementService.canDelete(any()) } returns false
    }

    @After
    fun tearDown() {
        WholphinDispatchers.reset()
    }

    private fun stubSimilar(delayMs: Long) {
        coEvery { libraryApi.getSimilarItems(any<GetSimilarItemsRequest>()) } coAnswers {
            delay(delayMs)
            successQueryResult(listOf(similarDto))
        }
    }

    private fun createViewModel() =
        MovieViewModel(
            api = api,
            seerrService = seerrService,
            context = mockk(relaxed = true),
            navigationManager = mockk(relaxed = true),
            serverRepository = serverRepository,
            itemPlaybackRepository = itemPlaybackRepository,
            streamChoiceService = mockk(relaxed = true),
            serverReportService = mockk(relaxed = true),
            themeSongPlayer = mockk(relaxed = true),
            favoriteWatchManager = mockk(relaxed = true),
            peopleFavorites = peopleFavorites,
            trailerService = trailerService,
            extrasService = extrasService,
            userPreferencesService = mockk(relaxed = true),
            backdropService = mockk(relaxed = true),
            mediaManagementService = mediaManagementService,
            itemId = movieId,
        )

    /** Every state the page would see. */
    private fun TestScope.recordStates(viewModel: MovieViewModel): List<MovieState> {
        val states = mutableListOf<MovieState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.toList(states) }
        return states
    }

    private fun List<MovieState>.afterSuccess(): List<MovieState> = drop(indexOfFirst { it.movie != null } + 1)

    @Test
    fun `everything under the film arrives in one update`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            val states = recordStates(viewModel)
            advanceUntilIdle()

            val first = states.first { it.movie != null }
            assertTrue(first.people.isEmpty() && first.extras.isEmpty() && first.similar.isEmpty())
            assertEquals(listOf(remoteTrailer), first.trailers)
            // The trailer button is held while the film's own trailers load.
            assertTrue(first.trailersPending)

            val after = states.afterSuccess()
            assertEquals(1, after.size)
            with(after.single()) {
                assertEquals(listOf(person), people)
                assertEquals(listOf(extra), extras)
                assertEquals(listOf(similarDto.id), similar.map { it.id })
                assertEquals(listOf(localTrailer, remoteTrailer), trailers)
                assertFalse(trailersPending)
            }
        }

    @Test
    fun `a slow shelf arrives in a second update`() =
        runTest(testDispatcher) {
            stubSimilar(900)
            val viewModel = createViewModel()
            val states = recordStates(viewModel)
            advanceUntilIdle()

            val after = states.afterSuccess()
            assertEquals(2, after.size)
            assertEquals(listOf(person), after[0].people)
            assertEquals(listOf(extra), after[0].extras)
            assertEquals(listOf(localTrailer, remoteTrailer), after[0].trailers)
            assertTrue(after[0].similar.isEmpty())
            assertEquals(listOf(similarDto.id), after[1].similar.map { it.id })
            assertEquals(listOf(person), after[1].people)
        }

    @Test
    fun `resuming before the film is shown fetches nothing`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            // The page resumes as it opens, and again before the film has arrived.
            viewModel.onResume()
            advanceTimeBy(100)
            runCurrent()
            viewModel.onResume()
            advanceUntilIdle()

            coVerify(exactly = 1) { userLibraryApi.getItem(movieId) }
            coVerify(exactly = 1) { itemPlaybackRepository.getSelectedTracks(any(), any(), any()) }
        }

    @Test
    fun `resuming after the film is shown refetches only the film and its tracks`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onResume()
            advanceUntilIdle()

            viewModel.onResume()
            advanceUntilIdle()

            coVerify(exactly = 2) { userLibraryApi.getItem(movieId) }
            coVerify(exactly = 2) { itemPlaybackRepository.getSelectedTracks(any(), any(), any()) }
            coVerify(exactly = 1) { peopleFavorites.getPeopleFor(any()) }
            coVerify(exactly = 1) { extrasService.getExtras(any()) }
            coVerify(exactly = 1) { libraryApi.getSimilarItems(any<GetSimilarItemsRequest>()) }
            coVerify(exactly = 1) { trailerService.getLocalTrailers(any()) }
            verify(exactly = 1) { trailerService.getRemoteTrailers(any()) }
        }

    @Test
    fun `a refresh never makes the trailer list shorter`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onResume()
            advanceUntilIdle()
            val before = viewModel.state.value.trailers
            assertEquals(listOf(localTrailer, remoteTrailer), before)

            coEvery { trailerService.getLocalTrailers(any()) } returns emptyList()
            every { trailerService.getRemoteTrailers(any()) } returns emptyList()
            viewModel.onResume()
            advanceUntilIdle()

            assertEquals(before, viewModel.state.value.trailers)
            assertEquals(before, viewModel.awaitTrailers())
            // Merging in an empty set of local trailers keeps the ones found before.
            assertEquals(before, mergeTrailers(before, emptyList(), listOf(remoteTrailer)))
        }

    @Test
    fun `the trailer button pressed early waits for the film's own trailers`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            // The film is shown at 200 ms; the shelves (and its trailers) wait for the page to settle.
            advanceTimeBy(250)
            runCurrent()
            assertTrue(viewModel.state.value.trailersPending)

            val pressed = async { viewModel.awaitTrailers() }
            advanceTimeBy(160)
            runCurrent()

            assertTrue(pressed.isCompleted)
            assertEquals(listOf(localTrailer, remoteTrailer), pressed.await())
            advanceUntilIdle()
            coVerify(exactly = 1) { trailerService.getLocalTrailers(any()) }
        }
}
