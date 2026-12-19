package com.github.damontecres.wholphin.ui.search

import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.services.NavDrawerItemState
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.SeerrService
import com.github.damontecres.wholphin.ui.main.settings.Library
import com.github.damontecres.wholphin.ui.successQueryResult
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.Response
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.personsApi
import org.jellyfin.sdk.api.operations.ItemsApi
import org.jellyfin.sdk.api.operations.PersonsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemDtoQueryResult
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Collections
import java.util.UUID

/**
 * Search as you type: a slow reply for older words must never replace the results for newer ones.
 * The fake server answers "a" in 500 ms and "ab" in 100 ms, so "a" comes back last.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelStaleTest {
    private val testDispatcher = StandardTestDispatcher()

    private val mockApi = mockk<ApiClient>(relaxed = true)
    private val itemsApi = mockk<ItemsApi>()
    private val personsApi = mockk<PersonsApi>()
    private val serverRepository = mockk<ServerRepository>(relaxed = true)
    private val navDrawerService = mockk<NavDrawerService>(relaxed = true)
    private val seerrService = mockk<SeerrService>(relaxed = true)

    /** Requests the fake server has been asked, as "term/kind". */
    private val started: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val cancelled: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private var inFlight = 0
    private var mostInFlight = 0

    /** When set, replies for these words still arrive after their search was cancelled. */
    private var ignoresCancel = emptySet<String>()

    private val expectedTypes = listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES, BaseItemKind.EPISODE, BaseItemKind.PERSON)

    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        every { mockApi.itemsApi } returns itemsApi
        every { mockApi.personsApi } returns personsApi
        every { serverRepository.currentUser } returns null
        every { serverRepository.currentUserDto } returns null
        every { seerrService.active } returns flowOf(false)
        every { navDrawerService.state } returns
            MutableStateFlow(
                NavDrawerItemState(
                    allLibraries =
                        listOf(
                            Library(UUID.randomUUID(), "Films", BaseItemKind.COLLECTION_FOLDER, CollectionType.MOVIES, false),
                            Library(UUID.randomUUID(), "Shows", BaseItemKind.COLLECTION_FOLDER, CollectionType.TVSHOWS, false),
                        ),
                ),
            )
        coEvery { itemsApi.getItems(any<GetItemsRequest>()) } coAnswers {
            val request = firstArg<GetItemsRequest>()
            reply(request.searchTerm!!, request.includeItemTypes!!.single())
        }
        coEvery { personsApi.getPersons(searchTerm = any(), fields = any(), limit = any()) } coAnswers {
            reply(secondArg<String>(), BaseItemKind.PERSON)
        }
    }

    @After
    fun tearDown() {
        WholphinDispatchers.reset()
    }

    private suspend fun reply(
        term: String,
        kind: BaseItemKind,
    ): Response<BaseItemDtoQueryResult> {
        val key = "$term/$kind"
        started += key
        inFlight++
        mostInFlight = maxOf(mostInFlight, inFlight)
        val wait = if (term == "a") 500L else 100L
        try {
            if (term in ignoresCancel) withContext(NonCancellable) { delay(wait) } else delay(wait)
        } catch (ex: CancellationException) {
            cancelled += key
            throw ex
        } finally {
            inFlight--
        }
        return successQueryResult(listOf(BaseItemDto(id = UUID.randomUUID(), name = "$term $kind", type = kind)))
    }

    private fun createViewModel() =
        SearchViewModel(
            context = mockk(relaxed = true),
            api = mockApi,
            navigationManager = mockk(relaxed = true),
            appPreferences = mockk(relaxed = true),
            seerrService = seerrService,
            voiceInputManager = mockk(relaxed = true),
            userPreferencesService = mockk(relaxed = true),
            serverRepository = serverRepository,
            favoriteWatchManager = mockk(relaxed = true),
            mediaManagementService = mockk(relaxed = true),
            serverReportService = mockk(relaxed = true),
            liveTvService = mockk(relaxed = true),
            keyValueService = mockk(relaxed = true),
            navDrawerService = navDrawerService,
        )

    /** The names shown for each kind, from the map the page reads. */
    private fun SearchViewModel.shownNames(): Map<BaseItemKind, List<String>> =
        state.value.results.mapValues { (_, result) ->
            (result as? SearchResult.Success)?.items?.mapNotNull { it?.name }.orEmpty()
        }

    @Test
    fun `typing on ends with only the newest words' results`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()
            assertEquals(expectedTypes, viewModel.state.value.includedSearchableTypes)

            viewModel.search("a")
            advanceTimeBy(50)
            runCurrent()
            viewModel.search("ab")
            advanceUntilIdle()

            val shown = viewModel.shownNames()
            assertEquals(expectedTypes.toSet(), shown.keys)
            shown.forEach { (kind, names) -> assertEquals(listOf("ab $kind"), names) }
        }

    @Test
    fun `the older search's requests are cancelled`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.search("a")
            advanceTimeBy(50)
            runCurrent()
            viewModel.search("ab")
            advanceUntilIdle()

            assertEquals(expectedTypes.map { "a/$it" }.toSet(), cancelled.toSet())
            assertTrue(started.containsAll(expectedTypes.map { "ab/$it" }))
        }

    @Test
    fun `a late reply that ignores cancelling lands where nobody looks`() =
        runTest(testDispatcher) {
            ignoresCancel = setOf("a")
            val viewModel = createViewModel()
            advanceUntilIdle()

            viewModel.search("a")
            advanceTimeBy(50)
            runCurrent()
            viewModel.search("ab")
            // "ab" is back at 150 ms; "a" still arrives at 500 ms.
            advanceTimeBy(200)
            runCurrent()
            viewModel.shownNames().forEach { (kind, names) -> assertEquals(listOf("ab $kind"), names) }
            advanceUntilIdle()

            assertTrue(cancelled.isEmpty())
            viewModel.shownNames().forEach { (kind, names) -> assertEquals(listOf("ab $kind"), names) }
        }

    @Test
    fun `each kind is asked for at the same time`() =
        runTest(testDispatcher) {
            val viewModel = createViewModel()
            advanceUntilIdle()

            val start = currentTime
            viewModel.search("abc")
            advanceUntilIdle()

            // Four kinds at 100 ms each, side by side: 100 ms in all, not 400.
            assertEquals(100L, currentTime - start)
            assertEquals(expectedTypes.size, mostInFlight)
            viewModel.shownNames().forEach { (kind, names) -> assertEquals(listOf("abc $kind"), names) }
        }
}
