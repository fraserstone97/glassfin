package com.github.damontecres.wholphin.services

import android.content.Context
import android.content.pm.PackageInfo
import android.os.Build
import androidx.core.content.edit
import androidx.datastore.core.DataStore
import androidx.preference.PreferenceManager
import com.github.damontecres.wholphin.data.CurrentUser
import com.github.damontecres.wholphin.data.JellyfinServerDao
import com.github.damontecres.wholphin.data.MostRecentServerProvider
import com.github.damontecres.wholphin.data.PlaybackLanguageChoiceDao
import com.github.damontecres.wholphin.data.RememberedTabDao
import com.github.damontecres.wholphin.data.SeerrServerDao
import com.github.damontecres.wholphin.data.SeriesTrackChoiceDao
import com.github.damontecres.wholphin.data.model.JellyfinUser
import com.github.damontecres.wholphin.data.model.RememberedTab
import com.github.damontecres.wholphin.data.model.SeriesTrackChoice
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.ExperimentalPreference
import com.github.damontecres.wholphin.preferences.HdrOverrideMode
import com.github.damontecres.wholphin.preferences.ScreensaverPreference
import com.github.damontecres.wholphin.preferences.ThemeSongVolume
import com.github.damontecres.wholphin.preferences.update
import com.github.damontecres.wholphin.preferences.updateAdvancedPreferences
import com.github.damontecres.wholphin.preferences.updateExperimentalPreferences
import com.github.damontecres.wholphin.preferences.updateHomePagePreferences
import com.github.damontecres.wholphin.preferences.updateInterfacePreferences
import com.github.damontecres.wholphin.preferences.updateLiveTvPreferences
import com.github.damontecres.wholphin.preferences.updateMpvOptions
import com.github.damontecres.wholphin.preferences.updateMusicPreferences
import com.github.damontecres.wholphin.preferences.updatePhotoPreferences
import com.github.damontecres.wholphin.preferences.updatePlaybackOverrides
import com.github.damontecres.wholphin.preferences.updatePlaybackPreferences
import com.github.damontecres.wholphin.preferences.updateScreensaverPreferences
import com.github.damontecres.wholphin.preferences.updateSearchPreferences
import com.github.damontecres.wholphin.preferences.updateSubtitlePreferences
import com.github.damontecres.wholphin.ui.preferences.PreferencesViewModel
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings
import com.github.damontecres.wholphin.ui.preferences.subtitle.shouldEnableSeparateHdrToggle
import com.github.damontecres.wholphin.ui.preferences.subtitle.withYellowDefault
import com.github.damontecres.wholphin.ui.preferences.subtitle.withPresentLooks
import com.github.damontecres.wholphin.ui.setup.seerr.migrateSeerrUrl
import com.github.damontecres.wholphin.util.Version
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Handles any changes needed when the app in upgraded on the device such as setting new preferences
 */
/** The Wholphin release Glassfin is built on. */
internal val WHOLPHIN_BASE: Version = Version.fromString("1.1.2")

/**
 * Glassfin: the versions to run Wholphin's upgrade steps with. Those steps go by Wholphin's
 * version numbers, and Glassfin's own (1.0.0, 1.0.1…) sit below them, so an update from one
 * Glassfin version to the next would re-run old Wholphin migrations and reset settings (the
 * screensaver dimming, for one). Every Glassfin version is Wholphin [WHOLPHIN_BASE] underneath:
 * a fresh install runs every step, as a fresh Wholphin install does; an update runs none.
 */
internal fun wholphinUpgradeGates(previousVersionName: String?): Pair<Version, Version> =
    (if (previousVersionName == null) Version.fromString("0.0.0") else WHOLPHIN_BASE) to WHOLPHIN_BASE

/** Wholphin's Max Bitrate default, which held back direct play of the highest-bitrate files. */
internal const val WHOLPHIN_DEFAULT_BITRATE = 100 * AppPreference.MEGA_BIT

