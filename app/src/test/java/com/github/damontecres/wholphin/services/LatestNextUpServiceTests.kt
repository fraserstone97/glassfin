@file:UseSerializers(
    UUIDSerializer::class,
    DateTimeSerializer::class,
)

package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.successQueryResult
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.Response
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.tvShowsApi
import org.jellyfin.sdk.api.operations.ItemsApi
import org.jellyfin.sdk.api.operations.TvShowsApi
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemDtoQueryResult
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.DisplayPreferencesDto
import org.jellyfin.sdk.model.api.ItemSortBy
import org.jellyfin.sdk.model.api.ScrollDirection
import org.jellyfin.sdk.model.api.SortOrder
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.jellyfin.sdk.model.api.request.GetEpisodesRequest
import org.jellyfin.sdk.model.api.request.GetItemsRequest
import org.jellyfin.sdk.model.api.request.GetNextUpRequest
import org.jellyfin.sdk.model.api.request.GetResumeItemsRequest
import org.jellyfin.sdk.model.serializer.DateTimeSerializer
import org.jellyfin.sdk.model.serializer.UUIDSerializer
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

class LatestNextUpServiceTests {
    private val testDispatcher = StandardTestDispatcher()

    private val userId = UUID.randomUUID()
    private val seriesId1 = UUID.randomUUID()
    private val seriesId2 = UUID.randomUUID()
    private val seriesId3 = UUID.randomUUID()

    private val mockApi = mockk<ApiClient>(relaxed = true)
    private val mockTvShowsApi = mockk<TvShowsApi>()
    private val mockItemsApi = mockk<ItemsApi>()
    private val mockDatePlayedService = mockk<DatePlayedService>()
    private val mockDisplayPreferencesService = mockk<DisplayPreferencesService>()
    private val mockFavoriteWatchManager = mockk<FavoriteWatchManager>(relaxed = true)

    private val latestNextUpService =
        LatestNextUpService(mockApi, mockDatePlayedService, mockDisplayPreferencesService, mockFavoriteWatchManager)

    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        every { mockApi.tvShowsApi } returns mockTvShowsApi
        every { mockApi.itemsApi } returns mockItemsApi
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun tearDown() {
        WholphinDispatchers.reset()
    }

    @Test
    fun `Test nothing is filtered out`() =
        runTest {
            coEvery { mockTvShowsApi.getNextUp(any() as GetNextUpRequest) } returns mockResponse
            coEvery { mockDisplayPreferencesService.getDisplayPreferences(any(), any(), any()) } returns
                buildRemoved()
            val result = latestNextUpService.getNextUp(userId, 20, false, false, 0)
            Assert.assertEquals(3, result.size)
            val seriesIds = result.map { it.data.seriesId }
            Assert.assertTrue(seriesIds.containsAll(listOf(seriesId1, seriesId2, seriesId3)))
        }

    @Test
    fun `Test seriesId1 is filtered out`() =
        runTest {
            coEvery { mockTvShowsApi.getNextUp(any() as GetNextUpRequest) } returns mockResponse
            coEvery { mockDisplayPreferencesService.getDisplayPreferences(any()) } returns
                buildRemoved(seriesId1 to LocalDateTime.now().minusDays(1))
            val result = latestNextUpService.getNextUp(userId, 20, false, false, 0)
            Assert.assertEquals(2, result.size)
            val seriesIds = result.map { it.data.seriesId }
            Assert.assertTrue(seriesId1 !in seriesIds)
            Assert.assertTrue(seriesIds.containsAll(listOf(seriesId2, seriesId3)))
        }

    @Test
    fun `Test seriesId2 is filtered out`() =
        runTest {
            coEvery { mockTvShowsApi.getNextUp(any() as GetNextUpRequest) } returns mockResponse
            coEvery { mockDisplayPreferencesService.getDisplayPreferences(any()) } returns
                buildRemoved(seriesId2 to LocalDateTime.now().minusDays(1))
            val result = latestNextUpService.getNextUp(userId, 20, false, false, 0)
            Assert.assertEquals(2, result.size)
            val seriesIds = result.map { it.data.seriesId }
            Assert.assertTrue(seriesId2 !in seriesIds)
            Assert.assertTrue(seriesIds.containsAll(listOf(seriesId1, seriesId3)))
        }

