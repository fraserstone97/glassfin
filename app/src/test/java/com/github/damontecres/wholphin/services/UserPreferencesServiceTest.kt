package com.github.damontecres.wholphin.services

import androidx.datastore.core.DataStore
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.test.user
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.UUID

/** getCurrent() reads the kept copy instead of running the user query each time. */
@OptIn(ExperimentalCoroutinesApi::class)
class UserPreferencesServiceTest {
    private val testDispatcher = StandardTestDispatcher()
    private val serverId = UUID.randomUUID()
    private val firstUser = user(serverId)
    private val secondUser = user(serverId)

    private val userRow = MutableStateFlow<JellyfinUser?>(firstUser)
    private var userQueries = 0
    private val appPrefs = MutableStateFlow(AppPreferences.getDefaultInstance())
    private var signedIn: JellyfinUser? = firstUser

    private val serverRepository =
        mockk<ServerRepository>().also {
            every { it.currentUserFlow } returns
                flow {
                    userQueries++
                    emitAll(userRow)
                }
            every { it.currentUser } answers { signedIn }
        }
    private val dataStore = mockk<DataStore<AppPreferences>>().also { every { it.data } returns appPrefs }

    // The service's own scope, on the test's clock
    private val scope = CoroutineScope(SupervisorJob() + testDispatcher)

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun repeatedReadsRunTheUserQueryOnce() =
        runTest(testDispatcher) {
            val service = UserPreferencesService(serverRepository, dataStore, scope)
            advanceUntilIdle()

            val a = service.getCurrent()
            val b = service.getCurrent()

            assertEquals(1, userQueries)
            assertSame(a, b)
            assertEquals(firstUser.appPreferences, a.userPreferences)
        }

    @Test
    fun anotherSignedInUserReadsAfresh() =
        runTest(testDispatcher) {
            val service = UserPreferencesService(serverRepository, dataStore, scope)
            advanceUntilIdle()

            // Switched, but the kept copy hasn't caught up yet
            signedIn = secondUser
            service.getCurrent()

            assertEquals(2, userQueries)
        }

    @Test
    fun aJustWrittenAppPreferenceIsSeen() =
        runTest(testDispatcher) {
            val service = UserPreferencesService(serverRepository, dataStore, scope)
            advanceUntilIdle()

            val changed = AppPreferences.getDefaultInstance().update { signInAutomatically = !signInAutomatically }
            appPrefs.value = changed
            // Read before the kept copy has been updated
            val prefs = service.getCurrent()

            assertSame(changed, prefs.appPreferences)
            assertEquals(1, userQueries)
        }
}
