package com.github.damontecres.wholphin.ui.playback

import android.content.Context
import android.media.MediaCodecList
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.annotation.VisibleForTesting
import androidx.compose.ui.unit.Density
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import coil3.decode.BlackholeDecoder
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.github.damontecres.wholphin.data.ItemPlaybackDao
import com.github.damontecres.wholphin.data.ItemPlaybackRepository
import com.github.damontecres.wholphin.data.ServerRepository
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.ItemPlayback
import com.github.damontecres.wholphin.data.model.Playlist
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.data.model.SeriesTrackChoiceType
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.mpv.MpvPlayer
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.ShowNextUpWhen
import com.github.damontecres.wholphin.preferences.SkipSegmentBehavior
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.enabled
import com.github.damontecres.wholphin.preferences.updatePlaybackOverrides
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleLook
import com.github.damontecres.wholphin.ui.preferences.subtitle.withLook
import com.github.damontecres.wholphin.ui.preferences.subtitle.withSubtitleLook
import com.github.damontecres.wholphin.util.audio.AudioSync
import com.github.damontecres.wholphin.services.AudioSyncService
import com.github.damontecres.wholphin.services.DatePlayedService
import com.github.damontecres.wholphin.services.DeviceProfileService
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.services.MusicService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.PlayerFactory
import com.github.damontecres.wholphin.services.PlaylistCreationResult
import com.github.damontecres.wholphin.services.PlaylistCreator
import com.github.damontecres.wholphin.services.RefreshRateService
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.services.StreamChoiceService
import com.github.damontecres.wholphin.services.UserPreferencesService
import com.github.damontecres.wholphin.ui.formatBitrate
import com.github.damontecres.wholphin.ui.gt
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.launchDefault
import com.github.damontecres.wholphin.ui.launchIO
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.onMain
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.applyToMpv
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekForward
import com.github.damontecres.wholphin.ui.showToast
import com.github.damontecres.wholphin.util.audio.InAppStereoMix
import com.github.damontecres.wholphin.util.audio.MpvStereoMix
import com.github.damontecres.wholphin.util.DolbyVisionHint
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.util.PlaybackItemState
import com.github.damontecres.wholphin.util.TrackActivityPlaybackListener
import com.github.damontecres.wholphin.util.WholphinDispatchers
import com.github.damontecres.wholphin.util.checkForSupport
import com.github.damontecres.wholphin.util.mpv.mpvDeviceProfile
import com.github.damontecres.wholphin.util.profile.Codec
import com.github.damontecres.wholphin.util.subtitleMimeTypes
import com.github.damontecres.wholphin.util.supportItemKinds
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.media3.common.TrackSelectionParameters
import org.jellyfin.sdk.model.api.MediaStream
import com.github.damontecres.wholphin.services.getPreferredLanguage
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.extensions.mediaInfoApi
import org.jellyfin.sdk.api.client.extensions.mediaSegmentsApi
import org.jellyfin.sdk.api.client.extensions.sessionApi
import org.jellyfin.sdk.api.client.extensions.trickplayApi
import org.jellyfin.sdk.api.client.extensions.userLibraryApi
import org.jellyfin.sdk.api.client.extensions.videosApi
import org.jellyfin.sdk.api.sockets.subscribe
import org.jellyfin.sdk.model.DeviceInfo
import org.jellyfin.sdk.model.api.BaseItemDto
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ImageType
import org.jellyfin.sdk.model.api.MediaSegmentType
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.api.SubtitleDeliveryMethod
import org.jellyfin.sdk.model.api.MediaType
import org.jellyfin.sdk.model.api.PlayMethod
import org.jellyfin.sdk.model.api.PlaybackInfoDto
import org.jellyfin.sdk.model.api.PlaybackInfoResponse
import org.jellyfin.sdk.model.api.PlaystateCommand
import org.jellyfin.sdk.model.api.PlaystateMessage
import org.jellyfin.sdk.model.api.PlaystateRequest
import org.jellyfin.sdk.model.api.TrickplayInfo
import org.jellyfin.sdk.model.api.VideoRange
import org.jellyfin.sdk.model.api.VideoRangeType
import org.jellyfin.sdk.model.extensions.inWholeTicks
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import timber.log.Timber
import java.util.Date
import java.util.UUID
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * This [ViewModel] is responsible for playing media including moving through playlists (including next up episodes)
 */
