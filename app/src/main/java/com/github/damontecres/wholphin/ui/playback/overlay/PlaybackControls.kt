@file:kotlin.OptIn(ExperimentalMaterial3Api::class)

package com.github.damontecres.wholphin.ui.playback.overlay

import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleLook
import com.github.damontecres.wholphin.ui.playback.PlayerMenuPadding
import com.github.damontecres.wholphin.ui.glass.GlassMenuRow
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import kotlin.math.abs
import kotlin.math.roundToInt
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.contentColor
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.asp
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.GlassIcons
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import com.github.damontecres.wholphin.ui.glass.GlassFocusState
import com.github.damontecres.wholphin.ui.glass.GlassCircleButton
import com.github.damontecres.wholphin.ui.glass.GlassButton
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.preferences.AppThemeColors
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.PlaybackDialogType
import com.github.damontecres.wholphin.ui.seekBack
import com.github.damontecres.wholphin.ui.seekForward
import com.github.damontecres.wholphin.ui.skipStringRes
import com.github.damontecres.wholphin.ui.theme.LocalTheme
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSegmentDto
import org.jellyfin.sdk.model.extensions.ticks
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Possible actions the user can take during playback
 */
sealed interface PlaybackAction {
    data object ShowDebug : PlaybackAction

    data object ShowPlaylist : PlaybackAction

    data object ShowVideoFilterDialog : PlaybackAction

    data object SearchCaptions : PlaybackAction

    data class ToggleCaptions(
        val index: Int,
    ) : PlaybackAction

    data class ToggleAudio(
        val index: Int,
    ) : PlaybackAction

    data class PlaybackSpeed(
        val value: Float,
    ) : PlaybackAction

    data class Scale(
        val scale: ContentScale,
    ) : PlaybackAction

    data object Previous : PlaybackAction

    data object Next : PlaybackAction

    data class ChangeBitrate(
        val maxBitrate: Long,
    ) : PlaybackAction

    /** Glassfin: tvOS's "Enhance Dialogue" in the Audio menu. */
    data class EnhanceDialogue(
        val on: Boolean,
    ) : PlaybackAction

    /** Glassfin: the subtitles' look, from the Subtitles menu. */
    data class SetSubtitleLook(
        val look: SubtitleLook,
    ) : PlaybackAction

    /** Glassfin: Audio Sync for this episode or film, in ms (positive holds the picture back). */
    data class SetAudioSync(
        val ms: Int,
    ) : PlaybackAction
}

/**
 * UI for actual playback controls such as seek bar, play/pause and seek buttons
 */
@OptIn(UnstableApi::class)
@Composable
fun PlaybackControls(
    player: Player,
    controllerViewState: ControllerViewState,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekProgress: (Long) -> Unit,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBarIntervals: Int,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    currentSegment: MediaSegmentDto?,
    modifier: Modifier = Modifier,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    endsAt: String? = null,
    extraButtons: @Composable RowScope.() -> Unit = {},
    fade: () -> Float = { 1f },
    barModifier: Modifier = Modifier,
    onDownFromButtons: (() -> Unit)? = null,
    scrubHooks: ScrubHooks = ScrubHooks.None,
) {
    val scope = rememberCoroutineScope()

    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val onControllerInteraction = {
        scope.launch(ExceptionHandler()) {
            bringIntoViewRequester.bringIntoView()
        }
        controllerViewState.pulseControls()
    }
    LaunchedEffect(controllerViewState.controlsVisible) {
        if (controllerViewState.controlsVisible) {
            initialFocusRequester.tryRequestFocus()
        }
    }
    // Glassfin: tvOS 26's player. The scrub bar spans the safe area with the times under it; the
    // transport circles and any text capsules (Chapters, Up Next, Skip Intro) sit below it.
    Column(
        modifier = modifier.bringIntoViewRequester(bringIntoViewRequester),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        SeekBar(
            player = player,
            controllerViewState = controllerViewState,
            onSeekProgress = onSeekProgress,
            interactionSource = seekBarInteractionSource,
            isEnabled = seekEnabled,
            intervals = seekBarIntervals,
            seekBack = seekBack,
            seekForward = seekForward,
            endsAt = endsAt,
            scrubHooks = scrubHooks,
            modifier =
                barModifier.fillMaxWidth().graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = fade()
                },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.ap),
            modifier =
                Modifier
                    .padding(top = 18.ap)
                    .fillMaxWidth()
                    .graphicsLayer {
                        // Not clipped to the row while fading in: Play/Pause has focus and its
                        // plate reaches past the row's edges
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = fade()
                    }
                    // Down from the bar comes back to the button last used (Play/Pause at first);
                    // Down from the buttons opens the chapters or queue row, as a swipe down on tvOS.
                    .onPreviewKeyEvent {
                        if (onDownFromButtons != null && it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown) {
                            onDownFromButtons()
                            true
                        } else {
                            false
                        }
                    }.focusRestorer(initialFocusRequester)
                    .focusGroup(),
        ) {
            PlaybackButtons(
                player = player,
                initialFocusRequester = initialFocusRequester,
                onControllerInteraction = onControllerInteraction,
                onPlaybackActionClick = onPlaybackActionClick,
                showPlay = showPlay,
                previousEnabled = previousEnabled,
                nextEnabled = nextEnabled,
                seekBack = seekBack,
                seekForward = seekForward,
                skipBackOnResume = skipBackOnResume,
            )
            extraButtons()
            Spacer(Modifier.weight(1f))
            currentSegment?.let { segment ->
                GlassButton(
                    text = stringResource(segment.type.skipStringRes),
                    onClick = {
                        player.seekTo(segment.endTicks.ticks.inWholeMilliseconds)
                    },
                    heightPx = 61,
                    style = GlassStyle.Player,
                    onFocus = { controllerViewState.pulseControls() },
                )
            }
        }
    }
}

