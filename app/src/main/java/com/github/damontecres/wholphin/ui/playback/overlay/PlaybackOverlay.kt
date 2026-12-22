package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import com.github.damontecres.wholphin.ui.glass.GlassDebug
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.ShadeCache
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.playback.AnalyticsState
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.CurrentPlayback
import com.github.damontecres.wholphin.ui.playback.PlaybackDialogType
import com.github.damontecres.wholphin.ui.util.LocalClock
import com.github.damontecres.wholphin.ui.util.rememberCornerInUse
import kotlinx.coroutines.delay
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.api.TrickplayInfo
import kotlin.math.roundToInt
import kotlin.time.Duration

/**
 * The overlay during playback showing controls, seek preview image, debug info, etc
 *
 * @param seekBarState the page's seek state, for the scrub bar's click-to-seek; when left out, the
 * one [rememberSeekBarState] made for [player] is used
 */
@OptIn(UnstableApi::class)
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
    seekBarState: SeekBarState? = null,
) {
    val seekBarFocused by seekBarInteractionSource.collectIsFocusedAsState()
    // Where the preview picture is: playback's position as the bar gains focus, then the head the
    // bar reports. Losing focus keeps the last one, so the picture doesn't jump as it fades away.
    val lastPreview = remember { arrayOfNulls<MutableLongState>(1) }
    val previewPosition =
        remember(seekBarFocused) {
            lastPreview[0]?.takeIf { !seekBarFocused }
                ?: mutableLongStateOf(player.currentPosition).also { lastPreview[0] = it }
        }
    val currentPreview by rememberUpdatedState(previewPosition)

    val density = LocalDensity.current
    val trickplayImages = rememberTrickplayImages(trickplayInfo, trickplayUrlFor)
    val scrubHooks =
        remember(player, seekBarState) {
            ScrubHooks(
                commit = { resume -> (seekBarState ?: SeekBarState.of(player))?.commitNow(resume) },
                isSeekPending = { (seekBarState ?: SeekBarState.of(player))?.isSeekPending == true },
                onHead = { currentPreview.longValue = it },
            )
        }

    // Glassfin: where the scrub bar's top sits, from the overlay's bottom, for the preview picture.
    var overlayBottomPx by remember { mutableFloatStateOf(0f) }
    var barTopPx by remember { mutableFloatStateOf(0f) }

    // This will be calculated after composition
    var controllerHeight by remember { mutableStateOf(0.dp) }
    var state by remember(controllerViewState.controlsVisible) {
        mutableStateOf(if (controllerViewState.controlsVisible) OverlayViewState.CONTROLLER else OverlayViewState.HIDDEN)
    }
    // The controls fade in when the controls appear, not when coming back from a row.
    var arriving by remember(controllerViewState.controlsVisible) { mutableStateOf(true) }
    val onChangeState = { newState: OverlayViewState ->
        arriving = false
        state = newState
    }

    // The dimming and the clock come and go with the controls, read only while drawing so the
    // fade redraws without recomposing.
    val controlsShown = controllerViewState.controlsVisible && !showDebugInfo
    val overlayFade =
        animateFloatAsState(
            targetValue = if (controlsShown) 1f else 0f,
            animationSpec = tween(if (controlsShown) SHOW_MS else HIDE_MS, easing = LinearEasing),
            label = "overlay fade",
        )
    val overlayDrawn by remember { derivedStateOf { overlayFade.value > 0f } }

    // Sheets for the scrub preview: the ones around playback as the bar gains focus, dropped a
    // moment after the controls go away.
    LaunchedEffect(seekBarFocused, trickplayImages) {
        if (seekBarFocused) trickplayImages?.prefetchAround(player.currentPosition)
    }
    LaunchedEffect(controllerViewState.controlsVisible, trickplayImages) {
        if (!controllerViewState.controlsVisible) {
            delay(TRICKPLAY_KEEP_MS)
            trickplayImages?.clear()
        }
    }
    // The Info, chapter and Up Next stills load once the controls have finished arriving, so
    // they're in memory before any of those rows slides in.
    val context = LocalContext.current
    val imageUrlService = LocalImageUrlService.current
    LaunchedEffect(controllerViewState.controlsVisible, item, chapters, queue, nextEnabled) {
        if (controllerViewState.controlsVisible) {
            delay(ROW_STILLS_DELAY_MS)
            item?.let { queueStillUrl(imageUrlService, it, density.density) }?.let { prefetchRowStill(context, it, density.density) }
            prefetchChapterStills(context, imageUrlService, density.density, chapters, player.currentPosition)
            if (nextEnabled) prefetchQueueStills(context, imageUrlService, density.density, queue)
        }
    }

    Box(
        modifier =
            modifier.onGloballyPositioned {
                overlayBottomPx = it.positionInRoot().y + it.size.height
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        // Glassfin: tvOS's dimming rises from the bottom and leaves the picture above clear. Only
        // the part that darkens is drawn, from a small baked picture of the gradient, faded as it
        // is drawn rather than through a layer.
        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(SCRIM_HEIGHT)
                    .drawWithCache {
                        val w = size.width.roundToInt()
                        val h = size.height.roundToInt()
                        if (w <= 0 || h <= 0) return@drawWithCache onDrawBehind { }
                        val shade =
                            ShadeCache.get("player-scrim", w, h, this) {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.483f to Color.Black.copy(alpha = 0.32f),
                                        1f to Color.Black.copy(alpha = 0.72f),
                                    ),
                                )
                            }
                        onDrawBehind {
                            val a = overlayFade.value
                            if (a <= 0f || GlassDebug.skip("scrim")) return@onDrawBehind
                            drawImage(
                                image = shade,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(shade.width, shade.height),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(w, h),
                                alpha = a,
                                filterQuality = FilterQuality.Low,
                            )
                        }
                    },
        )

        AnimatedContent(
            targetState = state,
            label = "controls transition",
            // Rows stay anchored to the bottom, and nothing animates the container's size: the
            // controller fades in in place.
            contentAlignment = Alignment.BottomCenter,
            transitionSpec = {
                if (initialState == OverlayViewState.HIDDEN || targetState == OverlayViewState.HIDDEN) {
                    // Leaving fades each part as it draws (see hideFade), not through a layer
                    fadeIn(tween(1)) togetherWith ExitTransition.None using null
                } else if (targetState.ordinal > initialState.ordinal) {
                    // Moving down, so move content up
                    (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) using null
                } else {
                    // Moving up
                    (slideInVertically { -it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut()) using null
                }
            },
        ) { targetState ->
            val hide = hideFade { state == OverlayViewState.HIDDEN }
            when (targetState) {
                OverlayViewState.HIDDEN -> {
                    // Necessary so the bounds for animation are full width
                    Box(Modifier.fillMaxWidth())
                }

                OverlayViewState.CONTROLLER -> {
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
                            trickplayImages?.onScrub(fromMs = currentPreview.longValue, toMs = it)
                            currentPreview.longValue = it
                        },
                        currentSegment = currentSegment,
                        onChangeState = onChangeState,
                        fadeIn = arriving,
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
                        exitAlpha = { hide.value },
                        scrubHooks = scrubHooks,
                        hasInfo = item != null,
                    )
                }

                OverlayViewState.INFO -> {
                    if (item != null) {
                        InfoRowOverlay(
                            item = item,
                            player = player,
                            controllerViewState = controllerViewState,
                            downState =
                                if (chapters.isNotEmpty()) {
                                    OverlayViewState.CHAPTERS
                                } else if (nextEnabled) {
                                    OverlayViewState.QUEUE
                                } else {
                                    null
                                },
                            onChangeState = onChangeState,
                            modifier = Modifier.fillMaxWidth().fadedBy(hide),
                        )
                    }
                }

                OverlayViewState.CHAPTERS -> {
                    if (chapters.isNotEmpty()) {
                        ChapterRowOverlay(
                            player = player,
                            controllerViewState = controllerViewState,
                            chapters = chapters,
                            hasNext = nextEnabled,
                            onChangeState = onChangeState,
                            modifier = Modifier.fillMaxWidth().fadedBy(hide),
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
                            modifier = Modifier.fillMaxWidth().fadedBy(hide),
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            // Trickplay: the preview picture rides above the playhead while scrubbing. It grows
            // out of the playhead on its own small layer; nothing full-screen is faded.
            AnimatedVisibility(
                visible = controllerViewState.controlsVisible && seekBarFocused && player.duration > 0,
                enter = EnterTransition.None,
                exit = ExitTransition.None,
                modifier = Modifier.matchParentSize(),
            ) {
                val seekProgressMs = previewPosition.longValue
                val seekProgressPercent = (seekProgressMs.toDouble() / player.duration).toFloat()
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
                                ).padding(bottom = barFromBottom + 28.ap)
                                .animateEnterExit(
                                    enter =
                                        fadeIn(tween(200)) +
                                            scaleIn(tween(250), initialScale = 0.92f, transformOrigin = PREVIEW_ORIGIN),
                                    exit =
                                        fadeOut(tween(150)) +
                                            scaleOut(tween(150), targetScale = 0.96f, transformOrigin = PREVIEW_ORIGIN),
                                ),
                    ) {
                        TrickplayPreview(
                            seekProgressMs = seekProgressMs,
                            trickplayInfo = trickplayInfo,
                            trickplayUrlFor = trickplayUrlFor,
                            images = trickplayImages,
                        )
                    }
                }
            }
        }

        // Glassfin: no logo at the top; tvOS keeps the picture clear above the controls. The clock
        // gives way to Glass Home's mute circle, which sits in the same corner.
        val cornerInUse by rememberCornerInUse()
        val clockFade = animateFloatAsState(if (cornerInUse) 0f else 1f, tween(CLOCK_FADE_MS), label = "clock")
        if (showClock && (controlsShown || overlayDrawn)) {
            PlayerClock(
                alpha = { overlayFade.value * clockFade.value },
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(end = 80.ap, top = 54.ap),
            )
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
 * The fade as the controls hide, for content of the controls' AnimatedContent: 1, falling to 0
 * over [HIDE_MS] while this content leaves and [hiding] says the controls are going away. Read it
 * only while drawing; AnimatedContent keeps the content until it has finished.
 */
@Composable
private fun AnimatedContentScope.hideFade(hiding: () -> Boolean): State<Float> =
    transition.animateFloat(transitionSpec = { tween(HIDE_MS) }, label = "hide") {
        if (it == EnterExitState.PostExit && hiding()) 0f else 1f
    }

/** Fades content by [fade] as each part draws, so nothing is drawn offscreen first. */
private fun Modifier.fadedBy(fade: State<Float>): Modifier =
    graphicsLayer {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = fade.value
    }

/**
 * tvOS's clock at the top right over the video, in tabular figures so it holds still. Nothing
 * dims the top of the picture, so a soft shadow keeps it readable over a bright sky or a white
 * wall, as tvOS's does.
 */
@Composable
private fun PlayerClock(
    alpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val time by LocalClock.current.timeString
    BasicText(
        text = time,
        style = GlassType.Callout.semibold.copy(fontFeatureSettings = "tnum", shadow = ClockShadow),
        color = { Color.White.copy(alpha = 0.85f) },
        maxLines = 1,
        modifier =
            modifier.graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                this.alpha = alpha()
            },
    )
}

/** The clock goes, and comes back, as quickly as the mute circle it makes way for. */
private const val CLOCK_FADE_MS = 160

/** How long the controls take to fade away. */
private const val HIDE_MS = 200

/** Wide and faint: reads as a darker patch around the figures, not as an outline. */
private val ClockShadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 1f), 10f)

/** The dimming covers the bottom 58 % of the screen; the picture above it is left alone. */
private const val SCRIM_HEIGHT = 0.58f

/** The scrub preview grows from, and shrinks back to, the middle of its bottom edge. */
private val PREVIEW_ORIGIN = TransformOrigin(0.5f, 1f)

/** Trickplay sheets stay this long after the controls go, in case they come straight back. */
private const val TRICKPLAY_KEEP_MS = 1_000L

/** A moment after the controls have arrived, so loading stills can't make them stutter. */
private const val ROW_STILLS_DELAY_MS = 400L

/**
 * The view state of the overlay
 */
enum class OverlayViewState {
    HIDDEN,
    CONTROLLER,

    /** What is playing, with its synopsis; between the controls and the chapters. */
    INFO,
    CHAPTERS,
    QUEUE,
}
