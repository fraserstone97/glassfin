package com.github.damontecres.wholphin.preferences

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.github.damontecres.wholphin.BuildConfig
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.formatWholeDuration
import com.github.damontecres.wholphin.ui.preferences.PreferenceGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which rows Glassfin's Settings pages list, and how a few of them read and write. */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [30])
class GlassfinPreferenceListsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Every row a page can show, including rows that only appear under a condition. */
    private fun List<PreferenceGroup<AppPreferences>>.allRows(): List<AppPreference<AppPreferences, *>> =
        flatMap { group -> group.preferences + group.conditionalPreferences.flatMap { it.preferences } }

    private val defaults: AppPreferences get() = AppPreferencesSerializer().defaultValue

    @Test
    fun experimentalPageHasNoTunnelingOrDolbyVision() {
        val rows = experimentalPreferences.allRows()
        assertFalse(ExperimentalPreference.VideoTunneling in rows)
        assertFalse(ExperimentalPreference.PreferDolbyVisionOverHdr10Plus in rows)
        assertFalse(ExperimentalPreference.ConvertDolbyVisionProfile7 in rows)
        assertTrue(ExperimentalPreference.PreferAc3ForSurround in rows)
        assertTrue(ExperimentalPreference.DisableAudioOffload in rows)
    }

    @Test
    fun hdrFormatsPageHasBothDolbyVisionSwitches() {
        val rows = HdrFormatPreferences.allRows()
        assertTrue(ExperimentalPreference.PreferDolbyVisionOverHdr10Plus in rows)
        assertTrue(ExperimentalPreference.ConvertDolbyVisionProfile7 in rows)
    }

    @Test
    fun noRowsThatDoNothing() {
        for (rows in listOf(basicPreferences.allRows(), advancedPreferences.allRows())) {
            assertFalse(AppPreference.ThemeColors in rows)
            assertFalse(AppPreference.BackdropStylePref in rows)
        }
        assertEquals(BuildConfig.DISCOVER_ENABLED, AppPreference.ShowLogos in advancedPreferences.allRows())
    }

    @Test
    fun audioRowsStayInPlace() {
        val rows = ExoPlayerPreferences.allRows()
        val order =
            listOf(
                AppPreference.FfmpegPreference,
                AppPreference.DownMixStereo,
                AppPreference.StereoMixOnDevice,
                AppPreference.EnhanceDialogue,
                AppPreference.Ac3Supported,
            )
        assertEquals(order, rows.take(order.size))
    }

    @Test
    fun alwaysMixToStereoClearsDolbyDigitalConversion() {
        val withAc3 =
            defaults
                .updatePlaybackOverrides { downmixStereo = false }
                .updateExperimentalPreferences { preferAc3Surround = true }

        val mixed = AppPreference.DownMixStereo.setter(withAc3, true)
        assertTrue(mixed.playbackPreferences.overrides.downmixStereo)
        assertFalse(mixed.experimentalPreferences.preferAc3Surround)

        // Turning it off leaves the conversion as it was
        val unmixed = AppPreference.DownMixStereo.setter(withAc3, false)
        assertTrue(unmixed.experimentalPreferences.preferAc3Surround)
    }

    @Test
    fun dolbyDigitalOffClearsDolbyDigitalConversion() {
        val withAc3 = defaults.updateExperimentalPreferences { preferAc3Surround = true }

        val off = AppPreference.Ac3Supported.setter(withAc3, false)
        assertFalse(off.playbackPreferences.overrides.ac3Supported)
        assertFalse(off.experimentalPreferences.preferAc3Surround)

        val on = AppPreference.Ac3Supported.setter(withAc3, true)
        assertTrue(on.experimentalPreferences.preferAc3Surround)
    }

    @Test
    fun stereoMixRowsSayWhatTheyNeed() {
        val stereoMix = AppPreference.StereoMixOnDevice
        val dialogue = AppPreference.EnhanceDialogue
        val on = AppPreference.StereoMixOnDevice.getter(defaults)

        assertNull(stereoMix.inactiveSummary!!(defaults))
        assertNull(dialogue.inactiveSummary!!(defaults))
        assertEquals(
            context.getString(R.string.stereo_mix_on_device_on),
            stereoMix.summary(context, on, defaults),
        )

        val noDownmix = defaults.updatePlaybackOverrides { downmixStereo = false }
        assertEquals("Needs Always Mix to Stereo", stereoMix.summary(context, on, noDownmix))
        assertEquals("Needs Always Mix to Stereo", dialogue.summary(context, true, noDownmix))

        val noFfmpeg =
            defaults.updatePlaybackOverrides { mediaExtensionsEnabled = MediaExtensionStatus.MES_DISABLED }
        assertEquals("Needs FFmpeg", stereoMix.summary(context, on, noFfmpeg))
        assertNull(dialogue.inactiveSummary!!(noFfmpeg))
    }

    @Test
    fun ffmpegOffSaysItStopsTheMix() {
        val labels = context.resources.getStringArray(R.array.ffmpeg_extension_options)
        val notes = context.resources.getStringArray(AppPreference.FfmpegPreference.subtitles!!)
        assertEquals(labels.size, notes.size)
        val off = AppPreference.FfmpegPreference.valueToIndex(MediaExtensionStatus.MES_DISABLED)
        assertEquals("Off", labels[off])
        assertEquals("The server mixes surround, and Mix to Stereo on This TV turns off", notes[off])
        val auto = AppPreference.FfmpegPreference.valueToIndex(MediaExtensionStatus.MES_FALLBACK)
        assertEquals("Automatic", labels[auto])
        assertEquals("Used for the stereo mix on this TV", notes[auto])
        // Every choice fits the value column beside the row's title
        labels.forEach { assert(it.length <= com.github.damontecres.wholphin.ui.preferences.SETTINGS_VALUE_MAX) { it } }
    }

    @Test
    fun hideControlsStepsInWholeSeconds() {
        assertEquals(2000L, AppPreference.ControllerTimeout.min)
        assertEquals(1000, AppPreference.ControllerTimeout.interval)
        assertEquals(0L, (AppPreference.ControllerTimeout.defaultValue - 2000L) % 1000L)
    }

    @Test
    fun durationsReadInWords() {
        val res = context.resources
        assertEquals("30 seconds", formatWholeDuration(res, 30_000L))
        assertEquals("1 minute", formatWholeDuration(res, 60_000L))
        assertEquals("2 minutes", formatWholeDuration(res, 2 * 60_000L))
        assertEquals("15 minutes", formatWholeDuration(res, 15 * 60_000L))
        assertEquals("1 hour", formatWholeDuration(res, 60 * 60_000L))
    }

    @Test
    fun maxBitrateDefaultsToNoLimit() {
        assertEquals(AppPreference.NO_LIMIT_BITRATE, defaults.playbackPreferences.maxBitrate)
        assertEquals(
            AppPreference.bitrateValues.lastIndex.toLong(),
            AppPreference.MaxBitrate.getter(defaults),
        )
    }

    @Test
    @Config(qualifiers = "en-rGB")
    fun britishMenuWording() {
        assertEquals("Go to Show", context.getString(R.string.go_to_series))
        assertEquals("Add to Favourites", context.getString(R.string.add_favorite))
        assertEquals("Remove from Favourites", context.getString(R.string.remove_favorite))
        assertEquals("Watch from Start", context.getString(R.string.restart))
        assertEquals("Remove from Up Next", context.getString(R.string.remove_next_up))
        assertEquals("TV Programmes", context.getString(R.string.programs))
    }
}
