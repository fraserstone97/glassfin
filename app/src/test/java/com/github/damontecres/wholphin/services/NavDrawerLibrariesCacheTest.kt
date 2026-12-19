package com.github.damontecres.wholphin.services

import android.content.Context
import com.github.damontecres.wholphin.data.ServerPreferencesDao
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.ServerUserConfig
import com.github.damontecres.wholphin.test.user
import com.github.damontecres.wholphin.test.userDto
import com.github.damontecres.wholphin.ui.successQueryResult
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.liveTvApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.api.operations.LiveTvApi
import org.jellyfin.sdk.api.operations.UserViewsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.CollectionType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class NavDrawerLibrariesCacheTest {
    private val testDispatcher = StandardTestDispatcher()

    private val serverId = UUID.randomUUID()
    private val userA = UUID.randomUUID()
    private val userB = UUID.randomUUID()
    private val films = library("Films", CollectionType.MOVIES)
    private val shows = library("Shows", CollectionType.TVSHOWS)
    // Not a library type the app lists, so it only shows as a recording folder
    private val recordings = library("Recordings", CollectionType.TRAILERS)

    private val mockApi = mockk<ApiClient>(relaxed = true)
    private val mockUserViewsApi = mockk<UserViewsApi>()
    private val mockLiveTvApi = mockk<LiveTvApi>()
    private val serverRepository = mockk<ServerRepository>()
    private val currentUser = MutableStateFlow<JellyfinUser?>(user(serverId, userA))
    private val currentUserDto = MutableStateFlow<ServerUserConfig?>(config(userA))

    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        every { mockApi.userViewsApi } returns mockUserViewsApi
        every { mockApi.liveTvApi } returns mockLiveTvApi
        every { serverRepository.currentUserFlow } returns currentUser
        every { serverRepository.currentUserDtoFlow } returns currentUserDto
        coEvery { mockUserViewsApi.getUserViews(any(), any(), any(), any()) } coAnswers {
            delay(100)
            successQueryResult(listOf(films, shows, recordings))
        }
        coEvery { mockLiveTvApi.getRecordingFolders(any()) } coAnswers {
            delay(100)
            successQueryResult(listOf(recordings))
        }
    }

    @After
    fun tearDown() {
        serviceScope.cancel()
        WholphinDispatchers.reset()
    }

    // The service's own scope; not the test's background scope, so advanceUntilIdle waits for the
    // sidebar's updates too.
    private val serviceScope = CoroutineScope(testDispatcher + SupervisorJob())

    private fun TestScope.create(scope: CoroutineScope = serviceScope): NavDrawerService {
        val service =
            NavDrawerService(
                context = mockk<Context>(relaxed = true),
                coroutineScope = scope,
                api = mockApi,
                serverRepository = serverRepository,
                serverPreferencesDao =
                    mockk<ServerPreferencesDao> {
                        every { getNavDrawerPinnedItems(any<JellyfinUser>()) } returns emptyList()
                    },
                seerrServerRepository = mockk<SeerrServerRepository> { every { active } returns flowOf(false) },
                musicService = mockk<MusicService> { every { state } returns MutableStateFlow(MusicServiceState.EMPTY) },
            )
        service.now = { testScheduler.currentTime }
        return service
    }

    @Test
    fun `Two consumers share one request`() =
        runTest(testDispatcher) {
            val service = create()
            // Home and the hero ask at the same moment as the sidebar's own update
            val home = async { service.getAllUserLibraries(userA, false) }
            val hero = async { service.getAllUserLibraries(userA, false) }
            advanceUntilIdle()

            assertEquals(listOf("Films", "Shows"), home.await().map { it.name })
            assertEquals(home.await(), hero.await())
            assertEquals(home.await(), service.state.value.allLibraries)
            coVerify(exactly = 1) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }

            // Asked again later: still from the cache
            service.getAllUserLibraries(userA, false)
            coVerify(exactly = 1) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }
        }

    @Test
    fun `A user switch clears the libraries`() =
        runTest(testDispatcher) {
            val service = create()
            service.getAllUserLibraries(userA, false)
            advanceUntilIdle()
            coVerify(exactly = 1) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }

            // Signed out, then back in as the same user: fetched again
            currentUser.value = null
            currentUserDto.value = null
            advanceUntilIdle()
            currentUser.value = user(serverId, userA)
            currentUserDto.value = config(userA)
            advanceUntilIdle()
            service.getAllUserLibraries(userA, false)
            coVerify(exactly = 2) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }

            // Another user, then back
            currentUser.value = user(serverId, userB)
            currentUserDto.value = config(userB)
            advanceUntilIdle()
            coVerify(exactly = 1) { mockUserViewsApi.getUserViews(userB, any(), any(), any()) }
            currentUser.value = user(serverId, userA)
            currentUserDto.value = config(userA)
            advanceUntilIdle()
            coVerify(exactly = 3) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }
        }

    @Test
    fun `A change to the user's server settings fetches the libraries again`() =
        runTest(testDispatcher) {
            val service = create()
            advanceUntilIdle()
            coVerify(exactly = 1) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }

            currentUserDto.value = config(userA).copy(name = "Renamed")
            advanceUntilIdle()
            coVerify(exactly = 2) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }
        }

    @Test
    fun `Libraries are fetched again after half an hour`() =
        runTest(testDispatcher) {
            val service = create()
            advanceUntilIdle()
            service.getAllUserLibraries(userA, false)
            coVerify(exactly = 1) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }

            advanceTimeBy(31.minutes)
            service.getAllUserLibraries(userA, false)
            coVerify(exactly = 2) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }
        }

    @Test
    fun `Views and recording folders are asked for together`() =
        runTest(testDispatcher) {
            val service = create()
            val start = testScheduler.currentTime
            val libraries = service.getAllUserLibraries(userA, true)

            assertEquals(100L, testScheduler.currentTime - start)
            assertEquals(listOf("Films", "Shows", "Recordings"), libraries.map { it.name })
            assertTrue(libraries.single { it.name == "Recordings" }.isRecordingFolder)
        }

    @Test
    fun `A fetch still out when the cache is cleared isn't kept`() =
        runTest(testDispatcher) {
            // No one signed in, so the sidebar doesn't fetch anything itself
            currentUser.value = null
            currentUserDto.value = null
            val service = create()
            val first = async { service.getAllUserLibraries(userA, false) }
            advanceTimeBy(50)
            service.invalidateLibraries()
            advanceUntilIdle()
            first.await()
            service.getAllUserLibraries(userA, false)
            coVerify(exactly = 2) { mockUserViewsApi.getUserViews(userA, any(), any(), any()) }
        }

    private fun library(
        name: String,
        collectionType: CollectionType?,
    ) = BaseItemDto(
        id = UUID.randomUUID(),
        name = name,
        type = BaseItemKind.COLLECTION_FOLDER,
        collectionType = collectionType,
    )

    private fun config(userId: UUID) = ServerUserConfig(userDto(userId))
}
