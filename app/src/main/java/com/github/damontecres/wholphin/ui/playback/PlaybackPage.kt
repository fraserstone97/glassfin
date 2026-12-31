package com.github.damontecres.wholphin.ui.playback

import android.os.SystemClock
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.children
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPresentationState
import com.github.damontecres.wholphin.mpv.MpvPlayer
import com.github.damontecres.wholphin.preferences.AssPlaybackMode
import com.github.damontecres.wholphin.preferences.DpadSeekMode
import com.github.damontecres.wholphin.preferences.PlayerBackend
import com.github.damontecres.wholphin.preferences.SubtitlePreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.preferences.skipBackOnResume
import com.github.damontecres.wholphin.ui.AspectRatios
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.components.BasicDialog
import com.github.damontecres.wholphin.ui.components.ErrorMessage
import com.github.damontecres.wholphin.ui.components.LoadingPage
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassSpinner
import com.github.damontecres.wholphin.ui.glass.TileArt
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.nav.Destination
import com.github.damontecres.wholphin.ui.playback.overlay.DpadSeekOverlay
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackOverlay
import com.github.damontecres.wholphin.ui.playback.overlay.SkipSegmentButton
import com.github.damontecres.wholphin.ui.playback.overlay.playerSubtitle
import com.github.damontecres.wholphin.ui.playback.overlay.rememberSeekBarState
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.applyTo
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleSettings.edgeOverride
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.ExceptionHandler
import com.github.damontecres.wholphin.util.LoadingState
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleLook
import com.github.damontecres.wholphin.ui.preferences.subtitle.look
import com.github.damontecres.wholphin.ui.preferences.subtitle.withLook
import com.github.damontecres.wholphin.util.audio.AudioSync
import com.github.damontecres.wholphin.util.audio.InAppStereoMix
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.extensions.ticks
import timber.log.Timber
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The actual playback page which shows media & playback controls
 */