@OptIn(UnstableApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SeekBar(
    player: Player,
    isEnabled: Boolean,
    intervals: Int,
    controllerViewState: ControllerViewState,
    onSeekProgress: (Long) -> Unit,
    seekBack: Duration,
    seekForward: Duration,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    endsAt: String? = null,
    scrubHooks: ScrubHooks = ScrubHooks.None,
) {
    val isFocused by interactionSource.collectIsFocusedAsState()
    val hooks by rememberUpdatedState(scrubHooks)
    var bufferedProgress by remember(player) { mutableFloatStateOf(player.bufferedPosition.toFloat() / player.duration) }
    var position by remember(player) { mutableLongStateOf(player.currentPosition) }
    var progress by remember(player) { mutableFloatStateOf(player.currentPosition.toFloat() / player.duration) }
    // The scrub head: where Left and Right have moved to, shown until the seek has landed.
    var hasSeeked by remember(player) { mutableStateOf(false) }
    var seekPositionMs by remember(player) { mutableLongStateOf(0L) }

    fun landed(livePositionMs: Long): Boolean = abs(livePositionMs - seekPositionMs) < SCRUB_LANDED_MS

    LaunchedEffect(player) {
        // A seek that resumes at once can run past the landing window before it is seen, so a
        // scrub also counts as landed a little while after nothing is left waiting.
        var settleTicks = 0
        while (isActive) {
            bufferedProgress = player.bufferedPosition.toFloat() / player.duration
            position = player.currentPosition
            progress = player.currentPosition.toFloat() / player.duration
            if (!hasSeeked || hooks.isSeekPending()) {
                settleTicks = 0
            } else if (landed(position) || ++settleTicks >= SCRUB_SETTLE_TICKS) {
                hasSeeked = false
                settleTicks = 0
            }
            if (isFocused) hooks.onHead(if (hasSeeked) seekPositionMs else position)
            delay(250L)
        }
    }
    LaunchedEffect(isFocused) {
        if (isFocused) {
            hooks.onHead(player.currentPosition)
        } else if (hasSeeked) {
            // Leaving the bar applies a waiting scrub straight away, and the knob goes back to
            // following playback
            hasSeeked = false
            hooks.commit(false)
            // Show where it went now, not the old position until the next tick
            position = player.currentPosition
            progress = player.currentPosition.toFloat() / player.duration
        }
    }
    DisposableEffect(Unit) {
        onDispose { hooks.commit(false) }
    }
    val durationMs = player.duration
    val shownMs = if (hasSeeked) seekPositionMs else position
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IntervalSeekBarImpl(
            progress = if (hasSeeked) (seekPositionMs.toDouble() / durationMs).toFloat() else progress,
            bufferedProgress = bufferedProgress,
            onSeek = {
                seekPositionMs = it
                hasSeeked = true
                onSeekProgress(it)
                hooks.onHead(it)
            },
            controllerViewState = controllerViewState,
            modifier = Modifier.fillMaxWidth(),
            interactionSource = interactionSource,
            enabled = isEnabled,
            durationMs = durationMs,
            seekBack = seekBack,
            seekForward = seekForward,
            headMs = {
                // The next move starts from the scrub head, or from playback once that seek is in
                val live = player.currentPosition
                if (hasSeeked && !hooks.isSeekPending() && landed(live)) hasSeeked = false
                if (hasSeeked) seekPositionMs else live
            },
            liveProgress = if (hasSeeked) progress else -1f,
            onSelect = if (scrubHooks === ScrubHooks.None) null else ({ hooks.commit(true) }),
        )
        SeekTimecodes(
            positionMs = shownMs,
            durationMs = durationMs,
            endsAt = endsAt,
            modifier = Modifier.fillMaxWidth().padding(top = 12.ap),
        )
    }
}

