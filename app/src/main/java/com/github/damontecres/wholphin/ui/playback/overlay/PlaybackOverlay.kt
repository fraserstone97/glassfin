package com.github.damontecres.wholphin.ui.playback.overlay

import com.github.damontecres.wholphin.ui.glass.ap
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOut
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.components.TimeDisplay
import com.github.damontecres.wholphin.ui.playback.AnalyticsState
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import com.github.damontecres.wholphin.ui.playback.PlaybackDialogType
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.TrickplayInfo
import kotlin.time.Duration

/**
 * The overlay during playback showing controls, seek preview image, debug info, etc
 */
@Composable
fun PlaybackOverlay(
    item: BaseItem?,
    chapters: List<Chapter>,
    player: Player,
    controllerViewState: ControllerViewState,
    showPlay: Boolean,
    showClock: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekBarChange: (Long) -> Unit,
    showDebugInfo: Boolean,
    currentPlayback: CurrentPlayback?,
    currentSegment: MediaSegmentDto?,
    analyticsState: AnalyticsState,
    queue: List<PlaylistItem>,
    modifier: Modifier = Modifier,
    trickplayInfo: TrickplayInfo? = null,
    trickplayUrlFor: (Int) -> String? = { null },
    onClickPlaylist: (BaseItem) -> Unit = {},
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val seekBarFocused by seekBarInteractionSource.collectIsFocusedAsState()
    // Will be used for preview/trick play images
    var seekProgressMs by remember(seekBarFocused) { mutableLongStateOf(player.currentPosition) }
    var seekProgressPercent = (seekProgressMs.toDouble() / player.duration).toFloat()

    val density = LocalDensity.current

    // Glassfin: where the scrub bar's top sits, from the overlay's bottom, for the preview picture.
    var overlayBottomPx by remember { mutableFloatStateOf(0f) }
    var barTopPx by remember { mutableFloatStateOf(0f) }

    // This will be calculated after composition
    var controllerHeight by remember { mutableStateOf(0.dp) }
    var state by remember(controllerViewState.controlsVisible) {
        mutableStateOf(if (controllerViewState.controlsVisible) OverlayViewState.CONTROLLER else OverlayViewState.HIDDEN)
    }
    // The tvOS staged entry plays when the controls appear, not when coming back from a row.
    var staged by remember(controllerViewState.controlsVisible) { mutableStateOf(true) }
    val onChangeState = { newState: OverlayViewState ->
        staged = false
        state = newState
    }

    Box(
        modifier =
            modifier.onGloballyPositioned {
                overlayBottomPx = it.positionInRoot().y + it.size.height
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = controllerViewState.controlsVisible && !showDebugInfo,
            enter = fadeIn(tween(400)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.matchParentSize(),
        ) {
            // Glassfin: tvOS's dimming rises from the bottom and leaves the picture above clear.
            val scrimBrush =
                remember {
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.42f to Color.Transparent,
                        0.7f to Color.Black.copy(alpha = 0.32f),
                        1f to Color.Black.copy(alpha = 0.72f),
                    )
                }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(scrimBrush),
            )
        }

        AnimatedContent(
            targetState = state,
            label = "controls transition",
            transitionSpec = {
                if (initialState == OverlayViewState.HIDDEN || targetState == OverlayViewState.HIDDEN) {
                    // The controller stages its own entry; leaving is a plain fade.
                    fadeIn(tween(1)).togetherWith(fadeOut(tween(300)))
                } else if (targetState.ordinal > initialState.ordinal) {
                    // Moving down, so move content up
                    (slideInVertically { it / 2 } + fadeIn()).togetherWith(slideOutVertically { -it / 2 } + fadeOut())
                } else {
                    // Moving up
                    (slideInVertically { -it / 2 } + fadeIn()).togetherWith(slideOutVertically { it / 2 } + fadeOut())
                }
            },
        ) { targetState ->
            when (targetState) {
                OverlayViewState.HIDDEN -> {
                    // Necessary so the bounds for animation are full width
                    Box(Modifier.fillMaxWidth())
                }

                OverlayViewState.CONTROLLER -> {
                    if (seekBarFocused) {
                        LaunchedEffect(Unit) {
                            seekProgressPercent =
                                (player.currentPosition.toFloat() / player.duration)
                        }
                    }
                    val nextState =
                        remember(chapters, nextEnabled) {
                            if (chapters.isNotEmpty()) {
                                OverlayViewState.CHAPTERS
                            } else if (nextEnabled) {
                                OverlayViewState.QUEUE
                            } else {
                                null
                            }
                        }
                    PlaybackController(
                        item = item,
                        nextState = nextState,
                        player = player,
                        controllerViewState = controllerViewState,
                        showPlay = showPlay,
                        previousEnabled = previousEnabled,
                        nextEnabled = nextEnabled,
                        seekEnabled = seekEnabled,
                        seekBack = seekBack,
                        skipBackOnResume = skipBackOnResume,
                        seekForward = seekForward,
                        onPlaybackActionClick = onPlaybackActionClick,
                        onClickPlaybackDialogType = onClickPlaybackDialogType,
                        onSeekBarChange = {
                            onSeekBarChange(it)
                            seekProgressMs = it
                        },
                        currentSegment = currentSegment,
                        onChangeState = onChangeState,
                        staged = staged,
                        hasChapters = chapters.isNotEmpty(),
                        barModifier =
                            Modifier.onGloballyPositioned {
                                barTopPx = it.positionInRoot().y
                            },
                        modifier =
                            Modifier
                                .onGloballyPositioned {
                                    controllerHeight = with(density) { it.size.height.toDp() }
                                },
                        seekBarInteractionSource = seekBarInteractionSource,
                    )
                }

                OverlayViewState.CHAPTERS -> {
                    if (chapters.isNotEmpty()) {
                        ChapterRowOverlay(
                            player = player,
                            controllerViewState = controllerViewState,
                            chapters = chapters,
                            hasNext = nextEnabled,
                            onChangeState = onChangeState,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                OverlayViewState.QUEUE -> {
                    if (nextEnabled) {
                        QueueRowOverlay(
                            queue = queue,
                            controllerViewState = controllerViewState,
                            nextState =
                                remember(chapters) {
                                    if (chapters.isNotEmpty()) {
                                        OverlayViewState.CHAPTERS
                                    } else {
                                        OverlayViewState.CONTROLLER
                                    }
                                },
                            onChangeState = onChangeState,
                            onClickPlaylist = onClickPlaylist,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // Trickplay: the preview picture rides above the playhead while scrubbing.
            AnimatedVisibility(
                visible = controllerViewState.controlsVisible && seekProgressPercent >= 0 && seekBarFocused,
                enter = fadeIn(tween(200)) + scaleIn(tween(250), initialScale = 0.92f),
                exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.96f),
                modifier = Modifier.matchParentSize(),
            ) {
                val barFromBottom = with(density) { (overlayBottomPx - barTopPx).coerceAtLeast(0f).toDp() }
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 80.ap),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            Modifier
                                .align(Alignment.BottomStart)
                                .offsetByPercent(
                                    xPercentage = seekProgressPercent.coerceIn(0f, 1f),
                                ).padding(bottom = barFromBottom + 28.ap),
                    ) {
                        TrickplayPreview(
                            seekProgressMs = seekProgressMs,
                            trickplayInfo = trickplayInfo,
                            trickplayUrlFor = trickplayUrlFor,
                        )
                    }
                }
            }
        }

        // Glassfin: no logo at the top; tvOS keeps the picture clear above the controls.
        AnimatedVisibility(
            visible = !showDebugInfo && showClock && controllerViewState.controlsVisible,
            enter = slideIn { IntOffset(x = it.width / 2, y = -it.height / 2) } + fadeIn(),
            exit = slideOut { IntOffset(x = it.width / 2, y = -it.height / 2) } + fadeOut(),
            modifier =
                Modifier
                    .align(Alignment.TopEnd),
        ) {
            TimeDisplay()
        }

        // Debug overlay
        AnimatedVisibility(
            visible = showDebugInfo && controllerViewState.controlsVisible,
            enter = slideInVertically() + fadeIn(),
            exit = slideOutVertically() + fadeOut(),
            modifier =
                Modifier
                    .align(Alignment.TopStart),
        ) {
            val configuration = LocalConfiguration.current
            val height =
                remember(
                    configuration,
                    controllerHeight,
                ) { configuration.screenHeightDp.dp - controllerHeight }
            PlaybackDebugOverlay(
                analyticsState = analyticsState,
                currentPlayback = currentPlayback,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .heightIn(max = height)
                        .padding(bottom = 16.dp)
                        .background(AppColors.TransparentBlack50)
                        .padding(8.dp)
                        .onFocusChanged {
                            if (it.hasFocus) {
                                // If Debug overlay gains focus, do not hide the controls
                                controllerViewState.pulseControls(Long.MAX_VALUE)
                            } else {
                                controllerViewState.pulseControls()
                            }
                        },
            )
        }
    }
}

/**
 * The view state of the overlay
 */
enum class OverlayViewState {
    HIDDEN,
    CONTROLLER,
    CHAPTERS,
    QUEUE,
}
