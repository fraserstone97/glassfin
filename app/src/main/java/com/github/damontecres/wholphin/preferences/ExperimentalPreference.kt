package com.github.damontecres.wholphin.preferences

import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.preferences.PreferenceGroup
import com.github.damontecres.wholphin.ui.preferences.PreferenceScreenOption
import com.github.damontecres.wholphin.ui.preferences.PreferenceValidation

object ExperimentalPreference {
    val Enable =
        AppSwitchPreference<AppPreferences>(
            // Glassfin: not the same name as the page it opens below it
            title = R.string.experimental_features,
            defaultValue = false,
            getter = { it.experimentalPreferences.enabled },
            setter = { prefs, value ->
                prefs.updateExperimentalPreferences { enabled = value }
            },
            summaryOn = R.string.enabled,
            summaryOff = R.string.disabled,
        )

    val ExperimentalSettings =
        AppDestinationPreference<AppPreferences>(
            title = R.string.experimental_settings,
            destination = Destination.Settings(PreferenceScreenOption.EXPERIMENTAL),
        )

    val VideoTunneling =
        AppSwitchPreference<AppPreferences>(
            title = R.string.video_tunneling,
            defaultValue = false,
            getter = { it.experimentalPreferences.videoTunnelingEnabled },
            setter = { prefs, value ->
                prefs.updateExperimentalPreferences { videoTunnelingEnabled = value }
            },
            summaryOn = R.string.enabled,
            summaryOff = R.string.disabled,
        )

    val PreferDolbyVisionOverHdr10Plus =
        AppSwitchPreference<AppPreferences>(
            title = R.string.prefer_dovi_over_hdr10_plus,
            // Glassfin: on, for MediaTek TV decoders (see Hdr10PlusSeiFilter)
            defaultValue = true,
            getter = { it.experimentalPreferences.preferDolbyVisionOverHdr10Plus },
            setter = { prefs, value ->
                prefs.updateExperimentalPreferences { preferDolbyVisionOverHdr10Plus = value }
            },
            summary = R.string.prefer_dovi_over_hdr10_plus_summary,
        )

    val ConvertDolbyVisionProfile7 =
        AppSwitchPreference<AppPreferences>(
            title = R.string.convert_dovi_profile_7,
            // Glassfin: on; it only acts on devices that decode profile 8 but not profile 7
            defaultValue = true,
            getter = { it.experimentalPreferences.convertDolbyVisionProfile7 },
            setter = { prefs, value ->
                prefs.updateExperimentalPreferences { convertDolbyVisionProfile7 = value }
            },
            summary = R.string.convert_dovi_profile_7_summary,
        )

    val PreferAc3ForSurround =
        AppSwitchPreference<AppPreferences>(
            title = R.string.prefer_ac3_for_surround,
            defaultValue = false,
            getter = { it.experimentalPreferences.preferAc3Surround },
            setter = { prefs, value ->
                prefs.updateExperimentalPreferences {
                    preferAc3Surround = value
                }
            },
            summary = R.string.prefer_ac3_for_surround_summary,
            validator = { prefs, value ->
                prefs.playbackPreferences.overrides.let {
                    if (value && !it.ac3Supported) {
                        PreferenceValidation.Invalid("AC3 support is not enabled")
                    } else if (value && it.downmixStereo) {
                        PreferenceValidation.Invalid("Always downmixing to stereo")
                    } else {
                        PreferenceValidation.Valid
                    }
                }
            },
        )

    val DisableAudioOffload =
        AppSwitchPreference<AppPreferences>(
            title = R.string.disable_audio_offload,
            defaultValue = false,
            getter = { it.experimentalPreferences.disableAudioOffload },
            setter = { prefs, value ->
                prefs.updateExperimentalPreferences { disableAudioOffload = value }
            },
            summary = R.string.disable_audio_offload_summary,
        )
}

val experimentalPreferences =
    buildList {
        add(
            PreferenceGroup(
                title = R.string.experimental_settings,
                // Glassfin: the Dolby Vision switches are on the HDR Formats page. Video
                // Tunneling is not offered: the TV would time frames by the audio hardware
                // instead of the player's clock, so Audio Sync would stop having any effect.
                preferences =
                    listOf(
                        ExperimentalPreference.PreferAc3ForSurround,
                        ExperimentalPreference.DisableAudioOffload,
                    ),
            ),
        )
    }

/**
 * Get a value from [ExperimentalPreference] or null if not enabled
 */
fun <T> ExperimentalPreferences.get(block: ExperimentalPreferences.() -> T): T? = if (enabled) block.invoke(this) else null

fun ExperimentalPreferences.enabled(block: ExperimentalPreferences.() -> Boolean): Boolean = enabled && block.invoke(this)