@OptIn(UnstableApi::class)
@Composable
fun PlaybackPage(
    preferences: UserPreferences,
    destination: Destination,
    modifier: Modifier = Modifier,
    viewModel: PlaybackViewModel =
        hiltViewModel<PlaybackViewModel, PlaybackViewModel.Factory>(
            creationCallback = { it.create(destination) },
        ),
) {
    LifecycleStartEffect(destination) {
        onStopOrDispose {
            viewModel.release()
        }
    }
    val state by viewModel.state.collectAsState()
    when (val st = state.loading) {
        is LoadingState.Error -> {
            ErrorMessage(st, modifier)
        }

        LoadingState.Pending,
        LoadingState.Loading,
        -> {
            LoadingPage(modifier.background(Color.Black))
        }

        LoadingState.Success -> {
            val playerState by viewModel.currentPlayer.collectAsState()
            PlaybackPageContent(
                playerInstance = playerState!!,
                preferences = preferences,
                destination = destination,
                viewModel = viewModel,
                modifier = modifier,
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun PlaybackPageContent(
    playerInstance: PlayerInstance,
    preferences: UserPreferences,
    destination: Destination,
    modifier: Modifier = Modifier,
    viewModel: PlaybackViewModel,
) {
    val state by viewModel.state.collectAsState()
    val subtitleSearchState by viewModel.subtitleSearchState.collectAsState()
    val player = playerInstance.player
    val playerBackend = playerInstance.backend

    val prefs = preferences.appPreferences.playbackPreferences
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    LaunchedEffect(density) { viewModel.updateDensity(density) }
    val userDto by viewModel.currentUserDto.collectAsState()

    var showDebugInfo by remember { mutableStateOf(prefs.showDebugInfo) }

    var playbackDialog by remember { mutableStateOf<PlaybackDialogType?>(null) }

    var contentScale by remember(playerBackend) {
        mutableStateOf(
            if (playerBackend == PlayerBackend.MPV) {
                ContentScale.FillBounds
            } else {
                prefs.globalContentScale.scale
            },
        )
    }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    // Keyed on the player too, so a new player (an MPV fallback, a backend switch) gets the speed
    LaunchedEffect(player, playbackSpeed) { player.setPlaybackSpeed(playbackSpeed) }

    LaunchedEffect(state.currentPlayback?.subtitleDelay) {
        (player as? MpvPlayer)?.subtitleDelay =
            state.currentPlayback?.subtitleDelay ?: Duration.ZERO
    }

    val presentationState = rememberPresentationState(player, false)
    val playbackState by rememberPlayerState(player)
    var showBuffering by remember { mutableStateOf(false) }
    LaunchedEffect(playbackState) {
        if (playbackState == PlayerState.BUFFERING) {
            // Delay before showing the loading indicator, so a quick seek shows nothing
            delay(500)
            showBuffering = true
        } else {
            showBuffering = false
        }
    }
    val scaledModifier =
        Modifier.resizeWithContentScale(contentScale, presentationState.videoSizeDp)
    val focusRequester = remember { FocusRequester() }
    val playPauseState = rememberPlayPauseButtonState(player)
    val seekBarState = rememberSeekBarState(player, scope)

    LaunchedEffect(Unit) {
        focusRequester.tryRequestFocus()
    }
    val controllerViewState = remember { viewModel.controllerViewState }

    var skipIndicatorDuration by remember { mutableLongStateOf(0L) }
    // Read where only "skipping or not" matters, so a hold moving the amount on every key repeat
    // doesn't recompose the page
    val skipping by remember { derivedStateOf { skipIndicatorDuration != 0L } }
    LaunchedEffect(controllerViewState.controlsVisible) {
        // If controller shows/hides, immediately cancel the skip indicator
        skipIndicatorDuration = 0L
    }
    var skipPosition by remember { mutableLongStateOf(0L) }
    val updateSkipIndicator = { delta: Long ->
        if ((skipIndicatorDuration > 0 && delta < 0) || (skipIndicatorDuration < 0 && delta > 0)) {
            skipIndicatorDuration = 0
        }
        skipIndicatorDuration += delta
        skipPosition = player.currentPosition
    }
    val onDpadSeek: (Long) -> Unit = { deltaMs ->
        if (skipIndicatorDuration == 0L) {
            skipPosition = player.currentPosition
        }
        if ((skipIndicatorDuration > 0 && deltaMs < 0) ||
            (skipIndicatorDuration < 0 && deltaMs > 0)
        ) {
            skipIndicatorDuration = 0L
        }
        skipIndicatorDuration += deltaMs
        skipPosition =
            (skipPosition + deltaMs).coerceIn(
                minimumValue = 0L,
                maximumValue = player.duration.coerceAtLeast(0L),
            )
        seekBarState.onValueChange(skipPosition)
    }
    // Made again for a new player (an MPV fallback, a backend switch) and when Up Next comes or goes,
    // so keys never act on a released player
    val keyHandler =
        remember(player, preferences, state.nextUp == null) {
            PlaybackKeyHandler(
                player = player,
                controlsEnabled = state.nextUp == null,
                skipWithLeftRight = true,
                seekForward = preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                seekBack = preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                getDurationMs = { player.duration.coerceAtLeast(0L) },
                controllerViewState = controllerViewState,
                updateSkipIndicator = updateSkipIndicator,
                clearSkipIndicator = { skipIndicatorDuration = 0 },
                skipBackOnResume = preferences.appPreferences.playbackPreferences.skipBackOnResume,
                onInteraction = viewModel::reportInteraction,
                oneClickPause = preferences.appPreferences.playbackPreferences.oneClickPause,
                onStop = {
                    player.stop()
                    viewModel.navigationManager.goBack()
                },
                onPlaybackDialogTypeClick = { playbackDialog = it },
                isDpadSeekVisible = {
                    prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY && skipIndicatorDuration != 0L
                },
                onDpadSeek = onDpadSeek,
                dpadSeekMode = prefs.dpadSeekMode,
                onSeekToNext = viewModel::playNextUp,
                onPSeekToPrevious = viewModel::playPrevious,
                onSkipBack = viewModel::skipBackWithSubtitles,
                // While a skip key is held, the mini transport follows where the hold will land
                onHoldSeekTarget = { skipPosition = it },
            )
        }

    // Debug log for the TV checks: each seek, and how long until its first frame is on screen
    DisposableEffect(player) {
        val listener =
            object : Player.Listener {
                var seekAt = 0L
                var seeks = 0

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                        seekAt = SystemClock.uptimeMillis()
                        seeks++
                        Timber.d("Seek to %d ms", newPosition.positionMs)
                    }
                }

                override fun onRenderedFirstFrame() {
                    if (seeks > 0) {
                        Timber.d("Seek: first frame %d ms after the last seek (%d seeks)", SystemClock.uptimeMillis() - seekAt, seeks)
                        seeks = 0
                    }
                }
            }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Glassfin: tvOS's "Enhance Dialogue" for surround sound the app mixes to stereo
    var enhanceDialogue by remember { mutableStateOf(InAppStereoMix.enhanceDialogue) }
    // Glassfin: Audio Sync for what's playing (a measured value can arrive just after it starts)
    val audioSyncMs by AudioSync.offsetFlow.collectAsState()
    // Glassfin: the look picked in the Subtitles menu (the preferences read here are a snapshot)
    var subtitleLook by remember { mutableStateOf<SubtitleLook?>(null) }
    val onPlaybackActionClick: (PlaybackAction) -> Unit = {
        when (it) {
            is PlaybackAction.PlaybackSpeed -> {
                playbackSpeed = it.value
            }

            is PlaybackAction.Scale -> {
                contentScale = it.scale
            }

            PlaybackAction.ShowDebug -> {
                showDebugInfo = !showDebugInfo
            }

            PlaybackAction.ShowPlaylist -> {
                TODO()
            }

            PlaybackAction.ShowVideoFilterDialog -> {
                TODO()
            }

            is PlaybackAction.ToggleAudio -> {
                viewModel.changeAudioStream(it.index)
            }

            is PlaybackAction.ToggleCaptions -> {
                viewModel.changeSubtitleStream(it.index)
            }

            PlaybackAction.SearchCaptions -> {
                controllerViewState.hideControls()
                viewModel.searchForSubtitles()
            }

            PlaybackAction.Next -> {
                // TODO focus is lost
                viewModel.playNextUp()
            }

            PlaybackAction.Previous -> {
                val pos = player.currentPosition
                if (pos < player.maxSeekToPreviousPosition && state.hasPrevious) {
                    viewModel.playPrevious()
                } else {
                    player.seekToPrevious()
                }
            }

            is PlaybackAction.ChangeBitrate -> {
                viewModel.changeMaxBitrate(it.maxBitrate)
            }

            is PlaybackAction.EnhanceDialogue -> {
                enhanceDialogue = it.on
                viewModel.setEnhanceDialogue(it.on)
            }

            is PlaybackAction.SetAudioSync -> {
                viewModel.setAudioSync(it.ms)
            }

            is PlaybackAction.SetSubtitleLook -> {
                subtitleLook = it.look
                viewModel.setSubtitleLook(it.look)
            }
        }
    }

    // Glassfin: Back from playback, when nothing else wants it, stops the sound at once (as on tvOS)
    // and then leaves; the player is released once the page has gone. Composed before the page's
    // other Back handlers so they all come first. When playback is the only page (started from a
    // channel), Back is left to the system, which leaves the app.
    val exiting = remember { booleanArrayOf(false) }
    BackHandler(enabled = viewModel.navigationManager.backStack.size > 1) {
        if (!exiting[0]) {
            exiting[0] = true
            player.pause()
        }
        viewModel.navigationManager.goBack()
    }

    // Glassfin: as on tvOS, the controls come up when playback pauses and stay up until Back or
    // Play. A pause made while buffering counts once the player is ready. A seek while paused
    // passes through buffering and stays paused: the controls neither start timing out nor come
    // back up after Back hid them (a skip or hold then shows only the mini transport).
    LaunchedEffect(playPauseState.showPlay, playbackState) {
        val wasPinned = controllerViewState.pinned
        val paused =
            playPauseState.showPlay &&
                (playbackState == PlayerState.READY || (wasPinned && playbackState == PlayerState.BUFFERING))
        controllerViewState.pinned = paused
        if (paused && !wasPinned) {
            if (!exiting[0] && state.nextUp == null && subtitleSearchState.status == SubtitleSearchStatus.Inactive) {
                controllerViewState.showControls()
            }
        } else if (!paused && wasPinned && controllerViewState.controlsVisible) {
            controllerViewState.pulseControls()
        }
    }

    val showSegment =
        state.currentSegment?.interacted == false &&
            state.nextUp == null && !controllerViewState.controlsVisible && !skipping
    BackHandler(showSegment) {
        viewModel.updateSegment(state.currentSegment?.segment?.id, true)
    }

    // Glassfin: the trickplay seek bar's pictures cover where subtitles go, so they wait for it
    // (skip-back subtitles still show); the glass mini transport leaves them showing above it
    val trickplaySeeking = skipping && prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY
    // Glassfin: subtitles rise out of the way of the controls and of a skip's transport, as on
    // tvOS, without being resized or laid out again
    val liftSubtitles =
        controllerViewState.controlsVisible || (skipping && (!trickplaySeeking || state.catchUpSubtitles))
    val subtitleLift = remember { Animatable(0f) }
    LaunchedEffect(liftSubtitles) {
        subtitleLift.animateTo(if (liftSubtitles) 1f else 0f, tween(300, easing = FastOutSlowInEasing))
    }
    // The scrub bar's focus, so subtitles can make way for its preview picture
    val seekBarInteractionSource = remember { MutableInteractionSource() }
    val seekBarFocused by seekBarInteractionSource.collectIsFocusedAsState()

    // Glassfin: Up Next shrinks the picture to the top of the screen by scaling it, so the video
    // plane and the subtitles inside keep their size and nothing is laid out again; the panel rises
    // into the space below. With the "upnextscale" debug switch off, the picture is resized once
    // instead, under the panel's fade.
    val upNext = state.nextUp != null
    val scaleForUpNext = !GlassDebug.skip("upnextscale")
    val upNextScale = remember { Animatable(1f) }
    LaunchedEffect(upNext) {
        upNextScale.animateTo(if (upNext) UP_NEXT_SCALE else 1f, tween(400, easing = FastOutSlowInEasing))
    }

    Box(
        modifier
            .background(Color.Black),
    ) {
        Box(
            modifier =
                Modifier
                    .then(
                        if (scaleForUpNext) {
                            Modifier.fillMaxSize().graphicsLayer {
                                val s = upNextScale.value
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            }
                        } else {
                            Modifier.fillMaxSize(if (upNext) UP_NEXT_SCALE else 1f)
                        },
                    ).align(Alignment.TopCenter)
                    .onKeyEvent(keyHandler::onKeyEvent)
                    .focusRequester(focusRequester)
                    .focusable(),
        ) {
            var playerSurfaceSize by remember { mutableStateOf(IntSize.Zero) }
            PlayerSurface(
                player = player,
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                modifier =
                    scaledModifier.onSizeChanged {
                        playerSurfaceSize = it
                    },
            )
            if (presentationState.coverSurface) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Color.Black),
                ) {
                    LoadingPage(focusEnabled = false)
                }
            } else {
                // Glassfin: as on tvOS, only the spinner over the paused picture, with no dimming;
                // only the spinner fades, so the fade needs no full-screen layer
                AnimatedVisibility(
                    visible = showBuffering,
                    enter = EnterTransition.None,
                    exit = ExitTransition.None,
                    modifier = Modifier.matchParentSize(),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        GlassSpinner(
                            Modifier.animateEnterExit(
                                enter = fadeIn(tween(200)),
                                exit = fadeOut(tween(150)),
                            ),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible =
                    !controllerViewState.controlsVisible &&
                        skipping &&
                        prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_TRICKPLAY,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter),
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    DpadSeekOverlay(
                        player = player,
                        seekPositionMs = skipPosition,
                        trickplayInfo = state.currentMediaInfo.trickPlayInfo,
                        trickplayUrlFor = viewModel::getTrickplayUrl,
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                                .fillMaxWidth(.95f),
                    )
                }
                // Clear the overlay after a delay
                LaunchedEffect(skipIndicatorDuration) {
                    delay(1.5.seconds)
                    skipIndicatorDuration = 0L
                }
            }

            // Glassfin: a skip with the controls hidden shows the glass mini transport: the bar and
            // its times (none in the "None" mode) and a disc with the seconds skipped
            if (!controllerViewState.controlsVisible && skipping &&
                prefs.dpadSeekMode != DpadSeekMode.SEEKBAR_TRICKPLAY
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    GlassMiniTransport(
                        skipMs = { skipIndicatorDuration },
                        positionMs = { skipPosition },
                        durationMs = player.duration.coerceAtLeast(0L),
                        showBar = prefs.dpadSeekMode == DpadSeekMode.SEEKBAR_MINIMAL,
                        onFinish = { skipIndicatorDuration = 0L },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }

            // The playback controls

            PlaybackOverlay(
                modifier =
                    Modifier
                        .padding(WindowInsets.systemBars.asPaddingValues())
                        .fillMaxSize()
                        .background(Color.Transparent),
                item = state.currentPlayback?.item,
                player = player,
                controllerViewState = controllerViewState,
                showPlay = playPauseState.showPlay,
                // No Previous circle: Apple's player has none. "Watch from Start" is on the title's page,
                // and a remote's own Previous key still works.
                previousEnabled = false,
                nextEnabled = state.hasNext,
                seekEnabled = true,
                seekForward = preferences.appPreferences.playbackPreferences.skipForwardMs.milliseconds,
                seekBack = preferences.appPreferences.playbackPreferences.skipBackMs.milliseconds,
                skipBackOnResume = preferences.appPreferences.playbackPreferences.skipBackOnResume,
                onPlaybackActionClick = onPlaybackActionClick,
                onClickPlaybackDialogType = { playbackDialog = it },
                onSeekBarChange = seekBarState::onValueChange,
                showDebugInfo = showDebugInfo,
                currentPlayback = state.currentPlayback,
                chapters = state.currentMediaInfo.chapters,
                trickplayInfo = state.currentMediaInfo.trickPlayInfo,
                trickplayUrlFor = viewModel::getTrickplayUrl,
                queue = remember(state.playlistIndex, state.playlist) { state.upcomingItems },
                onClickPlaylist = viewModel::playItemInPlaylist,
                currentSegment = state.currentSegment?.segment,
                showClock = preferences.appPreferences.interfacePreferences.showClock,
                analyticsState = state.analyticsState,
                seekBarInteractionSource = seekBarInteractionSource,
            )

            val subtitleSettings =
                remember(state.currentMediaInfo, subtitleLook) {
                    Timber.v("subtitle choice: ${state.currentMediaInfo.videoStream?.hdr}")
                    val useSeparate =
                        preferences.appPreferences.interfacePreferences.subtitlesPreferences.useSeparateHdr
                    if (useSeparate && state.currentMediaInfo.videoStream?.hdr == true) {
                        preferences.appPreferences.interfacePreferences.hdrSubtitlesPreferences
                    } else {
                        preferences.appPreferences.interfacePreferences.subtitlesPreferences
                    }.withLook(subtitleLook ?: SubtitleLook.CUSTOM)
                }
            val subtitleImageOpacity =
                remember(subtitleSettings) { subtitleSettings.imageSubtitleOpacity / 100f }

            // Subtitles
            val isImageSubtitles =
                remember(state.subtitleCues) { state.subtitleCues.firstOrNull()?.bitmap != null }
            val hasTextCues =
                remember(state.subtitleCues) { state.subtitleCues.any { it.bitmap == null } }
            val useLibAss =
                playerInstance.assHandler != null && prefs.overrides.assPlaybackMode == AssPlaybackMode.ASS_LIBASS
            // Text lines rise by their bottom margin, which moves only lines placed at the bottom
            // (dialogue), as tvOS does. Picture subtitles and libass's overlay can only move as a
            // whole, so the view itself moves while they're what's showing.
            val liftWholeView = !hasTextCues && (isImageSubtitles || useLibAss)
            val liftText by rememberUpdatedState(!liftWholeView)

            val subtitleVisible =
                (
                    // Glassfin: skip-back subtitles show straight away, with the skip indicator
                    state.catchUpSubtitles ||
                        (!trickplaySeeking && state.currentPlayback?.subtitleIndexEnabled == true)
                ) &&
                    !presentationState.coverSurface &&
                    // Glassfin: tvOS's seek preview is never covered by captions
                    !seekBarFocused

            // Made again for a new player, so libass draws for the player that's playing
            key(playerInstance) {
                // Plain holders: the view the factory made, the style last applied to it and the
                // cue count, none of which should cause another pass when they change
                val subtitleViewHolder = remember { arrayOfNulls<SubtitleView>(1) }
                val appliedStyle = remember { arrayOfNulls<SubtitlePreferences>(1) }
                // Reset when the density changes, to force re-applying the subtitle style
                val cueCount = remember(density) { intArrayOf(0) }
                LaunchedEffect(subtitleSettings) {
                    val base = subtitleSettings.margin / 100f
                    snapshotFlow { if (liftText) subtitleLift.value else 0f }
                        .collect { subtitleViewHolder[0]?.setBottomPaddingFraction(base + SUBTITLE_LIFT * it) }
                }
                AndroidView(
                    factory = { context ->
                        SubtitleView(context).apply {
                            subtitleViewHolder[0] = this
                            subtitleSettings.applyTo(this)
                            playerInstance.assHandler?.let { assHandler ->
                                if (prefs.overrides.assPlaybackMode == AssPlaybackMode.ASS_LIBASS) {
                                    Timber.v("Adding AssSubtitleView")
                                    addView(
                                        AssSubtitleView(context, assHandler).apply {
                                            layoutParams =
                                                FrameLayout
                                                    .LayoutParams(
                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ).apply { gravity = Gravity.CENTER }
                                        },
                                    )
                                }
                            }
                        }
                    },
                    update = { subtitleView ->
                        if (appliedStyle[0] !== subtitleSettings) {
                            // A new item can bring a different style (separate HDR style)
                            Timber.v("Applying subtitle style")
                            subtitleSettings.applyTo(subtitleView)
                            subtitleSettings.edgeOverride(density)
                                .apply(subtitleView)
                            appliedStyle[0] = subtitleSettings
                        }
                        subtitleView.setCues(state.subtitleCues)
                        if (state.subtitleCues.size > cueCount[0]) {
                            Timber.i("Applying subtitle style to SubtitleView")
                            // The output creates a painter for each cue, so need to apply the changes when the number of cues increases
                            subtitleSettings.edgeOverride(density)
                                .apply(subtitleView)
                            cueCount[0] = state.subtitleCues.size
                        }
                        subtitleView.children.firstOrNull { it is AssSubtitleView }?.let {
                            (it as? AssSubtitleView)?.apply {
                                val resized =
                                    layoutParams.let { it.width != playerSurfaceSize.width || it.height != playerSurfaceSize.height }

                                if (resized && playerSurfaceSize.width > 0 && playerSurfaceSize.height > 0) {
                                    Timber.v("Resizing AssSubtitleView: %s", playerSurfaceSize)
                                    layoutParams =
                                        FrameLayout
                                            .LayoutParams(
                                                playerSurfaceSize.width,
                                                playerSurfaceSize.height,
                                            ).apply { gravity = Gravity.CENTER }
                                }
                            }
                        }
                    },
                    onReset = {
                        it.setCues(null)
                    },
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(Color.Transparent)
                            .graphicsLayer {
                                // Each draw takes the alpha itself: cues don't overlap, so no
                                // off-screen pass for picture subtitles below full opacity
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                alpha =
                                    if (!subtitleVisible) {
                                        0f
                                    } else if (isImageSubtitles) {
                                        subtitleImageOpacity
                                    } else {
                                        1f
                                    }
                                translationY =
                                    if (liftWholeView) -subtitleLift.value * SUBTITLE_LIFT * size.height else 0f
                            },
                )
            }
        }

        // Ask to skip intros, etc button
        AnimatedVisibility(
            showSegment,
            enter = fadeIn(tween(300)) + scaleIn(tween(300), initialScale = 0.9f),
            exit = fadeOut(tween(200)),
            modifier =
                Modifier
                    .padding(end = 80.ap, bottom = 54.ap)
                    .align(Alignment.BottomEnd),
        ) {
            state.currentSegment?.let { segment ->
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    focusRequester.tryRequestFocus()
                    delay(10.seconds)
                    viewModel.updateSegment(segment.segment.id, true)
                }
                SkipSegmentButton(
                    type = segment.segment.type,
                    onClick = {
                        viewModel.updateSegment(segment.segment.id, false)
                    },
                    modifier = Modifier.focusRequester(focusRequester),
                )
            }
        }

        // Next up episode
        BackHandler(state.nextUp != null) {
            if (player.isPlaying) {
                scope.launch(ExceptionHandler()) {
                    viewModel.cancelUpNextEpisode()
                }
            } else {
                viewModel.navigationManager.goBack()
            }
        }
        // Glassfin: the panel fades in and rises a little into the space under the picture
        AnimatedVisibility(
            upNext,
            enter =
                fadeIn(tween(300)) +
                    slideInVertically(tween(400, easing = FastOutSlowInEasing)) { it / 4 },
            exit = fadeOut(tween(200)),
            modifier =
                Modifier
                    .align(Alignment.BottomCenter),
        ) {
            state.nextUp?.let {
                var autoPlayEnabled by remember { mutableStateOf(viewModel.shouldAutoPlayNextUp()) }
                var timeLeft by remember {
                    mutableLongStateOf(
                        preferences.appPreferences.playbackPreferences.autoPlayNextDelaySeconds,
                    )
                }
                BackHandler(timeLeft > 0 && autoPlayEnabled) {
                    timeLeft = -1
                    autoPlayEnabled = false
                }
                if (autoPlayEnabled) {
                    LaunchedEffect(Unit) {
                        if (timeLeft == 0L) {
                            viewModel.playNextUp()
                        } else {
                            while (timeLeft > 0) {
                                delay(1.seconds)
                                timeLeft--
                            }
                            if (timeLeft == 0L && autoPlayEnabled) {
                                viewModel.playNextUp()
                            }
                        }
                    }
                }
                NextUpEpisode(
                    title = it.name,
                    episodeLine =
                        listOfNotNull(
                            it.data.seriesName,
                            playerSubtitle(it)?.substringBefore(" \u00B7 "),
                        ).joinToString(" \u00B7 "),
                    countdownFrom = preferences.appPreferences.playbackPreferences.autoPlayNextDelaySeconds.seconds,
                    description = it.data.overview,
                    imageUrl =
                        LocalImageUrlService.current.let { svc ->
                            val d = LocalDensity.current.density
                            remember(it.id) { svc.glassUrl(it, TileArt.Landscape, (450 * d / 2).toInt(), (254 * d / 2).toInt()) }
                        },
                    aspectRatio = it.aspectRatio ?: AspectRatios.WIDE,
                    onClick = {
                        viewModel.reportInteraction()
                        controllerViewState.hideControls()
                        viewModel.playNextUp()
                    },
                    timeLeft = if (autoPlayEnabled) timeLeft.seconds else null,
                    runtime = it.data.runTimeTicks?.ticks,
                    modifier =
                        Modifier
                            .fillMaxHeight(1f - UP_NEXT_SCALE)
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                )
            }
        }
    }

    if (subtitleSearchState.status != SubtitleSearchStatus.Inactive) {
        val wasPlaying = remember { player.isPlaying }
        LaunchedEffect(Unit) {
            player.pause()
        }
        val onDismissRequest = {
            if (wasPlaying) {
                player.play()
            }
            viewModel.cancelSubtitleSearch()
        }
        BasicDialog(
            onDismissRequest = onDismissRequest,
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                ),
        ) {
            Box(modifier = Modifier.padding(24.dp)) {
                DownloadSubtitlesContent(
                    state = subtitleSearchState.status,
                    language = subtitleSearchState.language,
                    onSearch = { lang ->
                        viewModel.searchForSubtitles(lang)
                    },
                    onClickDownload = {
                        viewModel.downloadAndSwitchSubtitles(it.id, wasPlaying)
                    },
                    modifier =
                        Modifier
                            .widthIn(max = 640.dp)
                            .heightIn(max = 400.dp),
                )
            }
        }
    }

    // Glassfin: the controls stay up while a menu is open, so closing it returns to its button
    // (as on tvOS) instead of to bare video.
    LaunchedEffect(playbackDialog) {
        val open = playbackDialog
        if (open != null && open != PlaybackDialogType.SUBTITLE_DELAY && controllerViewState.controlsVisible) {
            controllerViewState.pulseControls(Long.MAX_VALUE)
        }
    }
    playbackDialog?.let { type ->
        PlaybackDialog(
            type = type,
            settings =
                PlaybackSettings(
                    showDebugInfo = showDebugInfo,
                    audioIndex = state.currentPlayback?.audioIndex,
                    audioStreams = state.currentMediaInfo.audioStreams,
                    subtitleIndex = state.currentPlayback?.subtitleIndex,
                    subtitleStreams = state.currentMediaInfo.subtitleStreams,
                    playbackSpeed = playbackSpeed,
                    contentScale = contentScale,
                    subtitleDelay = state.currentPlayback?.subtitleDelay ?: Duration.ZERO,
                    hasSubtitleDownloadPermission =
                        remember(userDto) { userDto?.policy?.let { it.isAdministrator || it.enableSubtitleManagement } == true },
                    // TODO Passing through audio prevents changing playback speed
                    // See https://github.com/damontecres/Wholphin/issues/164
                    playbackSpeedEnabled = playerBackend == PlayerBackend.MPV || state.currentPlayback?.audioDecoder != null,
                    maxBitrate = state.maxBitrate,
                    enhanceDialogue =
                        enhanceDialogue.takeIf {
                            val playback = state.currentPlayback
                            val channels =
                                playback?.mediaSourceInfo?.mediaStreams?.firstOrNull {
                                    it.type == MediaStreamType.AUDIO && it.index == playback.audioIndex
                                }?.channels ?: 0
                            viewModel.stereoMixActive && channels > 2
                        },
                    subtitleLook =
                        subtitleLook ?: preferences.appPreferences.interfacePreferences.subtitlesPreferences.look,
                    audioSyncMs = audioSyncMs,
                    audioSyncForEpisode = state.currentPlayback?.item?.type == BaseItemKind.EPISODE,
                ),
            onDismissRequest = {
                playbackDialog =
                    when (type) {
                        // Go back to settings dialog
                        PlaybackDialogType.PLAYBACK_SPEED,
                        PlaybackDialogType.VIDEO_SCALE,
                        PlaybackDialogType.BITRATE,
                        -> PlaybackDialogType.SETTINGS

                        PlaybackDialogType.AUDIO_SYNC -> PlaybackDialogType.AUDIO

                        else -> null
                    }
                if (controllerViewState.controlsVisible) {
                    controllerViewState.pulseControls()
                }
            },
            onControllerInteraction = {
                controllerViewState.pulseControls(Long.MAX_VALUE)
            },
            onClickPlaybackDialogType = {
                if (it == PlaybackDialogType.SUBTITLE_DELAY) {
                    // Hide controls so subtitles are fully visible
                    controllerViewState.hideControls()
                }
                playbackDialog = it
            },
            onPlaybackActionClick = onPlaybackActionClick,
            onChangeSubtitleDelay = { viewModel.updateSubtitleDelay(it) },
            enableSubtitleDelay = player is MpvPlayer,
            enableVideoScale = player !is MpvPlayer,
        )
    }
}

/** Up Next scales the picture to this much of the screen; the panel fills the rest below it. */
private const val UP_NEXT_SCALE = 0.6f

/** How far subtitles rise while the controls show, as a fraction of the picture's height. */
private const val SUBTITLE_LIFT = 0.30f