    @Test
    fun `Test seriesId1 and seriesId2 are filtered out`() =
        runTest {
            coEvery { mockTvShowsApi.getNextUp(any() as GetNextUpRequest) } returns mockResponse
            coEvery { mockDisplayPreferencesService.getDisplayPreferences(any()) } returns
                buildRemoved(
                    seriesId1 to LocalDateTime.now().minusDays(1),
                    seriesId2 to LocalDateTime.now().minusDays(1),
                )
            val result = latestNextUpService.getNextUp(userId, 20, false, false, 0)
            Assert.assertEquals(1, result.size)
            val seriesIds = result.map { it.data.seriesId }
            Assert.assertTrue(seriesId1 !in seriesIds)
            Assert.assertTrue(seriesId2 !in seriesIds)
            Assert.assertTrue(seriesIds.containsAll(listOf(seriesId3)))
        }

    @Test
    fun `Combined row fetches resume, next up, removed series and last played at once`() =
        runTest(testDispatcher) {
            val now = LocalDateTime.now()
            val resumeItem = episode(seriesId3, lastPlayed = now.minusHours(1))
            val nextUp1 = episode(seriesId1)
            val nextUp2 = episode(seriesId2)
            coEvery { mockItemsApi.getResumeItems(any<GetResumeItemsRequest>()) } coAnswers {
                delay(100)
                successQueryResult(listOf(resumeItem))
            }
            coEvery { mockTvShowsApi.getNextUp(any<GetNextUpRequest>()) } coAnswers {
                delay(100)
                successQueryResult(listOf(nextUp1, nextUp2))
            }
            coEvery { mockDisplayPreferencesService.getDisplayPreferences(any(), any(), any()) } coAnswers {
                delay(100)
                buildRemoved()
            }
            coEvery { mockItemsApi.getItems(any<GetItemsRequest>()) } coAnswers {
                delay(100)
                successQueryResult(
                    listOf(
                        episode(seriesId2, lastPlayed = now.minusMinutes(30)),
                        episode(seriesId1, lastPlayed = now.minusDays(2)),
                        episode(seriesId1, lastPlayed = now.minusDays(3)),
                    ),
                )
            }
            val service =
                LatestNextUpService(
                    mockApi,
                    DatePlayedService(mockApi, backgroundScope),
                    mockDisplayPreferencesService,
                    mockFavoriteWatchManager,
                )

            val start = testScheduler.currentTime
            val result = service.getCombined(userId, 20, enableRewatching = false, maxDays = 0)

            // Four requests of 100 ms each, all at the same time
            Assert.assertEquals(100L, testScheduler.currentTime - start)
            Assert.assertEquals(listOf(nextUp2.id, resumeItem.id, nextUp1.id), result.map { it.id })
            coVerify(exactly = 1) { mockItemsApi.getItems(any<GetItemsRequest>()) }
            coVerify(exactly = 0) { mockTvShowsApi.getEpisodes(any<GetEpisodesRequest>()) }
        }

    @Test
    fun `Last played uses one request for every series and keeps the premiere date rule`() =
        runTest(testDispatcher) {
            val now = LocalDateTime.now()
            // Series 1 was last watched days ago, but its next episode premiered an hour ago
            val nextUp1 = episode(seriesId1, premiere = now.minusHours(1))
            val nextUp2 = episode(seriesId2)
            // Series 3 isn't among the recently played episodes, so it's looked up on its own
            val nextUp3 = episode(seriesId3)
            val request = slot<GetItemsRequest>()
            coEvery { mockItemsApi.getItems(capture(request)) } returns
                successQueryResult(
                    listOf(
                        episode(seriesId2, lastPlayed = now.minusHours(3)),
                        episode(seriesId1, lastPlayed = now.minusDays(5)),
                    ),
                )
            coEvery { mockTvShowsApi.getEpisodes(any<GetEpisodesRequest>()) } returns
                successQueryResult(listOf(episode(seriesId3, lastPlayed = now.minusDays(10))))
            val datePlayedService = DatePlayedService(mockApi, backgroundScope)
            val service =
                LatestNextUpService(mockApi, datePlayedService, mockDisplayPreferencesService, mockFavoriteWatchManager)

            val seriesLastPlayed = datePlayedService.getSeriesLastPlayed(userId)
            val result = service.buildCombined(emptyList(), listOf(nextUp3, nextUp2, nextUp1).map { BaseItem(it, true) }, seriesLastPlayed)

            Assert.assertEquals(listOf(nextUp1.id, nextUp2.id, nextUp3.id), result.map { it.id })
            coVerify(exactly = 1) { mockItemsApi.getItems(any<GetItemsRequest>()) }
            coVerify(exactly = 1) { mockTvShowsApi.getEpisodes(any<GetEpisodesRequest>()) }
            with(request.captured) {
                Assert.assertEquals(userId, this.userId)
                Assert.assertEquals(true, recursive)
                Assert.assertEquals(listOf(BaseItemKind.EPISODE), includeItemTypes)
                Assert.assertEquals(true, isPlayed)
                Assert.assertEquals(listOf(ItemSortBy.DATE_PLAYED), sortBy)
                Assert.assertEquals(listOf(SortOrder.DESCENDING), sortOrder)
                Assert.assertEquals(DatePlayedService.RECENT_EPISODES, limit)
                Assert.assertEquals(false, enableImages)
                Assert.assertEquals(true, enableUserData)
                Assert.assertEquals(false, enableTotalRecordCount)
            }
        }

