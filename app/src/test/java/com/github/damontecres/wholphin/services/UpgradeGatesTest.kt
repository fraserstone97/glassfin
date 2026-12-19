package com.github.damontecres.wholphin.services

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.AppPreferencesSerializer
import com.github.damontecres.wholphin.preferences.updatePlaybackPreferences
import com.github.damontecres.wholphin.util.Version
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Updating Glassfin must not re-run Wholphin's old migrations; a fresh install runs them all.
 * Glassfin's own one-time changes run once, whatever the version.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class UpgradeGatesTest {
    private val lastWholphinGate = Version.fromString("1.0.10")

    @Test
    fun freshInstallRunsEveryStep() {
        val (previous, current) = wholphinUpgradeGates(null)
        assertTrue(previous.isEqualOrBefore(Version.fromString("0.1.0-2-g0")))
        assertEquals(WHOLPHIN_BASE, current)
    }

    @Test
    fun glassfinUpdateRunsNoWholphinStep() {
        for (old in listOf("1.0.0", "1.0.1", "1.2.0")) {
            val (previous, current) = wholphinUpgradeGates(old)
            assertFalse(old, previous.isEqualOrBefore(lastWholphinGate))
            assertFalse(old, current.isEqualOrBefore(Version.fromString("1.0.8-0-g0")))
        }
    }

    private fun prefsAt(bitrate: Long): AppPreferences =
        AppPreferencesSerializer().defaultValue.updatePlaybackPreferences { maxBitrate = bitrate }

    @Test
    fun noLimitReplacesOnlyTheOldDefault() {
        assertEquals(
            AppPreference.NO_LIMIT_BITRATE,
            prefsAt(100 * AppPreference.MEGA_BIT).withNoLimitBitrate().playbackPreferences.maxBitrate,
        )
        for (chosen in listOf(40L, 120L, 200L)) {
            val bitrate = chosen * AppPreference.MEGA_BIT
            assertEquals(
                "$chosen Mbps",
                bitrate,
                prefsAt(bitrate).withNoLimitBitrate().playbackPreferences.maxBitrate,
            )
        }
    }

    @Test
    fun noLimitBitrateFitsTheProfileInt() {
        // The device profile and playback requests send the bitrate as an Int
        assertTrue(AppPreference.NO_LIMIT_BITRATE <= Int.MAX_VALUE)
        assertEquals(AppPreference.NO_LIMIT_BITRATE, AppPreference.bitrateValues.last())
    }

    @Test
    fun freshInstallStartsAtNoLimitAndIsLeftAlone() =
        runBlocking {
            val defaults = AppPreferencesSerializer().defaultValue
            assertEquals(AppPreference.NO_LIMIT_BITRATE, defaults.playbackPreferences.maxBitrate)
            val store = MemoryStore(defaults)
            handler(store).applyGlassfinNoLimitBitrate()
            assertEquals(AppPreference.NO_LIMIT_BITRATE, store.state.value.playbackPreferences.maxBitrate)
        }

    @Test
    fun bitrateMigrationRunsOnce() =
        runBlocking {
            val store = MemoryStore(prefsAt(100 * AppPreference.MEGA_BIT))
            val handler = handler(store)
            handler.applyGlassfinNoLimitBitrate()
            assertEquals(AppPreference.NO_LIMIT_BITRATE, store.state.value.playbackPreferences.maxBitrate)

            // Picking 100 Mbps afterwards is a choice, and a later start keeps it
            store.updateData { it.updatePlaybackPreferences { maxBitrate = 100 * AppPreference.MEGA_BIT } }
            handler.applyGlassfinNoLimitBitrate()
            assertEquals(100 * AppPreference.MEGA_BIT, store.state.value.playbackPreferences.maxBitrate)
        }

    private fun handler(store: DataStore<AppPreferences>) =
        AppUpgradeHandler(
            context = ApplicationProvider.getApplicationContext<Context>(),
            appPreferences = store,
            seerrServerDao = mockk(relaxed = true),
            serverDao = mockk(relaxed = true),
            rememberedTabDao = mockk(relaxed = true),
            mostRecentServerProvider = mockk(relaxed = true),
            playbackLanguageChoiceDao = mockk(relaxed = true),
            seriesTrackChoiceDao = mockk(relaxed = true),
        )

    private class MemoryStore(
        initial: AppPreferences,
    ) : DataStore<AppPreferences> {
        val state = MutableStateFlow(initial)
        override val data = state

        override suspend fun updateData(transform: suspend (t: AppPreferences) -> AppPreferences): AppPreferences =
            transform(state.value).also { state.value = it }
    }
}