/** A scrub has landed once playback is this close to where it was sent. */
private const val SCRUB_LANDED_MS = 1500L

/** Ticks (of 250 ms) after which a scrub with nothing left waiting counts as landed anyway. */
private const val SCRUB_SETTLE_TICKS = 6

@Composable
fun SeekTimecodes(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier,
    endsAt: String? = null,
) {
    // Glassfin: the elapsed time under the playhead (kept clear of the ends), the remaining time
    // under the bar's right end, as tvOS's player.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val resources = LocalResources.current
        val positionSec = positionMs / 1000
        val remainingSec = ((durationMs - positionMs) / 1000).coerceAtLeast(0)
        val positionText = remember(positionSec) { clockTime(positionSec * 1000) }
        // Nothing until the length is known
        val remainingText =
            remember(remainingSec, durationMs > 0) { if (durationMs > 0) "−" + clockTime(remainingSec * 1000) else "" }
        val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
        var elapsedW by remember { mutableIntStateOf(0) }
        var remainingW by remember { mutableIntStateOf(0) }
        // Tabular figures, so the times hold still as the digits change
        val style = GlassType.Body.semibold.copy(fontFeatureSettings = "tnum")
        BoxWithConstraints(modifier) {
            val full = constraints.maxWidth
            val gap = with(LocalDensity.current) { 24.ap.roundToPx() }
            val x =
                (fraction * full - elapsedW / 2f)
                    .coerceIn(0f, (full - remainingW - gap - elapsedW).coerceAtLeast(0).toFloat())
            BasicText(
                text = positionText,
                style = style,
                color = { Color.White.copy(alpha = 0.85f) },
                modifier =
                    Modifier
                        .onSizeChanged { elapsedW = it.width }
                        .offset { IntOffset(x.roundToInt(), 0) },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.ap),
                modifier = Modifier.align(Alignment.TopEnd).onSizeChanged { remainingW = it.width },
            ) {
                endsAt?.let {
                    BasicText(
                        text = it,
                        style = GlassType.Body.copy(fontFeatureSettings = "tnum"),
                        color = { Color.White.copy(alpha = 0.55f) },
                    )
                }
                BasicText(text = remainingText, style = style, color = { Color.White.copy(alpha = 0.85f) })
            }
        }
    }
}

val buttonSpacing = 12.dp

@Composable
fun LeftPlaybackButtons(
    onControllerInteraction: () -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(24.ap),
    ) {
        GlassCircleButton(
            icon = GlassIcons.Gear,
            description = stringResource(R.string.settings),
            onClick = {
                onControllerInteraction.invoke()
                onClickPlaybackDialogType.invoke(PlaybackDialogType.SETTINGS)
            },
            onFocus = onControllerInteraction,
            sizePx = PLAYER_CIRCLE,
            style = GlassStyle.Player,
        )
    }
}

/** Glassfin: tvOS's subtitle and audio circles, above the bar's right end. */
@Composable
fun RightPlaybackButtons(
    onControllerInteraction: () -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(24.ap),
    ) {
        GlassCircleButton(
            icon = GlassIcons.Subtitles,
            description = "Subtitles",
            onClick = {
                onControllerInteraction.invoke()
                onClickPlaybackDialogType.invoke(PlaybackDialogType.CAPTIONS)
            },
            onFocus = onControllerInteraction,
            sizePx = PLAYER_CIRCLE,
            style = GlassStyle.Player,
        )
        GlassCircleButton(
            icon = GlassIcons.Speaker,
            description = "Audio",
            onClick = {
                onControllerInteraction.invoke()
                onClickPlaybackDialogType.invoke(PlaybackDialogType.AUDIO)
            },
            onFocus = onControllerInteraction,
            sizePx = PLAYER_CIRCLE,
            style = GlassStyle.Player,
        )
    }
}