    @Test
    fun `Last played falls back to one request per series when the batch fails`() =
        runTest(testDispatcher) {
            val now = LocalDateTime.now()
            val nextUp1 = episode(seriesId1)
            val nextUp2 = episode(seriesId2)
            coEvery { mockItemsApi.getItems(any<GetItemsRequest>()) } throws RuntimeException("offline")
            coEvery { mockTvShowsApi.getEpisodes(any<GetEpisodesRequest>()) } answers {
                val seriesId = firstArg<GetEpisodesRequest>().seriesId
                val played = if (seriesId == seriesId1) now.minusDays(1) else now.minusHours(1)
                successQueryResult(listOf(episode(seriesId, lastPlayed = played)))
            }
            val datePlayedService = DatePlayedService(mockApi, backgroundScope)
            val service =
                LatestNextUpService(mockApi, datePlayedService, mockDisplayPreferencesService, mockFavoriteWatchManager)

            val seriesLastPlayed = datePlayedService.getSeriesLastPlayed(userId)
            Assert.assertNull(seriesLastPlayed)
            val result = service.buildCombined(emptyList(), listOf(nextUp1, nextUp2).map { BaseItem(it, true) }, seriesLastPlayed)

            Assert.assertEquals(listOf(nextUp2.id, nextUp1.id), result.map { it.id })
            coVerify(exactly = 2) { mockTvShowsApi.getEpisodes(any<GetEpisodesRequest>()) }
        }

    private fun episode(
        seriesId: UUID,
        lastPlayed: LocalDateTime? = null,
        premiere: LocalDateTime? = null,
    ) = BaseItemDto(
        id = UUID.randomUUID(),
        type = BaseItemKind.EPISODE,
        seriesId = seriesId,
        premiereDate = premiere,
        userData = testUserItemDataDto.copy(lastPlayedDate = lastPlayed, played = lastPlayed != null),
    )

    fun buildRemoved(vararg values: Pair<UUID, LocalDateTime>): DisplayPreferencesDto =
        testDisplayPreferencesDto.copy(
            customPrefs =
                mutableMapOf<String, String?>().apply {
                    val str = Json.encodeToString(RemovedSeriesIds(values.toMap()))
                    put(LatestNextUpService.REMOVED_KEY, str)
                },
        )

    private val testUserItemDataDto =
        UserItemDataDto(
            playbackPositionTicks = 0L,
            playCount = 0,
            isFavorite = false,
            lastPlayedDate = null,
            played = false,
            key = "",
            itemId = UUID.randomUUID(),
        )

    private val mockResponse: Response<BaseItemDtoQueryResult> =
        Response<BaseItemDtoQueryResult>(
            content =
                BaseItemDtoQueryResult(
                    items =
                        listOf(
                            mockk<BaseItemDto>(relaxed = true) {
                                every { seriesId } returns seriesId1
                                every { userData } returns testUserItemDataDto.copy(lastPlayedDate = LocalDateTime.now().minusDays(7))
                            },
                            mockk<BaseItemDto>(relaxed = true) {
                                every { seriesId } returns seriesId2
                                every { userData } returns testUserItemDataDto.copy(lastPlayedDate = null)
                            },
                            mockk<BaseItemDto>(relaxed = true) {
                                every { seriesId } returns seriesId3
                                every { userData } returns testUserItemDataDto.copy(lastPlayedDate = LocalDateTime.now().plusDays(7))
                            },
                        ),
                    totalRecordCount = 3,
                    startIndex = 0,
                ),
            status = 200,
            headers = mapOf(),
        )
}

val testDisplayPreferencesDto =
    DisplayPreferencesDto(
        id = "default",
        viewType = null,
        sortBy = null,
        indexBy = null,
        rememberIndexing = false,
        primaryImageHeight = 0,
        primaryImageWidth = 0,
        customPrefs = mapOf(),
        scrollDirection = ScrollDirection.VERTICAL,
        showBackdrop = false,
        rememberSorting = false,
        sortOrder = SortOrder.ASCENDING,
        showSidebar = false,
        client = null,
    )