/**
 * Glassfin: Max Bitrate left at Wholphin's 100 Mbps default becomes No Limit, so a file above
 * it plays direct instead of being re-encoded by the server. Any other bitrate was chosen on
 * purpose and stays.
 */
internal fun AppPreferences.withNoLimitBitrate(): AppPreferences =
    if (playbackPreferences.maxBitrate == WHOLPHIN_DEFAULT_BITRATE) {
        updatePlaybackPreferences { maxBitrate = AppPreference.NO_LIMIT_BITRATE }
    } else {
        this
    }

@Singleton
class AppUpgradeHandler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val appPreferences: DataStore<AppPreferences>,
        private val seerrServerDao: SeerrServerDao,
        private val serverDao: JellyfinServerDao,
        private val rememberedTabDao: RememberedTabDao,
        private val mostRecentServerProvider: MostRecentServerProvider,
        private val playbackLanguageChoiceDao: PlaybackLanguageChoiceDao,
        private val seriesTrackChoiceDao: SeriesTrackChoiceDao,
    ) {
        val pkgInfo: PackageInfo get() = context.packageManager.getPackageInfo(context.packageName, 0)
        val currentVersion: Version get() = Version.fromString(pkgInfo.versionName!!)

        /** True before the app has ever recorded a version: a fresh install, not an update. */
        fun isFirstInstall(): Boolean =
            PreferenceManager.getDefaultSharedPreferences(context).getString(VERSION_NAME_CURRENT_KEY, null) == null

        fun needUpgrade(): Boolean {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val previousVersion = prefs.getString(VERSION_NAME_CURRENT_KEY, null)
            val previousVersionCode = prefs.getLong(VERSION_CODE_CURRENT_KEY, -1)

            val newVersion = pkgInfo.versionName!!
            val newVersionCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    pkgInfo.versionCode.toLong()
                }
            Timber.i(
                "App versions: $previousVersion=>$newVersion, $previousVersionCode=>$newVersionCode",
            )
            return newVersion != previousVersion || newVersionCode != previousVersionCode
        }

        suspend fun run() {
            Timber.i("App upgrade started")
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            val previousVersion = prefs.getString(VERSION_NAME_CURRENT_KEY, null)
            val previousVersionCode = prefs.getLong(VERSION_CODE_CURRENT_KEY, -1)

            val newVersion = pkgInfo.versionName!!
            val newVersionCode =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pkgInfo.longVersionCode
                } else {
                    pkgInfo.versionCode.toLong()
                }
            // Store the previous and new version info
            prefs.edit(true) {
                putString(VERSION_NAME_PREVIOUS_KEY, previousVersion)
                putLong(VERSION_CODE_PREVIOUS_KEY, previousVersionCode)
                putString(VERSION_NAME_CURRENT_KEY, newVersion)
                putLong(VERSION_CODE_CURRENT_KEY, newVersionCode)
            }
            try {
                copySubfont(true)
                val (gatePrevious, gateCurrent) = wholphinUpgradeGates(previousVersion)
                upgradeApp(gatePrevious, gateCurrent, appPreferences)
            } catch (ex: Exception) {
                Timber.e(ex, "Exception during app upgrade")
            }
            Timber.i("App upgrade complete")
        }

        /**
         * Glassfin: switches on Wholphin's Dolby Vision settings (prefer Dolby Vision over HDR10+,
         * convert profile 7 to 8.1) once, for an install made before they became Glassfin's
         * defaults. Not tied to the version, so it needs no version bump. They stay switchable in
         * Settings > HDR Formats afterwards.
         */
        suspend fun applyGlassfinDolbyVisionDefaults() {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(GLASSFIN_DOLBY_VISION_DEFAULTS_KEY, false)) return
            appPreferences.updateData {
                it.updateExperimentalPreferences {
                    enabled = true
                    preferDolbyVisionOverHdr10Plus = true
                    convertDolbyVisionProfile7 = true
                }
            }
            prefs.edit(true) { putBoolean(GLASSFIN_DOLBY_VISION_DEFAULTS_KEY, true) }
            Timber.i("Glassfin: Dolby Vision settings switched on")
        }

        /**
         * Glassfin: switches title-page theme music off once, for an install made while it was
         * still on by default. It stays switchable in Settings afterwards.
         */
        suspend fun applyGlassfinThemeMusicOff() {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(GLASSFIN_THEME_MUSIC_OFF_KEY, false)) return
            appPreferences.updateData {
                it.updateInterfacePreferences { playThemeSongs = ThemeSongVolume.DISABLED }
            }
            prefs.edit(true) { putBoolean(GLASSFIN_THEME_MUSIC_OFF_KEY, true) }
            Timber.i("Glassfin: theme music switched off")
        }

        /** Glassfin: turns subtitles left in the old white default yellow, once. White stays a choice. */
        suspend fun applyGlassfinYellowSubtitles() {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(GLASSFIN_YELLOW_SUBTITLES_KEY, false)) return
            appPreferences.updateData { it.withYellowDefault() }
            prefs.edit(true) { putBoolean(GLASSFIN_YELLOW_SUBTITLES_KEY, true) }
            Timber.i("Glassfin: subtitles default to yellow")
        }

        /** Glassfin: moves the earlier outlined yellow and white, once, to the present looks. */
        suspend fun applyGlassfinSubtitleLooks() {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(GLASSFIN_SUBTITLE_LOOKS_KEY, false)) return
            appPreferences.updateData { it.withPresentLooks() }
            prefs.edit(true) { putBoolean(GLASSFIN_SUBTITLE_LOOKS_KEY, true) }
            Timber.i("Glassfin: subtitle looks brought up to date")
        }

        /**
         * Glassfin: switches on Pause with One Click once, for an install made while it was off by
         * default. It stays switchable in Settings afterwards.
         */
        suspend fun applyGlassfinOneClickPause() {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(GLASSFIN_ONE_CLICK_PAUSE_KEY, false)) return
            appPreferences.updateData {
                it.updatePlaybackPreferences { oneClickPause = true }
            }
            prefs.edit(true) { putBoolean(GLASSFIN_ONE_CLICK_PAUSE_KEY, true) }
            Timber.i("Glassfin: Pause with One Click switched on")
        }

        /**
         * Glassfin: raises Max Bitrate from Wholphin's 100 Mbps default to No Limit once, for an
         * install made while that was the default (see [withNoLimitBitrate]). Not tied to the
         * version, so it needs no version bump; a fresh install already starts at No Limit. It
         * stays switchable in Settings afterwards.
         */
        suspend fun applyGlassfinNoLimitBitrate() {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(GLASSFIN_MAX_BITRATE_KEY, false)) return
            appPreferences.updateData { it.withNoLimitBitrate() }
            prefs.edit(true) { putBoolean(GLASSFIN_MAX_BITRATE_KEY, true) }
            Timber.i("Glassfin: Max Bitrate checked for the old default")
        }

        /**
         * Copies the font file used by MPV subtitles to the app's files directory
         */
        fun copySubfont(overwrite: Boolean) {
            try {
                val fontFileName = "subfont.ttf"
                val outputFile = File(context.filesDir, fontFileName)
                if (!outputFile.exists() || overwrite) {
                    context.assets.open(fontFileName).use { input ->
                        outputFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    Timber.i("Wrote font %s to local", fontFileName)
                }
//                val oldFontDir = File(context.filesDir, "fonts")
//                if (oldFontDir.exists()) {
//                    oldFontDir.deleteRecursively()
//                }
            } catch (ex: Exception) {
                Timber.e(ex, "Exception copying subfont.tff")
            }
        }

        companion object {
            const val VERSION_NAME_PREVIOUS_KEY = "version.previous.name"
            const val VERSION_CODE_PREVIOUS_KEY = "version.previous.code"
            const val VERSION_NAME_CURRENT_KEY = "version.current.name"
            const val VERSION_CODE_CURRENT_KEY = "version.current.code"
            const val GLASSFIN_DOLBY_VISION_DEFAULTS_KEY = "glassfin.dolby_vision_defaults.1"
            const val GLASSFIN_THEME_MUSIC_OFF_KEY = "glassfin.theme_music_off.1"
            const val GLASSFIN_ONE_CLICK_PAUSE_KEY = "glassfin.one_click_pause.1"
            const val GLASSFIN_YELLOW_SUBTITLES_KEY = "glassfin.yellow_subtitles.1"
            const val GLASSFIN_SUBTITLE_LOOKS_KEY = "glassfin.subtitle_looks.1"
            const val GLASSFIN_MAX_BITRATE_KEY = "glassfin.max_bitrate.1"
        }

        /**
         * Perform any needed upgrades
         */
        suspend fun upgradeApp(
            previous: Version,
            current: Version,
            appPreferences: DataStore<AppPreferences>,
        ) {
            if (previous.isEqualOrBefore(Version.fromString("0.1.0-2-g0"))) {
                appPreferences.updateData {
                    it.updatePlaybackOverrides {
                        ac3Supported = AppPreference.Ac3Supported.defaultValue
                        downmixStereo = AppPreference.DownMixStereo.defaultValue
//                        directPlayAss = AppPreference.DirectPlayAss.defaultValue
                        directPlayPgs = AppPreference.DirectPlayPgs.defaultValue
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.2.3-6-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        navDrawerSwitchOnFocus = AppPreference.NavDrawerSwitchOnFocus.defaultValue
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.2.5-11-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        showClock = AppPreference.ShowClock.defaultValue
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.2.7-1-g0"))) {
                PreferencesViewModel.resetSubtitleSettings(appPreferences)
            }
            if (previous.isEqualOrBefore(Version.fromString("0.3.2-4-g0"))) {
                appPreferences.updateData {
                    it.updateSubtitlePreferences {
                        margin = SubtitleSettings.Margin.defaultValue.toInt()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.4"))) {
                appPreferences.updateData {
                    it.updateAdvancedPreferences {
                        if (imageDiskCacheSizeBytes < (AppPreference.ImageDiskCacheSize.min * AppPreference.MEGA_BIT)) {
                            imageDiskCacheSizeBytes =
                                AppPreference.ImageDiskCacheSize.defaultValue * AppPreference.MEGA_BIT
                        }
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.4-2-g0"))) {
                appPreferences.updateData {
                    it.updateMpvOptions {
                        useGpuNext = AppPreference.MpvGpuNext.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.4-4-g0"))) {
                appPreferences.updateData {
                    it.update {
                        signInAutomatically = AppPreference.SignInAuto.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.5-0-g0"))) {
                appPreferences.updateData {
                    it.updateSubtitlePreferences {
                        if (edgeThickness < 1) {
                            edgeThickness = SubtitleSettings.EdgeThickness.defaultValue.toInt()
                        }
                    }
                }
            }
            if (previous.isEqualOrBefore(Version.fromString("0.3.5-56-g0"))) {
                appPreferences.updateData {
                    it.updateLiveTvPreferences {
                        showHeader = AppPreference.LiveTvShowHeader.defaultValue
                        favoriteChannelsAtBeginning =
                            AppPreference.LiveTvFavoriteChannelsBeginning.defaultValue
                        sortByRecentlyWatched =
                            AppPreference.LiveTvChannelSortByWatched.defaultValue
                        colorCodePrograms =
                            AppPreference.LiveTvColorCodePrograms.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.3.6-52-g0"))) {
                if (Build.MODEL.equals("shield android tv", ignoreCase = true)) {
                    appPreferences.updateData {
                        it.updateMpvOptions {
                            useGpuNext = false
                        }
                    }
                }
            }

            // TODO temporarily disabled until some MPV bugs are fixed
//    if (previous.isEqualOrBefore(Version.fromString("0.4.0-1-g0"))) {
//        appPreferences.updateData {
//            it.updatePlaybackPreferences { playerBackend = PlayerBackend.PREFER_MPV }
//        }
//        showToast(context, context.getString(R.string.upgrade_mpv_toast), Toast.LENGTH_LONG)
//    }

            if (previous.isEqualOrBefore(Version.fromString("0.4.0-2-g0"))) {
                appPreferences.updateData {
                    it.updateMpvOptions {
                        useGpuNext = false
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.4.1-6-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        subtitlesPreferences =
                            subtitlesPreferences
                                .toBuilder()
                                .apply {
                                    imageSubtitleOpacity =
                                        SubtitleSettings.ImageOpacity.defaultValue.toInt()
                                }.build()
                        // Copy current subtitle prefs as HDR ones
                        hdrSubtitlesPreferences = subtitlesPreferences.toBuilder().build()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.4.1-7-g0"))) {
                appPreferences.updateData {
                    it.updatePhotoPreferences {
                        slideshowDuration = AppPreference.SlideshowDuration.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.4.1-14-g0"))) {
                appPreferences.updateData {
                    it.updateHomePagePreferences {
                        maxDaysNextUp = AppPreference.MaxDaysNextUp.defaultValue.toInt()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.3-0-g0"))) {
                appPreferences.updateData {
                    it.updateScreensaverPreferences {
                        startDelay = ScreensaverPreference.DEFAULT_START_DELAY
                        duration = ScreensaverPreference.DEFAULT_DURATION
                        animate = ScreensaverPreference.Animate.defaultValue
                        maxAgeFilter = ScreensaverPreference.DEFAULT_MAX_AGE
                        clearItemTypes()
                        addItemTypes(BaseItemKind.MOVIE.serialName)
                        addItemTypes(BaseItemKind.SERIES.serialName)
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.4-0-g0"))) {
                seerrServerDao.getServers().forEach {
                    val server = it.server
                    seerrServerDao.updateServer(
                        server.copy(url = migrateSeerrUrl(server.url)),
                    )
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.4-6-g0"))) {
                appPreferences.updateData {
                    it.updateMusicPreferences {
                        showBackdrop = true
                        showLyrics = true
                        showAlbumArt = true
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.5.4-15-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        showLogos = AppPreference.ShowLogos.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.2-1-g0"))) {
                appPreferences.updateData {
                    it.updatePlaybackOverrides {
                        assPlaybackMode = AppPreference.AssSubtitleMode.defaultValue
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.2-18-g0"))) {
                appPreferences.updateData {
                    it.updatePlaybackPreferences { cinemaMode = AppPreference.CinemaMode.defaultValue }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.4-8-g0"))) {
                appPreferences.updateData {
                    it.updateSearchPreferences { showVoiceSearchButton = true }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("0.6.4-26-g0"))) {
                appPreferences.updateData {
                    it.updateInterfacePreferences {
                        clearDisplayToggles()
                        addAllDisplayToggles(AppPreference.DisplayTogglesPref.defaultValue)
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.1-2-g0"))) {
                Timber.i("Starting tab migration")
                val users = mutableMapOf<UUID, JellyfinUser?>()
                val tabs =
                    appPreferences.data.first().interfacePreferences.rememberedTabsMap.mapNotNull { (key, tabIndex) ->
                        // "serverId_userId_itemId", itemId can have underscores
                        try {
                            val firstUnderScore = key.indexOf("_").takeIf { it >= 1 }
                            if (firstUnderScore != null) {
                                val secondUnderscore =
                                    key
                                        .indexOf("_", startIndex = firstUnderScore + 1)
                                        .takeIf { it >= 1 }
                                if (secondUnderscore != null) {
                                    val serverId = key.substring(0, firstUnderScore).toUUIDOrNull()
                                    val userId =
                                        key
                                            .substring(firstUnderScore + 1, secondUnderscore)
                                            .toUUIDOrNull()
                                    val itemId = key.substring(secondUnderscore + 1, key.length)
                                    if (userId != null && serverId != null) {
                                        return@mapNotNull users
                                            .getOrPut(userId) {
                                                serverDao.getUser(serverId, userId)
                                            }?.let {
                                                RememberedTab(it.rowId, itemId, tabIndex)
                                            }
                                    }
                                }
                            }
                        } catch (ex: Exception) {
                            Timber.w(ex, "Error parsing '%s'", key)
                        }
                        null
                    }
                Timber.v("Migrating %s tabs", tabs.size)
                try {
                    if (tabs.isNotEmpty()) {
                        rememberedTabDao.saveAll(tabs)
                    }
                    appPreferences.updateData {
                        it.updateInterfacePreferences {
                            clearRememberedTabs()
                        }
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error saving migrated tabs")
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.2-8-g0"))) {
                appPreferences.updateData {
                    it.updateSubtitlePreferences {
                        useSeparateHdr = it.interfacePreferences.shouldEnableSeparateHdrToggle()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.6-0-g0"))) {
                appPreferences.updateData {
                    it.updateScreensaverPreferences {
                        dimPercent = ScreensaverPreference.DimPercentage.defaultValue.toInt()
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.6-7-g0"))) {
                // preferAc3Surround was mistaken enabled by default, reset it only if the user hasn't enabled experimental settings
                appPreferences.updateData {
                    if (!it.experimentalPreferences.enabled) {
                        it.updateExperimentalPreferences {
                            preferAc3Surround =
                                ExperimentalPreference.PreferAc3ForSurround.defaultValue
                        }
                    } else {
                        it
                    }
                }
            }

            if (current.isEqualOrBefore(Version.fromString("1.0.8-0-g0"))) {
                try {
                    val prefs = appPreferences.data.firstOrNull()
                    val serverId = prefs?.currentServerId?.toUUIDOrNull()
                    val userId = prefs?.currentUserId?.toUUIDOrNull()
                    if (serverId != null && userId != null) {
                        val server = serverDao.getServer(serverId)
                        val user = server?.users?.firstOrNull { it.id == userId }
                        if (server != null && user != null) {
                            Timber.i("Migrating most recent server")
                            mostRecentServerProvider.save(CurrentUser(server.server, user))
                        }
                    }
                } catch (ex: Exception) {
                    Timber.e(ex, "Error during migration for most recent server")
                }
                appPreferences.updateData {
                    it.update {
                        currentServerId = ""
                        currentUserId = ""
                    }
                }
            }

            if (previous.isEqualOrBefore(Version.fromString("1.0.10"))) {
                // directPlayDolbyVisionEL was replaced by doviProfile7Override; carry the setting forward
                appPreferences.updateData {
                    if (it.playbackPreferences.overrides.directPlayDolbyVisionEL) {
                        it.updatePlaybackOverrides {
                            doviProfile7Override = HdrOverrideMode.HDR_OVERRIDE_ENABLE
                            directPlayDolbyVisionEL = false
                        }
                    } else {
                        it
                    }
                }
            }

            if (previous.isLessThan(Version.fromString("1.0.10-0-g0"))) {
                val count = seriesTrackChoiceDao.count()
                if (count == 0) {
                    var offset = 0
                    while (true) {
                        val plcs = playbackLanguageChoiceDao.getAll(100, offset)
                        if (plcs.isEmpty()) break
                        offset += plcs.size

                        val stcs = plcs.flatMap(SeriesTrackChoice::from)
                        Timber.i("Migrating %s PLC to %s STC", plcs.size, stcs.size)
                        seriesTrackChoiceDao.save(stcs)
                    }
                }
            }
        }
    }