/** tvOS's player circles are 70 px. */
const val PLAYER_CIRCLE = 70

@OptIn(UnstableApi::class)
@Composable
fun PlaybackButtons(
    player: Player,
    initialFocusRequester: FocusRequester,
    onControllerInteraction: () -> Unit,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    modifier: Modifier = Modifier,
) {
    // Glassfin: glass circles; Previous and Next only when there is somewhere to go.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(24.ap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (previousEnabled) {
                GlassCircleButton(
                    icon = GlassIcons.SkipPrevious,
                    description = "Previous",
                    onClick = {
                        onControllerInteraction.invoke()
                        onPlaybackActionClick.invoke(PlaybackAction.Previous)
                    },
                    onFocus = onControllerInteraction,
                    sizePx = PLAYER_CIRCLE,
                    style = GlassStyle.Player,
                )
            }
            JumpButton(
                seconds = seekBack.inWholeSeconds,
                forward = false,
                onClick = {
                    onControllerInteraction.invoke()
                    player.seekBack(seekBack)
                },
                onFocus = onControllerInteraction,
            )
            GlassCircleButton(
                icon = if (showPlay) GlassIcons.Play else GlassIcons.Pause,
                description = if (showPlay) "Play" else "Pause",
                focusRequester = initialFocusRequester,
                onClick = {
                    onControllerInteraction.invoke()
                    if (showPlay) {
                        player.play()
                        skipBackOnResume?.let {
                            player.seekBack(it)
                        }
                    } else {
                        player.pause()
                    }
                },
                onFocus = onControllerInteraction,
                sizePx = PLAYER_CIRCLE,
                style = GlassStyle.Player,
            )
            JumpButton(
                seconds = seekForward.inWholeSeconds,
                forward = true,
                onClick = {
                    onControllerInteraction.invoke()
                    player.seekForward(seekForward)
                },
                onFocus = onControllerInteraction,
            )
            if (nextEnabled) {
                GlassCircleButton(
                    icon = GlassIcons.SkipNext,
                    description = "Next",
                    onClick = {
                        onControllerInteraction.invoke()
                        onPlaybackActionClick.invoke(PlaybackAction.Next)
                    },
                    onFocus = onControllerInteraction,
                    sizePx = PLAYER_CIRCLE,
                    style = GlassStyle.Player,
                )
            }
        }
    }
}

/** A jump circle: tvOS's open arrow loop with the seconds inside it, drawn to fit the circle. */
@Composable
private fun JumpButton(
    seconds: Long,
    forward: Boolean,
    onClick: () -> Unit,
    onFocus: () -> Unit,
) {
    val state = remember { GlassFocusState() }
    val measurer = rememberTextMeasurer()
    val style = GlassType.Caption2.bold.copy(fontSize = 15.asp, letterSpacing = 0.sp)
    val label = seconds.toString()
    Box(contentAlignment = Alignment.Center) {
        GlassCircleButton(
            icon = null,
            description = if (forward) "Forward $seconds seconds" else "Back $seconds seconds",
            onClick = onClick,
            onFocus = onFocus,
            sizePx = PLAYER_CIRCLE,
            style = GlassStyle.Player,
            state = state,
        )
        Canvas(Modifier.size(PLAYER_CIRCLE.ap)) {
            val u = density / 2f
            val c = state.contentColor()
            val r = 16f * u
            val cx = size.width / 2
            val cy = size.height / 2 + 1f * u
            scale(if (forward) -1f else 1f, 1f, pivot = Offset(cx, cy)) {
                drawArc(
                    color = c,
                    startAngle = -90f,
                    sweepAngle = 290f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(2 * r, 2 * r),
                    style = Stroke(width = 3f * u, cap = StrokeCap.Round),
                )
                val head =
                    Path().apply {
                        moveTo(cx - 6.5f * u, cy - r)
                        lineTo(cx + 1.5f * u, cy - r - 5.5f * u)
                        lineTo(cx + 1.5f * u, cy - r + 5.5f * u)
                        close()
                    }
                drawPath(head, c)
            }
            val text = measurer.measure(label, style)
            drawText(
                text,
                color = c,
                topLeft = Offset(cx - text.size.width / 2f, cy - text.size.height / 2f + 0.5f * u),
            )
        }
    }
}

