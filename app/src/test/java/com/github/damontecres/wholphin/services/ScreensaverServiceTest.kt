package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Writing other preferences mid-film must not drop keep-screen-on or arm the screensaver. */
@OptIn(ExperimentalCoroutinesApi::class)
class ScreensaverServiceTest {
    private val testDispatcher = StandardTestDispatcher()

    private fun prefs(
        screensaver: Boolean = false,
        dim: Boolean = false,
        audioSyncChange: Boolean = false,
    ) = UserPreferences(
        AppPreferences
            .getDefaultInstance()
            .updateInterfacePreferences {
                screensaverPreference =
                    screensaverPreference
                        .toBuilder()
                        .setEnabled(screensaver)
                        .setDimEnabled(dim)
                        .setStartDelay(60_000L)
                        .build()
            }.update { if (audioSyncChange) signInAutomatically = !signInAutomatically },
        null,
    )

    private val preferences = MutableStateFlow(prefs())

    // The service's own scope, on the test's clock
    private val scope = CoroutineScope(SupervisorJob() + testDispatcher)

    private fun service(scope: CoroutineScope = this.scope): ScreensaverService {
        val userPreferencesService = mockk<UserPreferencesService>()
        every { userPreferencesService.flow } returns preferences
        return ScreensaverService(mockk(), scope, mockk(), userPreferencesService, mockk())
    }

    @Before
    fun setUp() = WholphinDispatchers.configure(testDispatcher)

    @After
    fun tearDown() {
        scope.cancel()
        WholphinDispatchers.reset()
    }

    @Test
    fun unrelatedPreferenceKeepsTheScreenOn() =
        runTest(testDispatcher) {
            val service = service()
            advanceUntilIdle()
            service.keepScreenOn(true)
            advanceUntilIdle()
            assertTrue(service.keepScreenOn.value)

            preferences.value = prefs(audioSyncChange = true)
            advanceUntilIdle()

            assertTrue(service.keepScreenOn.value)
        }

    @Test
    fun screensaverSwitchedOnMidFilmStaysPaused() =
        runTest(testDispatcher) {
            val service = service()
            advanceUntilIdle()
            service.keepScreenOn(true)
            advanceUntilIdle()

            preferences.value = prefs(screensaver = true)
            advanceUntilIdle()

            assertTrue(service.state.value.enabled)
            assertTrue(service.state.value.paused)
            assertFalse(service.state.value.show)
            assertTrue(service.keepScreenOn.value)
        }

    @Test
    fun keepOnFollowsTheLatestRequest() =
        runTest(testDispatcher) {
            val service = service()
            advanceUntilIdle()

            service.keepScreenOn(true)
            service.keepScreenOn(false)
            advanceUntilIdle()

            assertFalse(service.keepScreenOn.value)
        }

    @Test
    fun inAppScreensaverKeepsTheScreenOnItself() =
        runTest(testDispatcher) {
            preferences.value = prefs(screensaver = true)
            val service = service()
            advanceUntilIdle()

            service.keepScreenOn(false)
            advanceUntilIdle()

            assertTrue(service.keepScreenOn.value)
            assertFalse(service.state.value.paused)
        }

    @Test
    fun emptyItemTypesMeanFilmsAndShows() {
        assertEquals(
            listOf(BaseItemKind.MOVIE, BaseItemKind.SERIES),
            ScreensaverService.screensaverItemTypes(emptyList()),
        )
        assertEquals(
            listOf(BaseItemKind.PHOTO),
            ScreensaverService.screensaverItemTypes(listOf(BaseItemKind.PHOTO.serialName)),
        )
    }
}
