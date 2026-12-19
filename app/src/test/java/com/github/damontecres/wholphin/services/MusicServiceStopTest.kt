package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every video playback first stops music; with no music played, that must not build a player. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class MusicServiceStopTest {
    private val testDispatcher = StandardTestDispatcher()
    private val playerFactory = mockk<PlayerFactory>(relaxed = true)
    private val userPreferencesService = mockk<UserPreferencesService>()

    @Before
    fun setUp() = WholphinDispatchers.configure(testDispatcher)

    @After
    fun tearDown() = WholphinDispatchers.reset()

    @Test
    fun stopBeforeAnyMusicBuildsNoPlayer() =
        runTest(testDispatcher) {
            val service =
                MusicService(
                    context = mockk(relaxed = true),
                    defaultScope = backgroundScope,
                    api = mockk(relaxed = true),
                    playerFactory = playerFactory,
                    serverRepository = mockk(relaxed = true),
                    imageUrlService = mockk(relaxed = true),
                    userPreferencesService = userPreferencesService,
                )

            service.stop()
            service.stop()

            assertFalse(service.playerBuilt)
            assertNull(service.mediaSession)
            assertEquals(MusicServiceState.EMPTY, service.state.value)
            verify(exactly = 0) { playerFactory.createAudioPlayer(any(), any()) }
        }
}
