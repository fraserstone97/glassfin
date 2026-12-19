package com.github.damontecres.wholphin.services

import android.content.Intent
import android.net.Uri
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.RestoredSession
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.test.assertIs
import com.github.damontecres.wholphin.test.currentUser
import com.github.damontecres.wholphin.test.movie
import com.github.damontecres.wholphin.test.server
import com.github.damontecres.wholphin.test.user
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.successResponse
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.operations.UserLibraryApi
import org.jellyfin.sdk.model.UUID
import org.jellyfin.sdk.model.api.UserItemDataDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Hand-offs from the TV's launcher (a title's page, playback, the mic's Search) when Glassfin is
 * already signed in, and playback that resumes where the viewer stopped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class IntentServiceHandoffTest {
    private val api: ApiClient = mockk()
    private val serverRepository: ServerRepository = mockk()
    private val userPreferencesService: UserPreferencesService = mockk()
    private val userLibraryApi: UserLibraryApi = mockk()

    private lateinit var intentService: IntentService

    private val serverId = UUID.randomUUID()
    private val userId = UUID.randomUUID()
    private val signedIn = currentUser(serverId, userId)
    private val itemId = UUID.randomUUID()

    // Part-watched: 12 min 34.5 s in (10,000 ticks to the millisecond).
    private val resumeMs = 754_500L
    private val partWatched =
        movie(itemId).copy(
            userData =
                UserItemDataDto(
                    playbackPositionTicks = resumeMs * 10_000L,
                    playCount = 0,
                    isFavorite = false,
                    played = false,
                    key = itemId.toString(),
                    itemId = itemId,
                ),
        )

    @Before
    fun setup() {
        intentService = IntentService(api, serverRepository, userPreferencesService)
        every { api.userLibraryApi } returns userLibraryApi
        coEvery { userLibraryApi.getItem(itemId) } returns successResponse(partWatched)
        every { userPreferencesService.flow } returns
            flowOf(
                UserPreferences(
                    AppPreferences.getDefaultInstance().update { signInAutomatically = true },
                    null,
                ),
            )
        coEvery { serverRepository.restoreLastSession() } returns RestoredSession.Success(signedIn)
    }

    private fun signedIn(user: CurrentUser?) {
        every { serverRepository.current } returns MutableStateFlow(user)
    }

    private fun playIntent(query: String = "") =
        Intent(IntentService.ACTION_PLAYBACK, Uri.parse("glassfin://play?itemId=$itemId$query"))

    @Test
    fun `already signed in, prepare keeps the session`() =
        runTest {
            signedIn(signedIn)

            assertNull(intentService.prepare(Intent(Intent.ACTION_VIEW)))

            coVerify(exactly = 0) { serverRepository.restoreLastSession() }
            coVerify(exactly = 0) { serverRepository.tryChangeUser(any(), any()) }
        }

    @Test
    fun `already signed in, a title hand-off only fetches the title`() =
        runTest {
            signedIn(signedIn)

            val result =
                intentService.parseIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse("glassfin://view?itemId=$itemId")),
                )

            assertIs<IntentResult.Target>(result)
            assertIs<Destination.MediaItem>(result.destinations.single())
            coVerify(exactly = 0) { serverRepository.restoreLastSession() }
            coVerify(exactly = 1) { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `already signed in, the mic's Search hand-off needs no server`() =
        runTest {
            signedIn(signedIn)

            val result =
                intentService.parseIntent(
                    Intent(Intent.ACTION_SEARCH, Uri.parse("glassfin://search?listen=true")),
                )

            assertIs<IntentResult.Target>(result)
            val search = result.destinations.single()
            assertIs<Destination.Search>(search)
            assertEquals(true, search.listen)
            coVerify(exactly = 0) { serverRepository.restoreLastSession() }
        }

    @Test
    fun `a protected signed-in user still goes through the sign-in`() =
        runTest {
            signedIn(CurrentUser(server(serverId), user(serverId, userId).copy(pin = "1234")))
            coEvery { serverRepository.restoreLastSession() } returns RestoredSession.ServerOnly(server(serverId))

            val result = intentService.prepare(Intent(Intent.ACTION_VIEW))

            assertIs<IntentResult.Error>(result)
            coVerify(exactly = 1) { serverRepository.restoreLastSession() }
        }

    @Test
    fun `with no one signed in, prepare restores the last session`() =
        runTest {
            signedIn(null)

            assertNull(intentService.prepare(Intent(Intent.ACTION_VIEW)))

            coVerify(exactly = 1) { serverRepository.restoreLastSession() }
        }

    @Test
    fun `a refused sign-in is restored and the title asked for again`() =
        runTest {
            signedIn(signedIn)
            coEvery { userLibraryApi.getItem(itemId) } throws
                InvalidStatusException(401, null) andThen successResponse(partWatched)

            val result =
                intentService.parseIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse("glassfin://view?itemId=$itemId")),
                )

            assertIs<IntentResult.Target>(result)
            val page = result.destinations.single()
            assertIs<Destination.MediaItem>(page)
            assertEquals(itemId, page.itemId)
            coVerify(exactly = 1) { serverRepository.restoreLastSession() }
            coVerify(exactly = 2) { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `a refused sign-in that can't be restored is reported as a sign-in problem`() =
        runTest {
            signedIn(signedIn)
            coEvery { userLibraryApi.getItem(itemId) } throws InvalidStatusException(401, null)
            coEvery { serverRepository.restoreLastSession() } throws InvalidStatusException(401, null)

            val result =
                intentService.parseIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse("glassfin://view?itemId=$itemId")),
                )

            assertIs<IntentResult.Error>(result)
            assertEquals("Could not sign in to the server", result.message)
            coVerify(exactly = 1) { userLibraryApi.getItem(itemId) }
        }

    @Test
    fun `a missing title is not retried`() =
        runTest {
            signedIn(signedIn)
            coEvery { userLibraryApi.getItem(itemId) } throws InvalidStatusException(404, null)

            val result =
                intentService.parseIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse("glassfin://view?itemId=$itemId")),
                )

            assertIs<IntentResult.Error>(result)
            assertEquals("Could not fetch item $itemId", result.message)
            coVerify(exactly = 0) { serverRepository.restoreLastSession() }
            coVerify(exactly = 1) { userLibraryApi.getItem(itemId) }
        }

    private suspend fun playbackOf(intent: Intent): Destination.Playback {
        val result = intentService.parseIntent(intent)
        assertIs<IntentResult.Target>(result)
        val playback = result.destinations.last()
        assertIs<Destination.Playback>(playback)
        return playback
    }

    @Test
    fun `playback with resume starts at the resume point`() =
        runTest {
            signedIn(signedIn)

            assertEquals(resumeMs, playbackOf(playIntent("&resume=true")).positionMs)
            assertEquals(
                resumeMs,
                playbackOf(playIntent().putExtra(IntentService.INTENT_RESUME, true)).positionMs,
            )
            coVerify(exactly = 0) { serverRepository.restoreLastSession() }
        }

    @Test
    fun `playback without resume starts at the beginning`() =
        runTest {
            signedIn(signedIn)

            assertEquals(0L, playbackOf(playIntent()).positionMs)
        }

    @Test
    fun `an explicit position wins over resume`() =
        runTest {
            signedIn(signedIn)

            assertEquals(0L, playbackOf(playIntent("&resume=true&position=0")).positionMs)
            assertEquals(
                90_000L,
                playbackOf(playIntent("&resume=true").putExtra("position", 90_000L)).positionMs,
            )
        }
}
