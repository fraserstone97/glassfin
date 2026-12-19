package com.github.damontecres.wholphin.ui.main

import android.content.Context
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.HomeRowConfig
import com.github.damontecres.wholphin.data.model.ServerUserConfig
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.DatePlayedService
import com.github.damontecres.wholphin.services.HomeChanges
import com.github.damontecres.wholphin.services.HomeDataService
import com.github.damontecres.wholphin.services.HomePageResolvedSettings
import com.github.damontecres.wholphin.services.HomePageSettingsSource
import com.github.damontecres.wholphin.services.HomeRowConfigDisplay
import com.github.damontecres.wholphin.services.HomeSettingsService
import com.github.damontecres.wholphin.services.NavDrawerService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.test.userDto
import com.github.damontecres.wholphin.ui.util.StringStringProvider
import com.github.damontecres.wholphin.util.HomeRowLoadingState
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelFreshnessTest {
    private val testDispatcher = StandardTestDispatcher()

    private val userId = UUID.randomUUID()
    private val libraryId = UUID.randomUUID()
    private val continueWatching = HomeRowConfig.ContinueWatching()
    private val nextUp = HomeRowConfig.NextUp()
    private val recentlyAdded = HomeRowConfig.RecentlyAdded(libraryId)
    private val genres = HomeRowConfig.Genres(libraryId)
    private val favorites = HomeRowConfig.Favorite(BaseItemKind.MOVIE)
    private val settings =
        HomePageResolvedSettings(
            userId,
            HomePageSettingsSource.LOCAL,
            listOf(continueWatching, nextUp, recentlyAdded, genres, favorites).mapIndexed { i, config ->
                HomeRowConfigDisplay(i, StringStringProvider("Row $i"), config)
            },
        )

    private val userDtoFlow = MutableStateFlow<ServerUserConfig?>(ServerUserConfig(userDto(userId)))
    private val settingsFlow = MutableStateFlow(settings)
    private val changes = MutableStateFlow(HomeChanges())

    /** How many times each row was fetched. */
    private val fetches = mutableMapOf<HomeRowConfig, Int>()

    /** How long each row takes to fetch (10 ms unless set). */
    private val fetchDelay = mutableMapOf<HomeRowConfig, Long>()

    private val serverRepository =
        mockk<ServerRepository>(relaxed = true) {
            every { currentUserDtoFlow } returns userDtoFlow
            every { currentUserDto } answers { userDtoFlow.value }
        }
    private val homeSettingsService =
        mockk<HomeSettingsService> {
            every { currentSettings } returns settingsFlow
        }
    private val datePlayedService =
        mockk<DatePlayedService>(relaxed = true) {
            every { homeChanges } returns changes
        }
    private val homeDataService = mockk<HomeDataService>(relaxed = true)
    private val navDrawerService =
        mockk<NavDrawerService> {
            coEvery { getAllUserLibraries(any(), any()) } returns emptyList()
        }
    private val userPreferencesService =
        mockk<UserPreferencesService> {
            coEvery { getCurrent() } returns UserPreferences(AppPreferences.getDefaultInstance(), null)
        }

    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        coEvery {
            homeDataService.fetchDataForRow(any(), any(), any(), any(), any(), any(), any(), any())
        } coAnswers {
            val row = firstArg<HomeRowConfig>()
            val count = (fetches[row] ?: 0) + 1
            fetches[row] = count
            delay(fetchDelay[row] ?: 10L)
            HomeRowLoadingState.Success(
                title = StringStringProvider("$row #$count"),
                items = listOf(null),
                rowType = row,
            )
        }
    }

    @After
    fun tearDown() {
        WholphinDispatchers.reset()
    }

    private fun TestScope.create(): HomeViewModel {
        val viewModel =
            HomeViewModel(
                context = mockk<Context>(relaxed = true),
                navigationManager = mockk(relaxed = true),
                serverRepository = serverRepository,
                serverReportService = mockk(relaxed = true),
                navDrawerService = navDrawerService,
                homeSettingsService = homeSettingsService,
                homeDataService = homeDataService,
                favoriteWatchManager = mockk(relaxed = true),
                datePlayedService = datePlayedService,
                backdropService = mockk(relaxed = true),
                userPreferencesService = userPreferencesService,
                mediaManagementService = mockk(relaxed = true),
                latestNextUpService = mockk(relaxed = true),
            )
        viewModel.now = { testScheduler.currentTime }
        return viewModel
    }

    private fun assertFetches(
        expected: Int,
        vararg rows: HomeRowConfig,
    ) {
        rows.forEach { assertEquals("fetches of $it", expected, fetches[it] ?: 0) }
    }

    @Test
    fun `Showing Home twice within ten minutes while nothing changed loads once`() =
        runTest(testDispatcher) {
            val viewModel = create()
            advanceUntilIdle()
            assertEquals(LoadingState.Success, viewModel.state.value.loadingState)
            assertFetches(1, continueWatching, nextUp, recentlyAdded, genres, favorites)

            viewModel.init()
            advanceUntilIdle()
            advanceTimeBy(5.minutes)
            viewModel.init()
            advanceUntilIdle()

            assertFetches(1, continueWatching, nextUp, recentlyAdded, genres, favorites)
        }

    @Test
    fun `After something is watched, Home waits 350 ms then refreshes three rows in one update`() =
        runTest(testDispatcher) {
            val viewModel = create()
            advanceUntilIdle()
            val before = viewModel.state.value
            val emissions = mutableListOf<HomeState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                viewModel.state.collect { emissions.add(it) }
            }
            emissions.clear()

            changes.value = HomeChanges(watched = 1)
            viewModel.init()
            runCurrent()
            advanceTimeBy(349)
            runCurrent()
            assertFetches(1, continueWatching, nextUp, recentlyAdded)

            advanceTimeBy(2)
            runCurrent()
            assertFetches(2, continueWatching, nextUp, recentlyAdded)
            advanceUntilIdle()

            assertFetches(2, continueWatching, nextUp, recentlyAdded)
            assertFetches(1, genres, favorites)
            assertEquals(1, emissions.size)
            val after = emissions.single()
            (0..2).forEach { assertNotEquals(before.homeRows[it], after.homeRows[it]) }
            assertSame(before.homeRows[3], after.homeRows[3])
            assertSame(before.homeRows[4], after.homeRows[4])

            // The next visit checks once more, in case playback's last report arrived late
            viewModel.init()
            advanceUntilIdle()
            assertFetches(3, continueWatching, nextUp, recentlyAdded)
            assertFetches(1, genres, favorites)

            // Now up to date again
            viewModel.init()
            advanceUntilIdle()
            assertFetches(3, continueWatching, nextUp, recentlyAdded)
        }

    @Test
    fun `A favourite change alone doesn't bring a second check`() =
        runTest(testDispatcher) {
            val viewModel = create()
            advanceUntilIdle()

            changes.value = HomeChanges(favorites = 1)
            viewModel.init()
            advanceUntilIdle()
            assertFetches(2, continueWatching, nextUp, recentlyAdded, favorites)

            viewModel.init()
            advanceUntilIdle()
            assertFetches(2, continueWatching, nextUp, recentlyAdded, favorites)
        }

    @Test
    fun `The live TV row on now is refreshed with the rows that change`() =
        runTest(testDispatcher) {
            val live = HomeRowConfig.TvPrograms()
            settingsFlow.value =
                settings.copy(rows = settings.rows + HomeRowConfigDisplay(5, StringStringProvider("Row 5"), live))
            val viewModel = create()
            advanceUntilIdle()

            advanceTimeBy(11.minutes)
            viewModel.init()
            advanceUntilIdle()

            assertFetches(2, continueWatching, nextUp, recentlyAdded, live)
            assertFetches(1, genres, favorites)
        }

    @Test
    fun `After a favourite changes, the favourites row is refreshed too`() =
        runTest(testDispatcher) {
            val viewModel = create()
            advanceUntilIdle()

            changes.value = HomeChanges(favorites = 1)
            viewModel.init()
            advanceUntilIdle()

            assertFetches(2, continueWatching, nextUp, recentlyAdded, favorites)
            assertFetches(1, genres)
        }

    @Test
    fun `A settings change reloads every row`() =
        runTest(testDispatcher) {
            val viewModel = create()
            advanceUntilIdle()

            val studios = HomeRowConfig.Studios(libraryId)
            val newSettings = settings.copy(rows = settings.rows + HomeRowConfigDisplay(5, StringStringProvider("Row 5"), studios))
            settingsFlow.value = newSettings
            advanceUntilIdle()

            assertFetches(2, continueWatching, nextUp, recentlyAdded, genres, favorites)
            assertFetches(1, studios)
            assertEquals(newSettings, viewModel.state.value.settings)
            assertEquals(6, viewModel.state.value.homeRows.size)
        }

    @Test
    fun `Rows half an hour old are all reloaded`() =
        runTest(testDispatcher) {
            val viewModel = create()
            advanceUntilIdle()

            advanceTimeBy(31.minutes)
            viewModel.init()
            advanceUntilIdle()

            assertFetches(2, continueWatching, nextUp, recentlyAdded, genres, favorites)
        }

    @Test
    fun `Rows over ten minutes old refresh only the rows that change`() =
        runTest(testDispatcher) {
            val viewModel = create()
            advanceUntilIdle()

            advanceTimeBy(11.minutes)
            viewModel.init()
            advanceUntilIdle()

            assertFetches(2, continueWatching, nextUp, recentlyAdded)
            assertFetches(1, genres, favorites)
        }

    @Test
    fun `Home shows once the top two rows are in and the rest fill in`() =
        runTest(testDispatcher) {
            fetchDelay[recentlyAdded] = 1000L
            val viewModel = create()
            runCurrent()
            advanceTimeBy(11)
            runCurrent()

            with(viewModel.state.value) {
                assertEquals(LoadingState.Success, loadingState)
                assertEquals(LoadingState.Loading, refreshState)
                assertTrue(homeRows[0] is HomeRowLoadingState.Success)
                assertTrue(homeRows[1] is HomeRowLoadingState.Success)
                assertTrue(homeRows[2] is HomeRowLoadingState.Pending)
            }

            advanceUntilIdle()
            with(viewModel.state.value) {
                assertEquals(LoadingState.Success, refreshState)
                assertTrue(homeRows.all { it is HomeRowLoadingState.Success })
            }
        }

    @Test
    fun `Home waits for the next row when a top row comes back empty`() {
        val empty = HomeRowLoadingState.Success(StringStringProvider("Empty"), emptyList())
        val full = HomeRowLoadingState.Success(StringStringProvider("Full"), listOf(null))
        val pending = HomeRowLoadingState.Pending(StringStringProvider("Pending"))

        assertTrue(topRowsReady(listOf(full, full, pending), booleanArrayOf(true, true, false)))
        assertFalse(topRowsReady(listOf(empty, full, pending), booleanArrayOf(true, true, false)))
        assertTrue(topRowsReady(listOf(empty, full, full), booleanArrayOf(true, true, true)))
        assertFalse(topRowsReady(listOf(full, pending, full), booleanArrayOf(true, false, true)))
        // A single row, or every row finished, is always ready
        assertTrue(topRowsReady(listOf(empty), booleanArrayOf(true)))
    }
}