/** tvOS's player times: 0:19, 12:04, 1:02:33. */
fun clockTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
fun PlaybackButton(
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    onControllerInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
) {
    // Glassfin: a glass circle (the music player's buttons use this too).
    if (!enabled) return
    GlassCircleButton(
        icon = null,
        painter = painterResource(iconRes),
        description = "",
        onClick = onClick,
        onFocus = onControllerInteraction,
        sizePx = PLAYER_CIRCLE,
        style = GlassStyle.Player,
        modifier = modifier,
    )
}

@Composable
fun PlaybackFaButton(
    @StringRes iconRes: Int,
    onClick: () -> Unit,
    onControllerInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    textColor: Color = Color.Unspecified,
) {
    val selectedColor = MaterialTheme.colorScheme.border
    Button(
        enabled = enabled,
        onClick = onClick,
//        shape = ButtonDefaults.shape(CircleShape),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = AppColors.TransparentBlack25,
                focusedContainerColor = selectedColor,
            ),
        contentPadding = PaddingValues(4.dp),
        interactionSource = interactionSource,
        modifier =
            modifier
                .size(36.dp, 36.dp)
                .onFocusChanged { onControllerInteraction.invoke() },
    ) {
        Text(
            text = stringResource(iconRes),
            fontSize = 18.sp,
            fontFamily = FontAwesome,
            textAlign = TextAlign.Center,
            color =
                if (textColor.isSpecified) {
                    textColor
                } else if (LocalTheme.current == AppThemeColors.OLED_BLACK) {
                    LocalContentColor.current
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterVertically),
        )
    }
}

/**
 * Glassfin: a tvOS 26 glass menu over the playing video, just above the player's circle buttons.
 * Rows show a checkmark for [currentChoice] (when given) and a chevron where [chevron] says the
 * row opens another menu.
 *
 * @param gravity kept for callers; the menu always opens at the right, above the circles
 */
@Composable
fun <T> BottomDialog(
    choices: List<BottomDialogItem<T>>,
    onDismissRequest: () -> Unit,
    onSelectChoice: (Int, BottomDialogItem<T>) -> Unit,
    gravity: Int,
    currentChoice: BottomDialogItem<T>? = null,
    title: String? = null,
    chevron: (BottomDialogItem<T>) -> Boolean = { false },
) {
    val initialIndex =
        remember(choices, currentChoice) { choices.indexOfFirstOrNull { it == currentChoice } } ?: 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val focusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    LaunchedEffect(Unit) {
        focusRequesters.getOrNull(initialIndex)?.tryRequestFocus()
    }
    GlassMenuDialog(onDismissRequest = onDismissRequest, padding = PlayerMenuPadding) {
        GlassMenuPanel(
            title = title,
            widthPx = 560,
            origin = TransformOrigin(1f, 1f),
            listState = listState,
        ) {
            itemsIndexed(choices) { index, choice ->
                // Apple hides what can't be used rather than greying it out.
                if (choice.enabled) {
                    GlassMenuRow(
                        title = choice.headline,
                        subtitle = choice.supporting,
                        checked = if (currentChoice != null) choice == currentChoice else null,
                        chevron = chevron(choice),
                        onClick = {
                            onDismissRequest()
                            onSelectChoice(index, choice)
                        },
                        focusRequester = focusRequesters[index],
                    )
                }
            }
        }
    }
}

data class BottomDialogItem<T>(
    val data: T,
    val headline: String,
    val supporting: String?,
    val enabled: Boolean = true,
)

@PreviewTvSpec
@Composable
private fun ButtonPreview() {
    WholphinTheme {
        Row(Modifier.background(Color.Red)) {
            PlaybackButton(
                iconRes = R.drawable.baseline_play_arrow_24,
                onClick = {},
                onControllerInteraction = {},
            )
            PlaybackFaButton(
                iconRes = R.string.fa_volume_high,
                onClick = {},
                onControllerInteraction = {},
                textColor = Color.Green,
            )
        }
    }
}
