package com.github.damontecres.wholphin

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.services.AppUpgradeHandler
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.IntentResult
import com.github.damontecres.wholphin.services.IntentService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.services.SetupNavigationManager
import com.github.damontecres.wholphin.test.currentUser
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.configure
import com.github.damontecres.wholphin.util.reset
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.jellyfin.sdk.model.api.BaseItemKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/** Pages another app opens with return=true: Home kept as it is, and Back goes back to that app. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34])
class MainActivityHandOffTest {
    private val testDispatcher = StandardTestDispatcher()
    private val serverRepository: ServerRepository = mockk()
    private val intentService: IntentService = mockk()
    private val appUpgradeHandler: AppUpgradeHandler = mockk()
    private val navigationManager = NavigationManager()
    private val setupNavigationManager = SetupNavigationManager(navigationManager)
    private val exits = mutableListOf<Unit>()
    private val current = currentUser()

    private val viewModel =
        MainActivityViewModel(
            mockk<Context>(),
            mockk<DataStore<AppPreferences>>(),
            serverRepository,
            setupNavigationManager,
            navigationManager,
            mockk<DeviceProfileService>(),
            mockk<BackdropService>(relaxed = true),
            appUpgradeHandler,
            intentService,
            mockk(relaxed = true),
        )

    private val item = Destination.MediaItem(UUID.randomUUID(), BaseItemKind.MOVIE)
    private val playback = Destination.Playback(item.itemId, 0L)

    @Before
    fun setUp() {
        WholphinDispatchers.configure(testDispatcher)
        mockkStatic(Toast::class)
        val toast = mockk<Toast>(relaxed = true)
        every { Toast.makeText(any(), any<CharSequence>(), any()) } returns toast
        every { serverRepository.current } returns MutableStateFlow(current)
        navigationManager.onExit = { exits += Unit }
    }

    @After
    fun tearDown() {
        WholphinDispatchers.reset()
        unmockkStatic(Toast::class)
    }

    private fun handOff(returnToCaller: Boolean = true) =
        Intent(Intent.ACTION_VIEW).putExtra("itemId", item.itemId.toString()).apply {
            if (returnToCaller) putExtra(EXTRA_RETURN, true)
        }

    @Test
    fun viewKeepsHomeAndBackLeavesOnce() =
        runTest(testDispatcher) {
            val home = navigationManager.backStack[0]
            coEvery { intentService.parseIntent(any()) } returns IntentResult.Target(listOf(item), true)

            assertTrue(viewModel.handleIntent(handOff()))

            assertEquals(listOf(Destination.Home(), item), navigationManager.backStack.toList())
            assertSame(home, navigationManager.backStack[0])
            assertEquals(1, navigationManager.exitAt)
            assertTrue(setupNavigationManager.backStack.single() is SetupDestination.AppContent)

            navigationManager.goBack()
            assertEquals(1, exits.size)
            assertEquals(listOf(Destination.Home(), item), navigationManager.backStack.toList())
        }

    @Test
    fun playbackMarksThePlayer() =
        runTest(testDispatcher) {
            coEvery { intentService.parseIntent(any()) } returns IntentResult.Target(listOf(item, playback), true)

            viewModel.handleIntent(handOff())

            assertEquals(listOf(Destination.Home(), item, playback), navigationManager.backStack.toList())
            assertEquals(2, navigationManager.exitAt)
        }

    @Test
    fun withoutReturnHomeReloadsAsBefore() =
        runTest(testDispatcher) {
            coEvery { intentService.parseIntent(any()) } returns IntentResult.Target(listOf(item), true)

            viewModel.handleIntent(handOff(returnToCaller = false))

            assertEquals(listOf(Destination.Home(1L), item), navigationManager.backStack.toList())
            assertNull(navigationManager.exitAt)
        }

    @Test
    fun sidebarAfterHandOffBehavesAsUsual() =
        runTest(testDispatcher) {
            coEvery { intentService.parseIntent(any()) } returns IntentResult.Target(listOf(item), true)
            viewModel.handleIntent(handOff())

            navigationManager.navigateToFromDrawer(Destination.Favorites)
            navigationManager.goBack()

            assertEquals(0, exits.size)
            assertNull(navigationManager.exitAt)
        }

    @Test
    fun missingTitleWhileSignedInKeepsSessionAndReturns() =
        runTest(testDispatcher) {
            setupNavigationManager.navigateTo(SetupDestination.AppContent(current))
            val shown = setupNavigationManager.backStack.single()
            navigationManager.navigateTo(item)
            coEvery { intentService.parseIntent(any()) } returns IntentResult.Error("Could not fetch item")

            assertTrue(viewModel.handleIntent(handOff()))

            assertSame(shown, setupNavigationManager.backStack.single())
            assertEquals(listOf(Destination.Home(), item), navigationManager.backStack.toList())
            assertEquals(1, exits.size)
        }

    @Test
    fun missingTitleOnColdStartOpensTheSignedInPages() =
        runTest(testDispatcher) {
            coEvery { intentService.parseIntent(any()) } returns IntentResult.Error("Could not fetch item")

            viewModel.handleIntent(handOff(returnToCaller = false))

            assertEquals(SetupDestination.AppContent(current), setupNavigationManager.backStack.single())
            assertEquals(0, exits.size)
        }

    @Test
    fun missingTitleWithNobodySignedInStillGoesToSignIn() =
        runTest(testDispatcher) {
            every { serverRepository.current } returns MutableStateFlow(null)
            coEvery { intentService.parseIntent(any()) } returns IntentResult.Error("Could not fetch item")

            viewModel.handleIntent(handOff())

            assertEquals(SetupDestination.ServerList, setupNavigationManager.backStack.single())
            assertEquals(0, exits.size)
        }
}