@HiltViewModel(assistedFactory = PlaybackViewModel.Factory::class)
@OptIn(markerClass = [UnstableApi::class])
class PlaybackViewModel
    @AssistedInject
    constructor(
        @param:ApplicationContext internal val context: Context,
        internal val api: ApiClient,
        val navigationManager: NavigationManager,
        private val playlistCreator: PlaylistCreator,
        private val itemPlaybackDao: ItemPlaybackDao,
        internal val serverRepository: ServerRepository,
        internal val itemPlaybackRepository: ItemPlaybackRepository,
        private val playerFactory: PlayerFactory,
        private val datePlayedService: DatePlayedService,
        private val deviceInfo: DeviceInfo,
        private val deviceProfileService: DeviceProfileService,
        private val refreshRateService: RefreshRateService,
        val streamChoiceService: StreamChoiceService,
        private val userPreferencesService: UserPreferencesService,
        private val imageUrlService: ImageUrlService,
        private val screensaverService: ScreensaverService,
        private val musicService: MusicService,
        private val audioSyncService: AudioSyncService,
        @Assisted private val destination: Destination,
    ) : ViewModel(),
        Player.Listener,
        AnalyticsListener {
        @AssistedFactory
        interface Factory {
            fun create(destination: Destination): PlaybackViewModel
        }

        val currentPlayer = MutableStateFlow<PlayerInstance?>(null)

        internal lateinit var player: Player

        private var mediaSession: MediaSession? = null

        // Mutex & Job for changing playlist index
        private val playlistMutex = Mutex()
        private var playlistJob: Job? = null

        val controllerViewState =
            ControllerViewState(
                AppPreference.ControllerTimeout.defaultValue,
                true,
            )

        private val _state = MutableStateFlow(PlaybackState())
        val state: StateFlow<PlaybackState> = _state

        internal lateinit var preferences: UserPreferences
        internal lateinit var itemId: UUID
        internal lateinit var currentItem: PlaylistItem

        /**
         * Glassfin: the item MPV took over after the TV's player failed on it (see onPlayerError),
         * so only that item plays in MPV.
         */
        private var mpvFallbackItemId: UUID? = null

        /** Glassfin: whether this player mixes surround sound to stereo itself. */
        var stereoMixActive: Boolean = false
            private set

        /** Glassfin: the version (of an episode or film) playing now, which Audio Sync is kept for. */
        private var audioSyncKey: String? = null

        /** Glassfin: Audio Sync changed during this playback, by version (the preferences read here are a snapshot). */
        private val audioSyncChanged = mutableMapOf<String, Int>()

        /** Glassfin: Audio Sync for this episode or film, from the Audio menu; applies at once and is kept for it. */
        fun setAudioSync(ms: Int) {
            AudioSync.offsetMs = ms
            val key = audioSyncKey ?: return
            Timber.i("Audio Sync for %s: %d ms", key, ms)
            audioSyncChanged[key] = ms
            viewModelScope.launchIO {
                userPreferencesService.updateAppPreferences { prefs ->
                    // Off is kept too, so it wins over a measured value
                    prefs.updatePlaybackOverrides { putAudioSyncMs(key, ms) }
                }
            }
        }

        /** Glassfin: the look picked during this playback (the preferences read here are a snapshot). */
        private var pickedSubtitleLook = SubtitleLook.CUSTOM

        private fun mpvSubtitleStyle() =
            preferences.appPreferences.interfacePreferences.subtitlesPreferences.withLook(pickedSubtitleLook)

        /** Glassfin: the subtitles' look, from the Subtitles menu; applies at once and is kept for everything. */
        fun setSubtitleLook(look: SubtitleLook) {
            pickedSubtitleLook = look
            if (currentPlayer.value?.backend == PlayerBackend.MPV) {
                updateDensity(Density(context.resources.displayMetrics.density))
            }
            viewModelScope.launchIO {
                userPreferencesService.updateAppPreferences { it.withSubtitleLook(look) }
            }
        }

        /** Glassfin: starts a version with the Audio Sync picked for it here, else the measured one, else none. */
        private fun startAudioSync(id: String) {
            val key = AudioSyncService.keyOf(id)
            audioSyncKey = key
            val picked =
                audioSyncChanged[key]
                    ?: preferences.appPreferences.playbackPreferences.overrides.audioSyncMsMap[key]
            AudioSync.offsetMs = picked ?: 0
            if (picked != null) return
            val userId = serverRepository.currentUser?.id ?: return
            // Alongside the start, so a slow answer never holds the film up
            viewModelScope.launchIO {
                val ms = audioSyncService.measuredMs(userId, key) ?: return@launchIO
                if (audioSyncKey == key && key !in audioSyncChanged) {
                    Timber.i("Audio Sync for %s: %d ms, as measured", key, ms)
                    AudioSync.offsetMs = ms
                }
            }
        }

        /** Glassfin: tvOS's "Enhance Dialogue", from the Audio menu; applies at once and is kept. */
        fun setEnhanceDialogue(on: Boolean) {
            InAppStereoMix.enhanceDialogue = on
            if (currentPlayer.value?.backend == PlayerBackend.MPV) MpvStereoMix.refresh()
            viewModelScope.launchIO {
                userPreferencesService.updateAppPreferences { prefs ->
                    prefs.updatePlaybackOverrides { plainStereoMix = !on }
                }
            }
        }
        internal var forceTranscoding: Boolean = false
        private var activityListener: TrackActivityPlaybackListener? = null
        private var trackChangeListener: TracksChangedListener? = null
        private val jobs = mutableListOf<Job>()
        private var subscribeJob: Job? = null

        /** Glassfin: whether the player is playing now, for work held back until playback is under way. */
        private val playingNow = MutableStateFlow(false)

        /** Glassfin: PlaybackInfo answers asked for ahead of need (see [PlaybackInfoCache]). */
        private val playbackInfoCache = PlaybackInfoCache()
        private var nextPrefetchItemId: UUID? = null
        private var nextPrefetchAtMs = 0L
        private var trickplayWarmJob: Job? = null

        /** Glassfin: the TV's player, built while the item is fetched (see init); createPlayer waits for it. */
        @Volatile
        private var earlyPlayer: Deferred<Unit>? = null

        /** Glassfin: adds what comes next to the queue; it waits for playback to be under way unless needed sooner. */
        @Volatile
        private var upNextBuild: Deferred<Unit>? = null

        /** Glassfin: the player already let go of, so leaving twice doesn't release it twice. */
        private var releasedPlayer: Player? = null

        /** Glassfin: when the current item was asked for, for the start-up timings in the log; 0 once it shows. */
        @Volatile
        private var startedAtMs = 0L

        /** Glassfin: logs how long after the item was asked for a step of its start finished. */
        private fun logStart(step: String) {
            val startedAt = startedAtMs
            if (startedAt != 0L) Timber.i("Start: %s at %d ms", step, SystemClock.elapsedRealtime() - startedAt)
        }

        private val isPlaylist = destination is Destination.PlaybackList

        val subtitleSearchState = MutableStateFlow(SubtitleSearchState())

        val currentUserDto = serverRepository.currentUserDtoFlow

        @VisibleForTesting
        val initJob: Job

        init {
            initJob =
                viewModelScope.launchIO {
                    addCloseable {
                        screensaverService.keepScreenOn(false)
                        disconnectPlayer()
                    }
                    init()
                }
        }

        /**
         * Lets go of the player: stops reporting (the stop report carries the position), then
         * stops and releases it, see [releasePlayer]. Main thread only; a second call does nothing.
         */
        private fun disconnectPlayer() {
            trickplayWarmJob?.cancel()
            if (this@PlaybackViewModel::player.isInitialized && releasedPlayer !== player) {
                val player = player
                releasedPlayer = player
                player.removeListener(this@PlaybackViewModel)
                (player as? ExoPlayer)?.removeAnalyticsListener(this@PlaybackViewModel)

                this@PlaybackViewModel.activityListener?.let {
                    it.release()
                    player.removeListener(it)
                }
                this@PlaybackViewModel.trackChangeListener?.let {
                    player.removeListener(it)
                }
                playingNow.value = false
                releasePlayer(
                    player = player,
                    assHandler = currentPlayer.value?.takeIf { it.player === player }?.assHandler,
                    mediaSession = mediaSession,
                )
                mediaSession = null
            }
            jobs.forEach { it.cancel() }
        }

        /** The backend asked for: MPV for an item the TV's player failed on, else the page's or the setting's. */
        private fun requestedBackend(itemId: UUID?): PlayerBackend =
            PlayerBackend.MPV.takeIf { itemId != null && itemId == mpvFallbackItemId }
                ?: (destination as? Destination.Playback)?.backend
                ?: preferences.appPreferences.playbackPreferences.playerBackend

        /** The backend that plays an item, see [requestedBackend]. */
        private fun resolveBackend(
            isHdr: Boolean,
            is4k: Boolean,
            itemId: UUID?,
        ): PlayerBackend {
            val softwareDecoding =
                !preferences.appPreferences.playbackPreferences.mpvOptions.enableHardwareDecoding
            return when (requestedBackend(itemId)) {
                PlayerBackend.UNRECOGNIZED,
                PlayerBackend.EXO_PLAYER,
                -> PlayerBackend.EXO_PLAYER

                PlayerBackend.MPV -> PlayerBackend.MPV

                PlayerBackend.PREFER_MPV -> if (isHdr || (is4k && softwareDecoding)) PlayerBackend.EXO_PLAYER else PlayerBackend.MPV

                PlayerBackend.EXTERNAL_PLAYER -> throw IllegalStateException("Cannot use this for external playback")
            }
        }

        private suspend fun createPlayer(
            isHdr: Boolean,
            is4k: Boolean,
            itemId: UUID? = null,
        ) {
            val playerBackend = resolveBackend(isHdr, is4k, itemId)
            // Glassfin: a player still being built ahead is finished first, so there is only ever one
            earlyPlayer?.let {
                earlyPlayer = null
                it.await()
            }
            ensurePlayer(playerBackend)
        }

        /** Builds a player for [playerBackend], unless the one there already is one. */
        private suspend fun ensurePlayer(playerBackend: PlayerBackend) {
            Timber.d("Selected backend: %s", playerBackend)
            val overrides = preferences.appPreferences.playbackPreferences.overrides
            stereoMixActive =
                when (playerBackend) {
                    PlayerBackend.MPV -> overrides.downmixStereo && !overrides.serverStereoMix
                    else -> InAppStereoMix.isActive(overrides)
                }
            if (currentPlayer.value?.backend != playerBackend) {
                Timber.i("Switching player backend to %s", playerBackend)
                withContext(WholphinDispatchers.Main) {
                    disconnectPlayer()
                }

                val playerCreation =
                    playerFactory.createVideoPlayer(
                        playerBackend,
                        preferences.appPreferences,
                    )
                this.player = playerCreation.player
                currentPlayer.update {
                    PlayerInstance(playerCreation.player, playerBackend, playerCreation.assHandler)
                }
                configurePlayer()
                logStart("player created")
            }
        }

        private fun configurePlayer() {
            player.addListener(this)
            (player as? ExoPlayer)?.addAnalyticsListener(this)
            subscribeToWebSocket()
            jobs.add(listenForTranscodeReason())
            val sessionPlayer =
                MediaSessionPlayer(
                    player,
                    preferences.appPreferences.playbackPreferences,
                )
            mediaSession = playerFactory.createMediaSession(sessionPlayer)
        }

        /**
         * Initialize from the UI to start playback
         */
        private suspend fun init() {
            val startedAt = SystemClock.elapsedRealtime()
            startedAtMs = startedAt
            musicService.stop()
            this.preferences = userPreferencesService.getCurrent()
            val maxBitrate =
                preferences.appPreferences.playbackPreferences.maxBitrate
                    .takeIf { it > 0 } ?: AppPreference.DEFAULT_BITRATE
            _state.update {
                it.copy(
                    nextUp = null,
                    maxBitrate = maxBitrate,
                )
            }
            if (preferences.appPreferences.playbackPreferences.refreshRateSwitching) {
                addCloseable { refreshRateService.resetRefreshRate() }
            }
            controllerViewState.hideMilliseconds =
                preferences.appPreferences.playbackPreferences.controllerTimeoutMs
            this.forceTranscoding =
                (destination as? Destination.Playback)?.forceTranscoding ?: false
            val positionMs: Long
            val forceTranscoding: Boolean

            val itemId =
                when (val d = destination) {
                    is Destination.Playback -> {
                        positionMs = d.positionMs
                        forceTranscoding = d.forceTranscoding
                        d.itemId
                    }

                    is Destination.PlaybackList -> {
                        positionMs = 0
                        forceTranscoding = false
                        d.itemId
                    }

                    else -> {
                        throw IllegalArgumentException("Destination not supported: $destination")
                    }
                }
            this.itemId = itemId
            val cinemaMode = preferences.appPreferences.playbackPreferences.cinemaMode
            // Glassfin: while the item is fetched, the TV's player is built (it doesn't depend on
            // the item; MPV, or the TV's player only for HDR or 4K, has to wait for it) and a
            // film's intros are asked for. The player is waited for only once the server has
            // been asked how to play the item (see play()).
            if (mpvFallbackItemId == null &&
                requestedBackend(itemId).let { it == PlayerBackend.EXO_PLAYER || it == PlayerBackend.UNRECOGNIZED }
            ) {
                earlyPlayer = viewModelScope.async(WholphinDispatchers.IO) { ensurePlayer(PlayerBackend.EXO_PLAYER) }
            }
            val speculativeIntros =
                if (destination is Destination.Playback && positionMs == 0L && cinemaMode) {
                    viewModelScope.async(WholphinDispatchers.IO) { fetchIntros(itemId) }
                } else {
                    null
                }
            val queriedItem = api.userLibraryApi.getItem(itemId).content
            logStart("getItem")
            // Intros asked for a series or collection are no use: those of its first item are
            if (!queriedItem.type.playable) speculativeIntros?.cancel()
            val playlistItem =
                if (queriedItem.type.playable) {
                    PlaylistItem.Media(BaseItem(queriedItem, false))
                } else {
                    val playlistResult =
                        if (destination is Destination.PlaybackList) {
                            playlistCreator.createFrom(
                                item = queriedItem,
                                startIndex = destination.startIndex ?: 0,
                                sortAndDirection = destination.sortAndDirection,
                                shuffled = destination.shuffle,
                                recursive = destination.recursive,
                                filter = destination.filter,
                            )
                        } else {
                            val shuffled =
                                if (destination is Destination.Playback) {
                                    destination.shuffle
                                } else {
                                    false
                                }
                            // Try to create a playlist
                            playlistCreator.createFrom(
                                item = queriedItem,
                                recursive = true,
                                shuffled = shuffled,
                            )
                        }
                    when (val r = playlistResult) {
                        is PlaylistCreationResult.Error -> {
                            _state.update { it.copy(loading = LoadingState.Error(r.message, r.ex)) }
                            return
                        }

                        is PlaylistCreationResult.Success -> {
                            if (r.playlist.items.isEmpty()) {
                                showToast(context, "Playlist is empty", Toast.LENGTH_SHORT)
                                navigationManager.goBack()
                                return
                            }
                            _state.update {
                                it.copy(playlist = r.playlist)
                            }
                            r.playlist.items.first()
                        }
                    }
                }

            viewModelScope.launch(ExceptionHandler()) { controllerViewState.observe() }

            val intros =
                // If not resuming playback & cinema mode is enabled, get potential intros
                if (positionMs == 0L && cinemaMode) {
                    if (speculativeIntros != null && queriedItem.type.playable) {
                        speculativeIntros.await()
                    } else {
                        fetchIntros(playlistItem.id)
                    }
                } else {
                    emptyList()
                }
            val firstItem =
                if (intros.isNotEmpty()) {
                    Timber.v("Got %s intros", intros.size)
                    _state.update {
                        it.copy(playlist = Playlist(intros + it.playlist.items))
                    }
                    intros.first()
                } else {
                    playlistItem
                }

            // Glassfin: what comes next (up to a series' next 100 episodes, with all their
            // streams) is a big answer to fetch and read, so it waits until playback has been
            // under way for a moment rather than competing with its start. Anything that needs
            // it sooner (the end of a short intro, a skip to the next item) builds it at once.
            val upNext =
                if (!isPlaylist) {
                    viewModelScope.async(WholphinDispatchers.IO, start = CoroutineStart.LAZY) { addUpNext(queriedItem) }
                } else {
                    null
                }
            upNextBuild = upNext

            val played =
                play(
                    firstItem,
                    positionMs,
                    forceTranscoding,
                    startedAt,
                )
            if (!played) {
                playNextUp()
            }

            if (upNext != null) {
                viewModelScope.launchIO {
                    playingNow.first { it }
                    delay(UP_NEXT_DELAY_MS)
                    upNext.start()
                }
            }
            // Glassfin: the next item is got ready while Up Next shows
            viewModelScope.launchDefault {
                state
                    .map { it.nextUp }
                    .distinctUntilChanged()
                    .filterNotNull()
                    .collect { prefetchNext(it) }
            }
        }

        /** Glassfin: adds what comes after [item] (a series' next episodes, a film's other parts) to the queue. */
        private suspend fun addUpNext(item: BaseItemDto) {
            try {
                val result = playlistCreator.createFrom(item)
                if (result is PlaylistCreationResult.Success && result.playlist.items.isNotEmpty()) {
                    _state.update {
                        it.copy(
                            playlist = Playlist(it.playlist.items + result.playlist.items),
                        )
                    }
                }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't get what comes next for %s", item.id)
            }
        }

        /** Glassfin: waits for the queue of what comes next, building it now if playback hasn't got that far. */
        private suspend fun awaitUpNext() {
            upNextBuild?.await()
        }

        /** An item's intros (Cinema Mode). They are optional, so if the server can't say, there are none. */
        private suspend fun fetchIntros(itemId: UUID): List<PlaylistItem.Intro> =
            try {
                api.userLibraryApi
                    .getIntros(
                        itemId = itemId,
                        userId = serverRepository.currentUser?.id,
                    ).content.items
                    .map {
                        PlaylistItem.Intro(BaseItem(it))
                    }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.w(ex, "Couldn't get intros for %s", itemId)
                emptyList()
            }

        internal fun updateCurrentPlayback(block: (CurrentPlayback?) -> CurrentPlayback?) {
            _state.update {
                it.copy(currentPlayback = block.invoke(it.currentPlayback))
            }
        }

        /**
         * Play an item
         *
         * @param playlistItem the item to play
         * @param positionMs the starting playback position in milliseconds
         * @param forceTranscoding whether the user has requested to force playback via transcoding
         * @param startedAt when the item was asked for, for the start-up timings in the log
         * @return false if the item can't be played at all and should be skipped; a failure to
         * load it shows the error page instead
         */
        private suspend fun play(
            playlistItem: PlaylistItem,
            positionMs: Long,
            forceTranscoding: Boolean = this.forceTranscoding,
            startedAt: Long = SystemClock.elapsedRealtime(),
        ): Boolean =
            withContext(WholphinDispatchers.IO) {
                startedAtMs = startedAt
                val item =
                    when (playlistItem) {
                        is PlaylistItem.Intro -> playlistItem.item
                        is PlaylistItem.Media -> playlistItem.item
                    }

                Timber.i("Playing ${item.id}")

                // New item, so we can clear the media segment tracker & subtitle cues
                resetSegmentState()
                trickplayWarmJob?.cancel()
                _state.update { it.copy(subtitleCues = emptyList()) }

                viewModelScope.launchIO {
                    // Starting playback, so want to invalidate the last played timestamp for this item
                    datePlayedService.invalidate(item)
                }

                if (item.type !in supportItemKinds) {
                    showToast(
                        context,
                        "Unsupported type '${item.type}', skipping...",
                        Toast.LENGTH_SHORT,
                    )
                    return@withContext false
                }
                this@PlaybackViewModel.currentItem = playlistItem
                this@PlaybackViewModel.itemId = item.id

                val isLiveTv = item.type == BaseItemKind.TV_CHANNEL
                // Glassfin: the item as fetched afresh while Up Next showed, if it was, so its
                // streams are current and match what the server was asked then
                val base = (if (isLiveTv) null else playbackInfoCache.freshItem(item.id)) ?: item.data

                val choice = chooseStreams(base, isLiveTv)
                val itemPlayback = choice.itemPlayback
                val mediaSource = choice.mediaSource
                val videoStream = choice.videoStream
                val audioIndex = choice.audioIndex
                val subtitleIndex = choice.subtitleIndex
                startAudioSync(mediaSource?.id ?: item.id.toString())

                if (mediaSource == null && !isLiveTv) {
                    showToast(
                        context,
                        "Item has no media sources, skipping...",
                        Toast.LENGTH_SHORT,
                    )
                    return@withContext false
                }

                // Glassfin: the server is asked how to play the item while its player is built;
                // changeStreams then takes that answer
                val playbackInfoKey =
                    PlaybackInfoKey(
                        itemId = item.id,
                        sourceId = mediaSource?.id,
                        audioIndex = audioIndex,
                        subtitleIndex = subtitleIndex,
                        maxBitrate = state.value.maxBitrate,
                        backend = resolveBackend(videoStream?.hdr == true, videoStream?.is4k == true, item.id),
                        enableDirectPlay = !forceTranscoding,
                        enableDirectStream = !forceTranscoding,
                    )
                if (!playbackInfoCache.contains(playbackInfoKey)) prefetchPlaybackInfo(playbackInfoKey)

                // Create the correct player for the media
                createPlayer(videoStream?.hdr == true, videoStream?.is4k == true, item.id)

                val subtitleStreams = mediaSource?.let { getSubtitleStreams(mediaSource) }.orEmpty()
                val audioStreams = mediaSource?.let { getAudioStreams(mediaSource) }.orEmpty()
                Timber.d(
                    "Selected mediaSource=%s, audioIndex=%s, subtitleIndex=%s",
                    mediaSource?.id,
                    audioIndex,
                    subtitleIndex,
                )

                val trickPlayInfo =
                    mediaSource?.id?.let { sourceId ->
                        base.trickplay
                            ?.get(sourceId)
                            ?.values
                            ?.let(::pickTrickplayWidth)
                    }

                val chapters = Chapter.fromDto(base)
                _state.update {
                    it.copy(
                        currentItemPlayback = itemPlayback,
                        currentPlayback = null,
                    )
                }
                updateCurrentMedia {
                    CurrentMediaInfo(
                        sourceId = mediaSource?.id,
                        videoStream = videoStream,
                        audioStreams = audioStreams,
                        subtitleStreams = subtitleStreams,
                        chapters = chapters,
                        trickPlayInfo = trickPlayInfo,
                    )
                }
                val loaded =
                    playLoaded {
                        changeStreams(
                            item = item,
                            audioIndex = audioIndex,
                            subtitleIndex = subtitleIndex,
                            positionMs = if (positionMs > 0) positionMs else C.TIME_UNSET,
                            sourceId = mediaSource?.id,
                            enableDirectPlay = !forceTranscoding,
                            enableDirectStream = !forceTranscoding,
                        )
                    }
                if (loaded) {
                    logStart("prepare")
                    listenForSegments(item.id)
                    if (trickPlayInfo != null) {
                        warmTrickplayLater(
                            itemId = item.id,
                            info = trickPlayInfo,
                            durationMs = (mediaSource?.runTimeTicks ?: base.runTimeTicks)?.ticks?.inWholeMilliseconds ?: 0L,
                            mediaSourceId = mediaSource?.id?.toUUIDOrNull(),
                        )
                    }
                }
                return@withContext true
            }

        /** What play() chose for an item: its source and streams, and the saved choices they came from. */
        private class StreamChoice(
            val itemPlayback: ItemPlayback?,
            val mediaSource: MediaSourceInfo?,
            val videoStream: SimpleVideoStream?,
            val audioIndex: Int?,
            val subtitleIndex: Int?,
        )

        /** Chooses the source and the audio and subtitle streams to play [base] with. */
        private suspend fun chooseStreams(
            base: BaseItemDto,
            isLiveTv: Boolean,
        ): StreamChoice {
            // Use the provided playback parameters or else check if the database has some
            val itemPlayback =
                serverRepository.currentUser?.let { user ->
                    itemPlaybackDao.getItem(user, base.id)?.let {
                        Timber.v("Fetched itemPlayback from DB: %s", it)
                        if (it.sourceId != null) {
                            it
                        } else {
                            null
                        }
                    }
                }
            val mediaSource =
                if (!isLiveTv) {
                    streamChoiceService.chooseSource(base, itemPlayback)
                } else {
                    null
                }

            val audioStc =
                streamChoiceService.getSeriesTrackChoices(
                    base,
                    SeriesTrackChoiceType.AUDIO,
                )
            val subtitleStc =
                streamChoiceService.getSeriesTrackChoices(
                    base,
                    SeriesTrackChoiceType.SUBTITLE,
                )

            val videoStream =
                mediaSource
                    ?.mediaStreams
                    ?.firstOrNull { it.type == MediaStreamType.VIDEO }
                    ?.let {
                        val isHdr =
                            it.videoRange == VideoRange.HDR ||
                                (it.videoRangeType != VideoRangeType.SDR && it.videoRangeType != VideoRangeType.UNKNOWN)
                        // Often times 4k movies have a wider aspect ratio so the height is lower even though the width is still 3840
                        val is4k = (it.width ?: 0) > 2560 || (it.height ?: 0) > 1440
                        SimpleVideoStream(it.index, isHdr, is4k)
                    }

            val audioResult =
                mediaSource?.let {
                    streamChoiceService
                        .chooseAudioStream(
                            source = mediaSource,
                            item = base,
                            itemPlayback = itemPlayback,
                            stc = audioStc,
                            prefs = preferences,
                        )
                }

            val subtitleIndex =
                mediaSource?.let {
                    streamChoiceService
                        .chooseSubtitleStream(
                            item = base,
                            source = mediaSource,
                            audioStream = audioResult?.stream,
                            itemPlayback = itemPlayback,
                            stc = subtitleStc,
                            prefs = preferences,
                        )?.stream
                        ?.index
                }
            return StreamChoice(itemPlayback, mediaSource, videoStream, audioResult?.stream?.index, subtitleIndex)
        }

        /**
         * Glassfin: plays what [load] (a [changeStreams] call) set up. If it couldn't set anything
         * up, the error page shows instead and nothing is started.
         *
         * @return whether it loaded
         */
        private suspend fun playLoaded(load: suspend () -> Boolean): Boolean {
            val loaded =
                try {
                    load()
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.e(ex, "Couldn't load the stream")
                    showPlaybackError(LoadingState.Error("Unable to start playback", ex))
                    false
                }
            if (loaded) {
                onMain {
                    // A player let go of while this loaded (the page was left or the app sent to
                    // the background) stays stopped until its delayed release, rather than
                    // starting to play with nobody watching
                    if (releasedPlayer !== player) {
                        player.prepare()
                        player.play()
                    } else {
                        Timber.i("Not starting: the player was let go of while the item loaded")
                    }
                }
            }
            return loaded
        }

        /** Glassfin: shows [error] in place of the player, and stops the player so nothing plays behind it. */
        private suspend fun showPlaybackError(error: LoadingState.Error) {
            _state.update { it.copy(loading = error) }
            onMain {
                if (this@PlaybackViewModel::player.isInitialized) player.stop()
            }
        }

        /** Glassfin: asks the server how to play [key] ahead of need (see [PlaybackInfoCache]). */
        private fun prefetchPlaybackInfo(
            key: PlaybackInfoKey,
            item: BaseItemDto? = null,
        ) {
            playbackInfoCache.put(key, viewModelScope.async(WholphinDispatchers.IO) { fetchPlaybackInfo(key) }, item)
        }

        /** Asks the server how to play an item, with what [key] holds. */
        private suspend fun fetchPlaybackInfo(key: PlaybackInfoKey): PlaybackInfoResponse =
            api.mediaInfoApi
                .getPostedPlaybackInfo(
                    key.itemId,
                    PlaybackInfoDto(
                        startTimeTicks = null,
                        deviceProfile =
                            if (key.backend == PlayerBackend.EXO_PLAYER) {
                                deviceProfileService.getOrCreateDeviceProfile(
                                    preferences.appPreferences,
                                    serverRepository.currentServer?.serverVersion,
                                )
                            } else {
                                mpvDeviceProfile
                            },
                        maxAudioChannels = null,
                        audioStreamIndex = key.audioIndex,
                        subtitleStreamIndex = key.subtitleIndex,
                        mediaSourceId = key.sourceId,
                        alwaysBurnInSubtitleWhenTranscoding = false,
                        maxStreamingBitrate = key.maxBitrate.toInt(),
                        enableDirectPlay = key.enableDirectPlay,
                        enableDirectStream = key.enableDirectStream,
                        allowVideoStreamCopy = key.enableDirectStream,
                        allowAudioStreamCopy = key.enableDirectStream,
                        enableTranscoding = true,
                        autoOpenLiveStream = true,
                    ),
                ).content

        /** Glassfin: the answer asked for ahead for exactly [key], if there is a good one. */
        private suspend fun takePrefetchedPlaybackInfo(key: PlaybackInfoKey): PlaybackInfoResponse? {
            val answer = playbackInfoCache.take(key) ?: return null
            return try {
                answer.await().takeIf { it.errorCode == null }?.also {
                    Timber.i("PlaybackInfo for %s was asked for ahead", key.itemId)
                }
            } catch (ex: CancellationException) {
                // The answer was dropped; asking again is fine unless this was cancelled itself
                currentCoroutineContext().ensureActive()
                null
            } catch (ex: Exception) {
                Timber.w(ex, "PlaybackInfo asked for ahead failed, asking again")
                null
            }
        }

        /**
         * Glassfin: when Up Next shows or the end credits start, the next item is fetched afresh and
         * the server asked how to play it, so it starts sooner. play() uses both when its choice of
         * streams comes out the same; a later call for the same item within a while does nothing.
         */
        @Synchronized
        private fun prefetchNext(next: BaseItem) {
            if (next.type == BaseItemKind.TV_CHANNEL || next.type !in supportItemKinds) return
            val now = SystemClock.elapsedRealtime()
            if (next.id == nextPrefetchItemId && now - nextPrefetchAtMs < NEXT_PREFETCH_REPEAT_MS) return
            nextPrefetchItemId = next.id
            nextPrefetchAtMs = now
            viewModelScope.launchIO {
                try {
                    val fresh = api.userLibraryApi.getItem(next.id).content
                    val choice = chooseStreams(fresh, isLiveTv = false)
                    val source = choice.mediaSource ?: return@launchIO
                    val key =
                        PlaybackInfoKey(
                            itemId = fresh.id,
                            sourceId = source.id,
                            audioIndex = choice.audioIndex,
                            subtitleIndex = choice.subtitleIndex,
                            maxBitrate = state.value.maxBitrate,
                            backend = resolveBackend(choice.videoStream?.hdr == true, choice.videoStream?.is4k == true, fresh.id),
                            enableDirectPlay = !forceTranscoding,
                            enableDirectStream = !forceTranscoding,
                        )
                    Timber.i("Getting the next item ready: %s", fresh.id)
                    prefetchPlaybackInfo(key, fresh)
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Couldn't get the next item ready: %s", next.id)
                }
            }
        }

        /** Glassfin: waits until the player has been playing for [ms] in all; pauses don't count. */
        private suspend fun awaitPlayingFor(ms: Long) {
            var played = 0L
            while (played < ms) {
                playingNow.first { it }
                delay(PLAY_CHECK_MS)
                if (playingNow.value) played += PLAY_CHECK_MS
            }
        }

        /**
         * Glassfin: once the item has played for a while, its trickplay sheets are fetched into the
         * image disk cache, one at a time and outward from where it is playing, so the seek preview
         * loads them from disk. Nothing is decoded or kept in memory here; the memory cache has to
         * stay off, or the empty result would be cached in place of the sheet.
         */
        private fun warmTrickplayLater(
            itemId: UUID,
            info: TrickplayInfo,
            durationMs: Long,
            mediaSourceId: UUID?,
        ) {
            trickplayWarmJob?.cancel()
            trickplayWarmJob =
                viewModelScope.launchIO {
                    awaitPlayingFor(TRICKPLAY_WARM_AFTER_MS)
                    val imageLoader = context.imageLoader
                    if (imageLoader.diskCache == null) return@launchIO
                    val count = trickplaySheetCount(info, durationMs)
                    val current = trickplaySheetIndex(info, onMain { player.currentPosition })
                    sheetsOutwardFrom(current, count).forEach { index ->
                        imageLoader.execute(
                            ImageRequest
                                .Builder(context)
                                .data(api.trickplayApi.getTrickplayTileImageUrl(itemId, info.width, index, mediaSourceId))
                                .memoryCachePolicy(CachePolicy.DISABLED)
                                .decoderFactory(BlackholeDecoder.Factory())
                                .build(),
                        )
                    }
                    Timber.d("Trickplay: %s sheets in the disk cache for %s", count, itemId)
                }
        }

        /**
         * Change which streams (ie audio or subtitle) are active
         *
         * @return true if the new streams are set up: switched in place, or a new media item set.
         * When the server can't offer anything to play, the error page shows and this is false.
         */
        @OptIn(UnstableApi::class)
        internal suspend fun changeStreams(
            item: BaseItem,
            sourceId: String?,
            audioIndex: Int?,
            subtitleIndex: Int?,
            positionMs: Long = 0,
            enableDirectPlay: Boolean = !this.forceTranscoding,
            enableDirectStream: Boolean = !this.forceTranscoding,
            maxBitrate: Long = this.state.value.maxBitrate,
        ): Boolean =
            withContext(WholphinDispatchers.IO) {
                val itemId = item.id

                trackChangeListener?.let { onMain { player.removeListener(it) } }
                trackChangeListener = null
                onMain { endCatchUpSubtitles(restore = false) }

                state.value.currentPlayback?.let { currentPlayback ->
                    if (currentPlayback.item.id == item.id &&
                        currentPlayback.playMethod == PlayMethod.DIRECT_PLAY &&
                        enableDirectPlay &&
                        state.value.maxBitrate == maxBitrate
                    ) {
                        val wasSuccessful =
                            changeStreamsDirectPlay(
                                currentPlayback = currentPlayback,
                                audioIndex = audioIndex,
                                subtitleIndex = subtitleIndex,
                            )
                        if (wasSuccessful) return@withContext true
                    }
                }

                Timber.i(
                    "changeStreams (%s): audioIndex=%s, subtitleIndex=%s, enableDirectPlay=%s, enableDirectStream=%s, positionMs=%s, maxBitrate=%s",
                    itemId,
                    audioIndex,
                    subtitleIndex,
                    enableDirectPlay,
                    enableDirectStream,
                    positionMs,
                    maxBitrate,
                )
                _state.update { it.copy(maxBitrate = maxBitrate) }

                val playbackInfoKey =
                    PlaybackInfoKey(
                        itemId = itemId,
                        sourceId = sourceId,
                        audioIndex = audioIndex,
                        subtitleIndex = subtitleIndex,
                        maxBitrate = maxBitrate,
                        backend = currentPlayer.value!!.backend,
                        enableDirectPlay = enableDirectPlay,
                        enableDirectStream = enableDirectStream,
                    )
                val response = takePrefetchedPlaybackInfo(playbackInfoKey) ?: fetchPlaybackInfo(playbackInfoKey)
                logStart("PlaybackInfo")
                if (response.errorCode != null) {
                    Timber.e("Error in PostedPlaybackInfo: %s", response.errorCode)
                    showPlaybackError(LoadingState.Error(response.errorCode?.serialName))
                    return@withContext false
                }
                val source = response.mediaSources.firstOrNull()
                if (source == null) {
                    Timber.e("PostedPlaybackInfo has no media source for %s", itemId)
                    showPlaybackError(LoadingState.Error("The server has nothing to play for this item"))
                    return@withContext false
                }
                val mediaUrl =
                    if (source.supportsDirectPlay) {
                        if (source.isRemote && source.path.isNotNullOrBlank()) {
                            Timber.i("Playback is remote for source: %s", source.id)
                            source.path
                        } else {
                            api.videosApi.getVideoStreamUrl(
                                itemId = itemId,
                                mediaSourceId = source.id,
                                liveStreamId = source.liveStreamId,
                                static = true,
                                tag = source.eTag,
                                playSessionId = response.playSessionId,
                            )
                        }
                    } else if (source.supportsDirectStream) {
                        source.transcodingUrl?.let(api::createUrl)
                    } else {
                        source.transcodingUrl?.let(api::createUrl)
                    }
                if (mediaUrl.isNullOrBlank()) {
                    showPlaybackError(
                        LoadingState.Error(
                            "Unable to get media URL from the server. Do you have permission to view and/or transcode?",
                        ),
                    )
                    return@withContext false
                }
                val transcodeType =
                    when {
//                        playerBackend == PlayerBackend.MPV -> PlayMethod.DIRECT_PLAY
                        source.supportsDirectPlay -> PlayMethod.DIRECT_PLAY

                        source.supportsDirectStream -> PlayMethod.DIRECT_STREAM

                        source.supportsTranscoding -> PlayMethod.TRANSCODE

                        else -> throw Exception("No supported playback method")
                    }
                Timber.i("Playback decision for $itemId: $transcodeType")

                val externalSubtitleCount = source.externalSubtitlesCount

                // Glassfin: ExoPlayer gets every sidecar subtitle up front (as the official
                // Jellyfin app does), so turning subtitles on, off or to another file is a track
                // switch, not a reload. MPV still gets only the chosen one.
                val allSidecars = currentPlayer.value!!.backend == PlayerBackend.EXO_PLAYER
                val externalSubtitles =
                    source.mediaStreams
                        .orEmpty()
                        .filter {
                            it.type == MediaStreamType.SUBTITLE &&
                                (it.deliveryMethod == SubtitleDeliveryMethod.EXTERNAL || it.isExternal) &&
                                (allSidecars || it.index == subtitleIndex)
                        }.mapNotNull {
                            it.deliveryUrl?.let { deliveryUrl ->
                                // Only the chosen one carries its flags; the app selects tracks itself
                                var flags = 0
                                if (it.index == subtitleIndex) {
                                    if (it.isForced) flags = flags.or(C.SELECTION_FLAG_FORCED)
                                    if (it.isDefault) flags = flags.or(C.SELECTION_FLAG_DEFAULT)
                                }
                                it.index to
                                    MediaItem.SubtitleConfiguration
                                        .Builder(
                                            api.createUrl(deliveryUrl).toUri(),
                                        ).setId("e:${it.index}")
                                        .setMimeType(subtitleMimeTypes[it.codec])
                                        .setLanguage(it.language)
                                        .setLabel(it.title)
                                        .setSelectionFlags(flags)
                                        .build()
                            }
                        }
                val externalSubtitle = externalSubtitles.firstOrNull { it.first == subtitleIndex }?.second

                Timber.v(
                    "subtitleIndex=$subtitleIndex, externalSubtitleCount=$externalSubtitleCount, externalSubtitle=$externalSubtitle, sidecars=${externalSubtitles.size}",
                )

                val mediaItem =
                    MediaItem
                        .Builder()
                        .setMediaId(itemId.toString())
                        .setMediaMetadata(
                            item.toMediaMetadata(
                                imageUrlService.getItemImageUrl(
                                    item,
                                    ImageType.PRIMARY,
                                    useSeriesForPrimary = true,
                                ),
                            ),
                        ).setUri(mediaUrl.toUri())
                        .setSubtitleConfigurations(externalSubtitles.map { it.second })
                        // Glassfin: lets the video renderer pick the Dolby Vision decoder for a streamed copy
                        .setTag(DolbyVisionHint.forSource(source, mediaUrl))
                        .apply {
                            when (source.container) {
                                Codec.Container.HLS -> setMimeType(MimeTypes.APPLICATION_M3U8)
                                Codec.Container.DASH -> setMimeType(MimeTypes.APPLICATION_MPD)
                            }
                        }.build()

                val playback =
                    CurrentPlayback(
                        item = item,
                        tracks = listOf(),
                        backend = currentPlayer.value!!.backend,
                        playMethod = transcodeType,
                        playSessionId = response.playSessionId,
                        liveStreamId = source.liveStreamId,
                        mediaSourceInfo = source,
                        audioIndex = audioIndex ?: TrackIndex.DISABLED,
                        subtitleIndex = subtitleIndex ?: TrackIndex.DISABLED,
                    )

                preferences.appPreferences.playbackPreferences.let { prefs ->
                    source.mediaStreams
                        ?.firstOrNull { it.type == MediaStreamType.VIDEO }
                        ?.let { stream ->
                            refreshRateService.changeRefreshRate(
                                stream = stream,
                                switchRefreshRate = prefs.refreshRateSwitching,
                                switchResolution = prefs.resolutionSwitching,
                            )
                        }
                }
                withContext(WholphinDispatchers.Main) {
                    // TODO, don't need to release & recreate when switching streams
                    this@PlaybackViewModel.activityListener?.let {
                        it.release()
                        player.removeListener(it)
                    }

                    val playbackItemState = PlaybackItemState(playback)
                    val activityListener =
                        TrackActivityPlaybackListener(
                            api = api,
                            player = player,
                            getState = { playbackItemState },
                        )
                    player.addListener(activityListener)
                    this@PlaybackViewModel.activityListener = activityListener

                    _state.update {
                        it.copy(
                            loading = LoadingState.Success,
                            currentPlayback = playback,
                        )
                    }
                    player.setMediaItem(
                        mediaItem,
                        positionMs,
                    )
                    val onFailure: () -> Unit = {
                        if (player is MpvPlayer && externalSubtitle != null) {
                            // MpvPlayer may change tracks more than once to add external subtitles
                            trackChangeListener?.let { player.addListener(it) }
                        } else {
                            viewModelScope.launchIO {
                                changeStreams(
                                    item = item,
                                    sourceId = sourceId,
                                    audioIndex = audioIndex,
                                    subtitleIndex = subtitleIndex,
                                    positionMs = positionMs,
                                    enableDirectPlay = false,
                                    enableDirectStream = true,
                                )
                            }
                        }
                    }
                    val onTracksChangedListener =
                        if (transcodeType == PlayMethod.DIRECT_PLAY && (audioIndex != null || subtitleIndex != null)) {
                            TracksChangedListener(
                                player = player,
                                audioIndex = audioIndex,
                                subtitleIndex = subtitleIndex,
                                source = source,
                                onFailure = onFailure,
                            )
                        } else if (externalSubtitles.isNotEmpty()) {
                            // Sidecars are loaded: make sure only the chosen one (or none) shows
                            TracksChangedListener(
                                player = player,
                                audioIndex = null, // Do not manually activate audio
                                subtitleIndex = subtitleIndex,
                                source = source,
                                onFailure = onFailure,
                            )
                        } else {
                            null
                        }
                    onTracksChangedListener?.let {
                        player.addListener(it)
                        this@PlaybackViewModel.trackChangeListener = it
                    }

                    if (subtitleIndex != null) {
                        viewModelScope.launchIO { loadSubtitleDelay() }
                    }
                }
                true
            }

        /**
         * If direct playing, can try to switch tracks without playback restarting. Sidecar
         * subtitles are all loaded with the film, so they switch the same way; one that isn't
         * there (MPV loads only the chosen one) falls back to reloading.
         */
        @OptIn(UnstableApi::class)
        private suspend fun changeStreamsDirectPlay(
            currentPlayback: CurrentPlayback,
            audioIndex: Int?,
            subtitleIndex: Int?,
        ): Boolean =
            withContext(WholphinDispatchers.IO) {
                Timber.v("changeStreams direct play")

                // TODO Better way to handle unsupported types in general is needed
                // This is a workaround for switching to a non AC3 track when the user wants audio transcoded to AC3
                if (preferences.appPreferences.experimentalPreferences.enabled { preferAc3Surround } && audioIndex != null) {
                    currentPlayback.mediaSourceInfo.mediaStreams
                        .orEmpty()
                        .firstOrNull { it.index == audioIndex }
                        ?.let {
                            if (it.channels.gt(2) && it.codec != Codec.Audio.AC3) {
                                // User wants to transcode audio into AC3
                                return@withContext false
                            }
                        }
                }

                val source = currentPlayback.mediaSourceInfo
                val result =
                    withContext(WholphinDispatchers.Main) {
                        TrackSelectionUtils.createTrackSelections(
                            onMain { player.trackSelectionParameters },
                            onMain { player.currentTracks },
                            audioIndex,
                            subtitleIndex,
                            source,
                        )
                    }
                if (result.bothSelected) {
                    onMain { player.trackSelectionParameters = result.trackSelectionParameters }
                    Timber.d("Changes tracks audio=$audioIndex, subtitle=$subtitleIndex")
                    _state.update {
                        it.copy(
                            currentPlayback =
                                (it.currentPlayback ?: currentPlayback).copy(
                                    tracks = checkForSupport(onMain { player.currentTracks }),
                                ),
                        )
                    }
                    loadSubtitleDelay()
                    return@withContext true
                }
                Timber.v("changeStreams direct play: couldn't switch in place (%s), reloading", result)
                return@withContext false
            }

        fun changeAudioStream(index: Int) {
            endCatchUpSubtitles(restore = false)
            viewModelScope.launchIO {
                val currentPlayback = state.value.currentPlayback
                if (currentPlayback != null) {
                    Timber.d("Changing audio track to %s", index)
                    saveTrackSelection(index, MediaStreamType.AUDIO)
                    _state.update {
                        it.copy(
                            currentPlayback = it.currentPlayback?.copy(audioIndex = index),
                        )
                    }

                    // Resolve ONLY_FORCED to actual track based on new audio language
                    val resolvedSubtitleIndex =
                        streamChoiceService.resolveSubtitleIndex(
                            source = currentPlayback.mediaSourceInfo,
                            audioStreamIndex = index,
                            item = currentItem.item.data,
                            subtitleIndex = currentPlayback.subtitleIndex,
                            prefs = preferences,
                        )

                    changeStreams(
                        item = currentItem.item,
                        sourceId = currentPlayback.mediaSourceInfo.id,
                        audioIndex = index,
                        subtitleIndex = resolvedSubtitleIndex,
                        positionMs = onMain { player.currentPosition },
                        enableDirectPlay = true,
                    )
                } else {
                    Timber.w("Trying to change audio, but currentPlayback is null")
                }
            }
        }

        fun changeSubtitleStream(index: Int): Job {
            endCatchUpSubtitles(restore = false)
            return viewModelScope.launchIO {
                val currentPlayback = state.value.currentPlayback
                if (currentPlayback != null) {
                    Timber.d("Changing subtitle track to %s", index)
                    saveTrackSelection(index, MediaStreamType.SUBTITLE)
                    _state.update {
                        it.copy(
                            currentPlayback = it.currentPlayback?.copy(subtitleIndex = index),
                        )
                    }

                    // Resolve ONLY_FORCED to actual track index for playback
                    val resolvedIndex =
                        streamChoiceService.resolveSubtitleIndex(
                            source = currentPlayback.mediaSourceInfo,
                            audioStreamIndex = currentPlayback.audioIndex,
                            item = currentItem.item.data,
                            subtitleIndex = index,
                            prefs = preferences,
                        )

                    changeStreams(
                        item = currentItem.item,
                        sourceId = currentPlayback.mediaSourceInfo.id,
                        audioIndex = currentPlayback.audioIndex,
                        subtitleIndex = resolvedIndex,
                        positionMs = onMain { player.currentPosition },
                        enableDirectPlay = true,
                    )
                } else {
                    Timber.w("Trying to change subtitle, but currentPlayback is null")
                }
            }
        }

        // Glassfin: the Apple TV's skip back with subtitles. Left (with the controls hidden) jumps
        // back, and if subtitles are off they come on while that bit replays, then go off again
        // once playback is back where Left was pressed. Pressing Left again extends it. Nothing
        // is saved as a track choice, and choosing a track by hand ends it.
        private var catchUpJob: Job? = null
        private var catchUpUntilMs = 0L
        private var catchUpRestore: TrackSelectionParameters? = null

        fun skipBackWithSubtitles(fromMs: Long) {
            val playback = state.value.currentPlayback ?: return
            if (player is MpvPlayer) return
            if (catchUpRestore == null) {
                // Subtitles the user has on stay as they are. Forced-only subtitles (signs and
                // foreign lines) count as off, as on Apple TV: they come back afterwards.
                if (playback.subtitleIndexEnabled && !forcedSubtitlesOnly(playback)) return
                val index = catchUpSubtitleIndex(playback) ?: return
                val result =
                    TrackSelectionUtils.createTrackSelections(
                        player.trackSelectionParameters,
                        player.currentTracks,
                        null,
                        index,
                        playback.mediaSourceInfo,
                    )
                if (!result.subtitleSelected) return
                catchUpRestore = player.trackSelectionParameters
                player.trackSelectionParameters = result.trackSelectionParameters
                _state.update { it.copy(catchUpSubtitles = true) }
                Timber.i("Skip back: subtitles (stream %s) until %s ms", index, fromMs)
                catchUpUntilMs = fromMs
            } else {
                catchUpUntilMs = maxOf(catchUpUntilMs, fromMs)
            }
            catchUpJob?.cancel()
            catchUpJob =
                viewModelScope.launch(WholphinDispatchers.Main) {
                    // In the seek-bar modes the jump lands a moment after the key: wait for it
                    val jumped = withTimeoutOrNull(5_000L) { while (player.currentPosition > catchUpUntilMs - 2_000L) delay(100) }
                    if (jumped != null) {
                        while (player.currentPosition < catchUpUntilMs) delay(250)
                    }
                    endCatchUpSubtitles(restore = true)
                }
        }

        private fun endCatchUpSubtitles(restore: Boolean) {
            catchUpJob?.cancel()
            catchUpJob = null
            val saved = catchUpRestore ?: return
            catchUpRestore = null
            if (restore) player.trackSelectionParameters = saved
            _state.update { it.copy(catchUpSubtitles = false) }
        }

        private fun forcedSubtitlesOnly(playback: CurrentPlayback): Boolean =
            playback.mediaSourceInfo.mediaStreams
                ?.firstOrNull { it.type == MediaStreamType.SUBTITLE && it.index == playback.subtitleIndex }
                ?.isForced == true

        /** The plain subtitles in the language that's wanted: no forced-only, no SDH if avoidable. */
        private fun catchUpSubtitleIndex(playback: CurrentPlayback): Int? {
            val streams = playback.mediaSourceInfo.mediaStreams.orEmpty()
            val audioLang = streams.firstOrNull { it.type == MediaStreamType.AUDIO && it.index == playback.audioIndex }?.language
            val wanted =
                listOfNotNull(
                    getPreferredLanguage(MediaStreamType.SUBTITLE, preferences, serverRepository.currentUserDto?.configuration),
                    audioLang,
                    java.util.Locale.getDefault().isO3Language,
                ).map { it.lowercase() }
            return streams
                .filter { it.type == MediaStreamType.SUBTITLE && !it.isForced && it.isTextSubtitleStream }
                .sortedWith(
                    compareBy<MediaStream>(
                        { s -> wanted.indexOf(s.language?.lowercase()).let { if (it < 0) Int.MAX_VALUE else it } },
                        { it.isHearingImpaired },
                        { !(it.deliveryMethod == SubtitleDeliveryMethod.EXTERNAL || it.isExternal) },
                        { it.index },
                    ),
                ).firstOrNull { s -> s.language?.lowercase() in wanted }
                ?.index
        }

        fun changeMaxBitrate(newMaxBitrate: Long) {
            viewModelScope.launchIO {
                val currentPlayback = state.value.currentPlayback
                if (currentPlayback != null) {
                    Timber.d("Changing bitrate to %s", newMaxBitrate)
                    changeStreams(
                        item = currentItem.item,
                        sourceId = currentPlayback.mediaSourceInfo.id,
                        audioIndex = currentPlayback.audioIndex,
                        subtitleIndex = currentPlayback.subtitleIndex,
                        positionMs = onMain { player.currentPosition },
                        enableDirectPlay = true,
                        maxBitrate = newMaxBitrate,
                    )
                } else {
                    Timber.w("Trying to change bitrate, but currentPlayback is null")
                }
            }
        }

        internal suspend fun saveTrackSelection(
            trackIndex: Int,
            type: MediaStreamType,
        ) {
            val itemPlayback =
                itemPlaybackRepository.saveTrackSelection(
                    item = currentItem.item,
                    itemPlayback = state.value.currentItemPlayback,
                    trackIndex = trackIndex,
                    type = type,
                )
            _state.update {
                it.copy(
                    currentItemPlayback = itemPlayback,
                )
            }
        }

        fun getTrickplayUrl(
            index: Int,
            trickPlayInfo: TrickplayInfo? = state.value.currentMediaInfo.trickPlayInfo,
            mediaSourceId: UUID? =
                state.value.currentPlayback
                    ?.mediaSourceInfo
                    ?.id
                    ?.toUUIDOrNull(),
        ): String? =
            trickPlayInfo?.let {
                val itemId = currentItem.id
                return api.trickplayApi.getTrickplayTileImageUrl(
                    itemId,
                    trickPlayInfo.width,
                    index,
                    mediaSourceId,
                )
            }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                // Glassfin: an item that never loaded hasn't ended: its error stays on screen
                if (state.value.loading !is LoadingState.Success || player.mediaItemCount == 0) {
                    Timber.w("Playback state is STATE_ENDED with nothing loaded, ignoring")
                    return
                }
                Timber.v("Playback state is STATE_ENDED")
                viewModelScope.launchDefault {
                    awaitUpNext()
                    when (val nextItem = state.value.nextItem()) {
                        is PlaylistItem.Intro -> {
                            Timber.v("Next item is intro, so playing immediately")
                            playNextUp()
                        }

                        is PlaylistItem.Media -> {
                            val prefs = preferences.appPreferences.playbackPreferences
                            when {
                                currentItem is PlaylistItem.Intro -> {
                                    Timber.v("Current item is intro, so playing next up immediately")
                                    playNextUp()
                                }

                                prefs.showNextUpWhen == ShowNextUpWhen.NEXT_UP_NEVER && !prefs.autoPlayNext -> {
                                    Timber.v("Never show or auto play next up, returning")
                                    navigationManager.goBack()
                                }

                                prefs.showNextUpWhen != ShowNextUpWhen.NEXT_UP_NEVER -> {
                                    Timber.v("Setting next up to ${nextItem.id}")
                                    _state.update { it.copy(nextUp = nextItem.item) }
                                }

                                else -> {
                                    controllerViewState.showControls()
                                }
                            }
                        }

                        null -> {
                            Timber.v("No next up")
                            navigationManager.goBack()
                        }
                    }
                }
            }
        }

        // Variables for tracking segment state
        @VisibleForTesting
        internal var segmentJob: Job? = null
        private val autoSkippedSegments = mutableSetOf<UUID>()
        private val outroShownSegments = mutableSetOf<UUID>()
        private val outroPrefetched = mutableSetOf<UUID>()

        /**
         * Cancels listening for segments and clears current segment state
         */
        private fun resetSegmentState() {
            segmentJob?.cancel()
            autoSkippedSegments.clear()
            outroShownSegments.clear()
            outroPrefetched.clear()
            _state.update { it.copy(currentSegment = null) }
        }

        /**
         * This sets up a coroutine to periodically check whether the current playback progress is within a media segment (intro, outro, etc)
         */
        private fun listenForSegments(itemId: UUID) {
            segmentJob?.cancel()
            segmentJob =
                viewModelScope.launchIO {
                    val prefs = preferences.appPreferences.playbackPreferences
                    val segments by api.mediaSegmentsApi.getItemSegments(itemId)
                    if (segments.items.isNotEmpty()) {
                        while (isActive) {
                            delay(500L)
                            val currentTicks =
                                onMain { player.currentPosition.milliseconds.inWholeTicks }
                            val currentSegment =
                                segments.items
                                    .firstOrNull {
                                        it.type != MediaSegmentType.UNKNOWN && currentTicks >= it.startTicks && currentTicks < it.endTicks
                                    }
                            if (currentSegment != null &&
                                currentSegment.itemId == this@PlaybackViewModel.itemId
                            ) {
                                if (currentSegment.id !=
                                    state.value.currentSegment
                                        ?.segment
                                        ?.id
                                ) {
                                    Timber.d(
                                        "Found media segment for %s: %s, %s",
                                        currentSegment.itemId,
                                        currentSegment.id,
                                        currentSegment.type,
                                    )
                                }
                                val state = state.value

                                // Glassfin: the end credits have started, so the next item is got ready
                                if (currentSegment.type == MediaSegmentType.OUTRO && outroPrefetched.add(currentSegment.id)) {
                                    (state.nextItem() as? PlaylistItem.Media)?.let { prefetchNext(it.item) }
                                }

                                if (currentSegment.type == MediaSegmentType.OUTRO &&
                                    prefs.showNextUpWhen == ShowNextUpWhen.DURING_CREDITS &&
                                    state.hasNext &&
                                    outroShownSegments.add(currentSegment.id)
                                ) {
                                    val nextItem = state.nextItem()
                                    if (nextItem is PlaylistItem.Media) {
                                        Timber.v("Setting next up during outro to ${nextItem?.id}")
                                        _state.update { it.copy(nextUp = nextItem.item) }
                                    }
                                } else {
                                    val behavior =
                                        when (currentSegment.type) {
                                            MediaSegmentType.COMMERCIAL -> prefs.skipCommercials
                                            MediaSegmentType.PREVIEW -> prefs.skipPreviews
                                            MediaSegmentType.RECAP -> prefs.skipRecaps
                                            MediaSegmentType.OUTRO -> prefs.skipOutros
                                            MediaSegmentType.INTRO -> prefs.skipIntros
                                            MediaSegmentType.UNKNOWN -> SkipSegmentBehavior.IGNORE
                                        }
                                    withContext(WholphinDispatchers.Main) {
                                        val newSegment =
                                            when (behavior) {
                                                SkipSegmentBehavior.AUTO_SKIP -> {
                                                    if (autoSkippedSegments.add(currentSegment.id)) {
                                                        onMain { player.seekTo(currentSegment.endTicks.ticks.inWholeMilliseconds + 1) }
                                                    }
                                                    MediaSegmentState(currentSegment, true)
                                                }

                                                SkipSegmentBehavior.ASK_TO_SKIP -> {
                                                    MediaSegmentState(
                                                        currentSegment,
                                                        autoSkippedSegments.contains(currentSegment.id),
                                                    )
                                                }

                                                else -> {
                                                    null
                                                }
                                            }
                                        _state.update { it.copy(currentSegment = newSegment) }
                                    }
                                }
                            } else if (currentSegment == null) {
                                _state.update { it.copy(currentSegment = null) }
                            }
                        }
                    }
                }
        }

        fun updateSegment(
            segmentId: UUID?,
            dismissed: Boolean,
        ) {
            viewModelScope.launchDefault {
                val segment = state.value.currentSegment?.segment
                if (segment != null && segment.id == segmentId) {
                    autoSkippedSegments.add(segment.id)
                    if (dismissed) {
                        _state.update { it.copy(currentSegment = it.currentSegment?.copy(interacted = true)) }
                    } else {
                        _state.update { it.copy(currentSegment = null) }
                        onMain { player.seekTo(segment.endTicks.ticks.inWholeMilliseconds + 1) }
                    }
                }
            }
        }

        private fun listenForTranscodeReason(): Job =
            viewModelScope.launchIO {
                state.map { it.currentPlayback }.collectLatest {
                    if (it != null && it.playMethod == PlayMethod.TRANSCODE && it.transcodeInfo == null) {
                        try {
                            var transcodeInfo = it.transcodeInfo
                            while (isActive && transcodeInfo == null) {
                                delay(2.seconds)
                                transcodeInfo =
                                    api.sessionApi
                                        .getSessions(deviceId = deviceInfo.id)
                                        .content
                                        .firstOrNull()
                                        ?.transcodingInfo
                                if (transcodeInfo == null) delay(3.seconds)
                            }
                            Timber.v("transcodeInfo=$transcodeInfo")
                            updateCurrentPlayback { current ->
                                current?.copy(transcodeInfo = transcodeInfo)
                            }
                        } catch (ex: Exception) {
                            if (ex !is CancellationException) {
                                Timber.w(ex, "Exception trying to get session info")
                                updateCurrentPlayback { current ->
                                    current?.copy(transcodeInfo = null)
                                }
                            }
                        }
                    }
                }
            }

        private var lastInteractionDate: Date = Date()

        /**
         * Tracks interactions with the UI for passout protection
         */
        fun reportInteraction() {
//            Timber.v("reportInteraction")
            lastInteractionDate = Date()
        }

        fun shouldAutoPlayNextUp(): Boolean =
            preferences.appPreferences.playbackPreferences.let {
                it.autoPlayNext &&
                    if (it.passOutProtectionMs > 0) {
                        (Date().time - lastInteractionDate.time) < it.passOutProtectionMs
                    } else {
                        true
                    }
            }

        fun playNextUp() {
            viewModelScope.launchDefault {
                awaitUpNext()
                playlistMutex.withLock {
                    val state = state.value
                    if (state.hasNext) {
                        cancelUpNextEpisode()
                        val nextIndex = state.playlistIndex + 1
                        val item = state.playlist.items[nextIndex]
                        _state.update { it.copy(playlistIndex = nextIndex) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(item, 0)
                                if (!played) {
                                    playNextUp()
                                }
                            }
                    } else {
                        Timber.w("Attempting to play next, but there are no more items")
                        return@launchDefault
                    }
                }
            }
        }

        fun playPrevious() {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    if (state.hasPrevious) {
                        cancelUpNextEpisode()
                        val previousIndex = state.playlistIndex - 1
                        val item = state.playlist.items[previousIndex]
                        _state.update { it.copy(playlistIndex = previousIndex) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(item, 0)
                                if (!played) {
                                    playPrevious()
                                }
                            }
                    } else {
                        Timber.w("Attempting to play previous, but there is none")
                        return@launchDefault
                    }
                }
            }
        }

        suspend fun cancelUpNextEpisode() {
            _state.update { it.copy(nextUp = null) }
        }

        fun playItemInPlaylist(item: BaseItem) {
            viewModelScope.launchDefault {
                playlistMutex.withLock {
                    val state = state.value
                    val index = state.playlist.items.indexOfFirst { it.id == item.id }
                    if (index in state.playlist.items.indices) {
                        val toPlay = state.playlist.items[index]
                        _state.update { it.copy(playlistIndex = index) }
                        playlistJob?.cancel()
                        playlistJob =
                            viewModelScope.launchDefault {
                                val played = play(toPlay, 0)
                                if (!played) {
                                    playNextUp()
                                }
                            }
                    } else {
                        Timber.w("Item not found in playlist %s", item.id)
                        return@launchDefault
                    }
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            updateCurrentPlayback {
                it?.copy(
                    tracks = checkForSupport(tracks),
                )
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            _state.update { it.copy(subtitleCues = cueGroup.cues) }
        }

        // Glassfin: the error ladder. A dropped connection or a hiccup in the sound output is retried
        // on the same stream, so the picture (Dolby Vision included) and the play session carry on;
        // only after that, or for errors a retry can't fix, does the server get asked for something
        // else, and then the least change first: a remux that keeps the picture before a re-encode.
        private var sameStreamRetries = 0
        private var lastErrorAtMs = 0L

        private fun isRetryableOnSameStream(error: PlaybackException): Boolean =
            error.errorCode in 2000..2999 ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED

        /** Waits (up to 30 s) for the TV to have a network again, e.g. after its Wi-Fi restarts. */
        private suspend fun awaitNetwork() {
            val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return
            withTimeoutOrNull(30_000L) {
                while (cm.activeNetwork == null) delay(500)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Timber.e(error, "Playback error")
            viewModelScope.launch(WholphinDispatchers.Main + ExceptionHandler()) {
                val now = android.os.SystemClock.elapsedRealtime()
                // Half a minute without an error starts the count again
                if (now - lastErrorAtMs > 30_000L) sameStreamRetries = 0
                lastErrorAtMs = now
                val current = state.value.currentPlayback
                if (current != null &&
                    current.backend == PlayerBackend.EXO_PLAYER &&
                    sameStreamRetries < 3 &&
                    isRetryableOnSameStream(error)
                ) {
                    sameStreamRetries++
                    Timber.w("Playback error %s: retrying the same stream (%s of 3)", error.errorCodeName, sameStreamRetries)
                    if (error.errorCode in 2000..2999) awaitNetwork()
                    delay(1_000L shl (sameStreamRetries - 1))
                    // Glassfin: left during the wait, so the stopped player isn't started again
                    if (releasedPlayer === player) return@launch
                    player.prepare()
                    player.play()
                    return@launch
                }
                state.value.currentPlayback?.let {
                    val copiedPicture =
                        it.playMethod == PlayMethod.TRANSCODE &&
                            it.mediaSourceInfo.transcodingUrl?.let { url -> DolbyVisionHint.keepsPicture(url) } == true
                    when {
                        copiedPicture -> {
                            // Glassfin: the server was copying the picture and only converting the
                            // sound, and the TV could not play that picture. Rather than stop with
                            // an error, as Wholphin does, ask the server to re-encode the picture
                            // too: a stream every TV decoder takes. If that fails as well, the
                            // URL then says the picture is re-encoded and the error shows.
                            Timber.w("Playback error with the picture copied, falling back to a re-encoded picture")
                            val positionMs = player.currentPosition
                            playLoaded {
                                changeStreams(
                                    item = currentItem.item,
                                    sourceId = it.mediaSourceInfo.id,
                                    audioIndex = it.audioIndex,
                                    subtitleIndex = it.subtitleIndex,
                                    positionMs = positionMs,
                                    enableDirectPlay = false,
                                    enableDirectStream = false,
                                )
                            }
                        }

                        it.playMethod == PlayMethod.TRANSCODE &&
                            it.backend == PlayerBackend.EXO_PLAYER &&
                            mpvFallbackItemId != it.item.id -> {
                            // Glassfin: even the server's re-encode failed in the TV's player.
                            // Last resort, as VLC would: MPV, which reads and decodes the file
                            // itself with its own FFmpeg, from the same spot.
                            Timber.w("Playback error after re-encoding, falling back to MPV")
                            mpvFallbackItemId = it.item.id
                            play(currentItem, player.currentPosition.coerceAtLeast(0L))
                        }

                        it.playMethod == PlayMethod.TRANSCODE -> {
                            _state.update {
                                it.copy(
                                    loading =
                                        LoadingState.Error(
                                            "Error during playback",
                                            error,
                                        ),
                                )
                            }
                        }

                        else -> {
                            // Glassfin: from direct play, first a remux that copies the picture (it
                            // keeps Dolby Vision and HDR, and fixes sound and container problems);
                            // from that, a re-encode.
                            val remux = it.playMethod == PlayMethod.DIRECT_PLAY
                            Timber.w("Playback error during ${it.playMethod}, falling back to ${if (remux) "a remux" else "transcoding"}")
                            val currentPlayback = state.value.currentPlayback
                            if (currentPlayback == null) {
                                Timber.w("Playback error, currentPlayback is null")
                            }
                            val positionMs = player.currentPosition
                            playLoaded {
                                changeStreams(
                                    item = currentItem.item,
                                    sourceId = currentPlayback?.mediaSourceInfo?.id,
                                    audioIndex = currentPlayback?.audioIndex,
                                    subtitleIndex = currentPlayback?.subtitleIndex,
                                    positionMs = positionMs,
                                    enableDirectPlay = false,
                                    enableDirectStream = remux,
                                )
                            }
                        }
                    }
                }
            }
        }

        fun release() {
            Timber.v("release")
            disconnectPlayer()
            activityListener = null
        }

        fun subscribeToWebSocket() {
            subscribeJob?.cancel()
            try {
                subscribeJob =
                    viewModelScope.launch {
                        coroutineScope {
                            api.webSocket
                                .subscribe<PlaystateMessage>()
                                .onEach { message ->
                                    message.data?.let { request ->
                                        Timber.v("Received playstate request: %s", request)
                                        withContext(WholphinDispatchers.Main) {
                                            handlePlaystateRequest(request)
                                        }
                                    }
                                }.catch { ex ->
                                    Timber.e(ex, "Error in websocket subscription")
                                }.launchIn(this)
                        }
                    }
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Exception) {
                Timber.e(ex, "Error in playback websocket subscription")
                if (viewModelScope.isActive) {
                    subscribeToWebSocket()
                }
            }
        }

        private suspend fun handlePlaystateRequest(request: PlaystateRequest) =
            withContext(WholphinDispatchers.Main) {
                when (request.command) {
                    PlaystateCommand.STOP -> {
                        release()
                        navigationManager.goBack()
                    }

                    PlaystateCommand.PAUSE -> {
                        player.pause()
                    }

                    PlaystateCommand.UNPAUSE -> {
                        player.play()
                    }

                    PlaystateCommand.NEXT_TRACK -> {
                        playNextUp()
                    }

                    PlaystateCommand.PREVIOUS_TRACK -> {
                        playPrevious()
                    }

                    PlaystateCommand.SEEK -> {
                        request.seekPositionTicks?.ticks?.let {
                            player.seekTo(it.inWholeMilliseconds)
                        }
                    }

                    PlaystateCommand.REWIND -> {
                        player.seekBack(
                            preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                        )
                    }

                    PlaystateCommand.FAST_FORWARD -> {
                        player.seekForward(
                            preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                        )
                    }

                    PlaystateCommand.PLAY_PAUSE -> {
                        Util.handlePlayPauseButtonAction(player)
                    }
                }
            }

        /**
         * Atomically update [currentMediaInfo]
         */
        internal suspend fun updateCurrentMedia(block: (CurrentMediaInfo) -> CurrentMediaInfo) =
            withContext(WholphinDispatchers.Default) {
                _state.update {
                    it.copy(currentMediaInfo = block.invoke(it.currentMediaInfo))
                }
            }

        private fun updateDecoder(
            decoderName: String,
            type: MediaType,
        ) {
            viewModelScope.launchDefault {
                val codecInfo =
                    MediaCodecList(MediaCodecList.ALL_CODECS)
                        .codecInfos
                        .firstOrNull { !it.isEncoder && it.name == decoderName }
                val decoderString =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (codecInfo?.isHardwareAccelerated == true) {
                            "$decoderName (HW)"
                        } else {
                            decoderName
                        }
                    } else {
                        decoderName
                    }
                updateCurrentPlayback {
                    when (type) {
                        MediaType.VIDEO -> it?.copy(videoDecoder = decoderString)
                        MediaType.AUDIO -> it?.copy(audioDecoder = decoderString)
                        else -> throw IllegalArgumentException("Unsupported type: $type")
                    }
                }
            }
        }

        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Timber.v("onVideoDecoderInitialized: decoder=$decoderName")
            updateDecoder(decoderName, MediaType.VIDEO)
        }

        override fun onVideoDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: DecoderCounters,
        ) {
            Timber.d("onVideoDisabled")
            updateCurrentPlayback { it?.copy(videoDecoder = null) }
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            decoderReuseEvaluation?.let { decoder ->
                if (decoder.result != DecoderReuseEvaluation.REUSE_RESULT_NO) {
                    Timber.d("onVideoInputFormatChanged: decoder=${decoder.decoderName}")
                    updateDecoder(decoder.decoderName, MediaType.VIDEO)
                }
            }
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long,
        ) {
            Timber.d("decoder: onAudioDecoderInitialized: decoder=$decoderName")
            updateDecoder(decoderName, MediaType.AUDIO)
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?,
        ) {
            decoderReuseEvaluation?.let { decoder ->
                if (decoder.result != DecoderReuseEvaluation.REUSE_RESULT_NO) {
                    Timber.d("decoder: onAudioInputFormatChanged: decoder=${decoder.decoderName}")
                    updateDecoder(decoder.decoderName, MediaType.AUDIO)
                }
            }
        }

        override fun onAudioDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: DecoderCounters,
        ) {
            Timber.d("decoder: onAudioDisabled")
            updateCurrentPlayback { it?.copy(audioDecoder = null) }
        }

        private var subtitleDelaySaveJob: Job? = null

        fun updateSubtitleDelay(delta: Duration) {
            subtitleDelaySaveJob?.cancel()
            updateCurrentPlayback {
                it?.let {
                    val newDelay = it.subtitleDelay + delta
                    val result = it.copy(subtitleDelay = it.subtitleDelay + delta)
                    subtitleDelaySaveJob =
                        viewModelScope.launchIO {
                            // Debounce & save
                            state.value.currentItemPlayback?.let { item ->
                                delay(1500)
                                itemPlaybackRepository.saveTrackModifications(
                                    item.itemId,
                                    item.subtitleIndex,
                                    newDelay,
                                )
                            }
                        }
                    result
                }
            }
        }

        suspend fun loadSubtitleDelay() {
            state.value.currentPlayback?.let {
                if (it.subtitleIndexEnabled) {
                    val result =
                        itemPlaybackRepository.getTrackModifications(it.item.id, it.subtitleIndex)
                    if (result != null) {
                        Timber.v(
                            "Loading subtitle delay %s for track=%s, itemId=%s",
                            result.delayMs,
                            it.subtitleIndex,
                            it.item.id,
                        )
                        updateCurrentPlayback { it?.copy(subtitleDelay = result.delayMs.milliseconds) }
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            screensaverService.keepScreenOn(isPlaying)
            playingNow.value = isPlaying
        }

        override fun onRenderedFirstFrame() {
            logStart("first frame")
            startedAtMs = 0L
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            val player = this@PlaybackViewModel.player
            if (availableCommands.contains(Player.COMMAND_PREPARE) && player is MpvPlayer) {
                // MpvPlayer is initialized, so configure subtitles
                Timber.i("Applying subtitle config to MPV")
                viewModelScope.launchDefault {
                    val configuration = context.resources.configuration
                    val density = Density(context.resources.displayMetrics.density)
                    mpvSubtitleStyle().applyToMpv(
                        configuration,
                        density,
                    )
                }
            }
        }

        fun updateDensity(density: Density) {
            Timber.d("Density changed")
            viewModelScope.launchDefault {
                val availableCommands = onMain { player.availableCommands }
                if (availableCommands.contains(Player.COMMAND_PREPARE) && player is MpvPlayer) {
                    Timber.i("Applying density change for subtitle config to MPV")
                    val configuration = context.resources.configuration
                    mpvSubtitleStyle().applyToMpv(
                        configuration,
                        density,
                    )
                }
            }
        }

        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long,
        ) {
            Timber.v(
                "onBandwidthEstimate: totalLoadTimeMs=%s, totalBytesLoaded=%s, bitrateEstimate=%s",
                totalLoadTimeMs,
                totalBytesLoaded,
                bitrateEstimate,
            )
            if (totalLoadTimeMs > 0 && totalBytesLoaded > 0) {
                _state.update {
                    it.copy(
                        analyticsState =
                            it.analyticsState.copy(
                                bitrate = formatBitrate((totalBytesLoaded.toDouble() / (totalLoadTimeMs / 1000.0) * 8).roundToInt()),
                                bitrateEstimate = formatBitrate(bitrateEstimate.toInt()),
                            ),
                    )
                }
            }
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long,
        ) {
            // Glassfin: reported in batches (and when playback stops), so this is a cheap way to
            // check smoothness from logcat without turning on the debug overlay
            Timber.i("Dropped %d video frames in %d ms", droppedFrames, elapsedMs)
            _state.update {
                it.copy(
                    analyticsState =
                        it.analyticsState.copy(
                            droppedFrames = it.analyticsState.droppedFrames + droppedFrames,
                        ),
                )
            }
        }
    }

/** Glassfin: how long playback has to be under way before the queue of what comes next is fetched. */
private const val UP_NEXT_DELAY_MS = 3_000L

/** Glassfin: how long an item has to play before its trickplay sheets are fetched into the disk cache. */
private const val TRICKPLAY_WARM_AFTER_MS = 10_000L

/** Glassfin: how often a wait for playing time checks that the player is still playing. */
private const val PLAY_CHECK_MS = 1_000L

/** Glassfin: the next item is got ready again at most this often (an answer for it lasts two minutes). */
private const val NEXT_PREFETCH_REPEAT_MS = 90_000L
