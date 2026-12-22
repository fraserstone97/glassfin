package com.github.damontecres.wholphin.ui.playback.overlay

import org.jellyfin.sdk.model.api.BaseItemKind
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.GlassButton
import com.github.damontecres.wholphin.ui.glass.GlassStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.focusGroup
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.media3.common.Player
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.ui.formatTime
import com.github.damontecres.wholphin.ui.glass.home.ratingLabel
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.playback.PlaybackDialogType
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.jellyfin.sdk.model.api.MediaSegmentDto
import java.time.LocalTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@Composable
fun PlaybackController(
    item: BaseItem?,
    nextState: OverlayViewState?,
    player: Player,
    controllerViewState: ControllerViewState,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekBarChange: (Long) -> Unit,
    currentSegment: MediaSegmentDto?,
    onChangeState: (OverlayViewState) -> Unit,
    modifier: Modifier = Modifier,
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    fadeIn: Boolean = true,
    hasChapters: Boolean = false,
    barModifier: Modifier = Modifier,
    exitAlpha: () -> Float = { 1f },
    scrubHooks: ScrubHooks = ScrubHooks.None,
    hasInfo: Boolean = false,
) {
    Column(modifier = modifier) {
        Controller(
            title = item?.title,
            subtitle = item?.let { playerSubtitle(it) },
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
            onSeekProgress = onSeekBarChange,
            seekBarInteractionSource = seekBarInteractionSource,
            currentSegment = currentSegment,
            fadeIn = fadeIn,
            barModifier = barModifier,
            onDownFromButtons = nextState?.let { { onChangeState(it) } },
            exitAlpha = exitAlpha,
            scrubHooks = scrubHooks,
            extraButtons = {
                if (hasInfo) {
                    GlassButton(
                        text = "Info",
                        onClick = { onChangeState(OverlayViewState.INFO) },
                        heightPx = 61,
                        style = GlassStyle.Player,
                        sidePaddingPx = 30,
                        onFocus = { controllerViewState.pulseControls() },
                    )
                }
                if (hasChapters) {
                    GlassButton(
                        text = stringResource(R.string.chapters),
                        onClick = { onChangeState(OverlayViewState.CHAPTERS) },
                        heightPx = 61,
                        style = GlassStyle.Player,
                        sidePaddingPx = 30,
                        onFocus = { controllerViewState.pulseControls() },
                    )
                }
                if (nextEnabled) {
                    GlassButton(
                        text = "Up Next",
                        onClick = { onChangeState(OverlayViewState.QUEUE) },
                        heightPx = 61,
                        style = GlassStyle.Player,
                        sidePaddingPx = 30,
                        onFocus = { controllerViewState.pulseControls() },
                    )
                }
            },
            modifier = Modifier,
        )
    }
}

/** tvOS's line above the title: "S1, E2 · Deuce" for an episode, the year and rating for a film. */
fun playerSubtitle(item: BaseItem): String? {
    val d = item.data
    return playerSubtitleLine(
        isEpisode = item.type == BaseItemKind.EPISODE,
        season = d.parentIndexNumber,
        episode = d.indexNumber,
        name = d.name,
        year = d.productionYear,
        rating = d.officialRating,
    )
}

/**
 * The line above the player's title. Ratings drop a country prefix as the product pages do
 * ("GB-15" reads "15", "PG-13" stays whole), and one that is left empty is left out.
 */
internal fun playerSubtitleLine(
    isEpisode: Boolean,
    season: Int?,
    episode: Int?,
    name: String?,
    year: Int?,
    rating: String?,
): String? =
    if (isEpisode) {
        val se = listOfNotNull(season?.let { "S$it" }, episode?.let { "E$it" }).joinToString(", ")
        listOf(se, name.orEmpty()).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
    } else {
        listOfNotNull(year?.toString(), rating?.let(::ratingLabel)?.takeIf { it.isNotBlank() })
            .joinToString(" \u00B7 ")
    }.ifBlank { null }

/** The player's 80 px side margins and its buttons' 54 px above the bottom edge. */
private const val PLAYER_SIDE = 80
private const val PLAYER_BOTTOM = 54

/**
 * Glassfin: tvOS 26's player controls. The subtitle line and a large bold title sit at the
 * bottom-left with the settings, subtitle and audio circles at the right of that line; under them
 * the scrub bar, its times, then the transport circles and text capsules. They all arrive
 * together, in [SHOW_MS] and with nothing sliding (22 December 2026: "quite snappy").
 *
 * @see PlaybackControls
 */
@Composable
fun Controller(
    title: String?,
    player: Player,
    controllerViewState: ControllerViewState,
    showPlay: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    seekEnabled: Boolean,
    seekBack: Duration,
    skipBackOnResume: Duration?,
    seekForward: Duration,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onSeekProgress: (Long) -> Unit,
    currentSegment: MediaSegmentDto?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    seekBarInteractionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    fadeIn: Boolean = true,
    extraButtons: @Composable RowScope.() -> Unit = {},
    barModifier: Modifier = Modifier,
    onDownFromButtons: (() -> Unit)? = null,
    /** Fades the controls out as they leave (multiplied into the fade as they arrive). */
    exitAlpha: () -> Float = { 1f },
    scrubHooks: ScrubHooks = ScrubHooks.None,
) {
    val seekBarFocused by seekBarInteractionSource.collectIsFocusedAsState()
    // While scrubbing, the title gives way to the preview picture.
    val titleAway by animateFloatAsState(if (seekBarFocused) 1f else 0f, tween(250), label = "titleAway")
    val arrival = remember { Animatable(if (fadeIn) 0f else 1f) }
    LaunchedEffect(Unit) {
        arrival.animateTo(1f, tween(SHOW_MS, easing = LinearEasing))
    }

    val context = LocalContext.current
    var endTimeStr by remember { mutableStateOf("...") }
    LaunchedEffect(player, context) {
        while (isActive) {
            val remaining =
                (player.duration - player.currentPosition)
                    .div(player.playbackParameters.speed)
                    .toLong()
                    .milliseconds
            val endTime = LocalTime.now().plusSeconds(remaining.inWholeSeconds)
            endTimeStr = formatTime(context, endTime)
            delay(1.seconds)
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // Glassfin: room above the top row for a focused circle's grown plate
                .padding(start = PLAYER_SIDE.ap, end = PLAYER_SIDE.ap, top = 16.ap, bottom = PLAYER_BOTTOM.ap),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 30.ap)
                    .graphicsLayer {
                        // Each draw fades on its own: a faded layer is otherwise drawn within the
                        // row's bounds, cutting the bottom off a circle that grows as it's focused
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = arrival.value * (1f - titleAway) * exitAlpha()
                        translationY = -titleAway * 20.ap.toPx()
                    },
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.ap),
                modifier = Modifier.weight(1f).padding(end = 40.ap),
            ) {
                subtitle?.let {
                    BasicText(
                        text = it,
                        style = GlassType.Callout.semibold,
                        color = { Color.White.copy(alpha = 0.9f) },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                title?.let {
                    BasicText(
                        text = it,
                        style = GlassType.Title2.bold,
                        color = { Color.White },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.ap),
                modifier = Modifier.focusGroup(),
            ) {
                RightPlaybackButtons(
                    onControllerInteraction = { controllerViewState.pulseControls() },
                    onClickPlaybackDialogType = onClickPlaybackDialogType,
                )
                LeftPlaybackButtons(
                    onControllerInteraction = { controllerViewState.pulseControls() },
                    onClickPlaybackDialogType = onClickPlaybackDialogType,
                )
            }
        }
        PlaybackControls(
            modifier = Modifier.fillMaxWidth(),
            player = player,
            onPlaybackActionClick = onPlaybackActionClick,
            controllerViewState = controllerViewState,
            onSeekProgress = {
                onSeekProgress(it)
            },
            showPlay = showPlay,
            previousEnabled = previousEnabled,
            nextEnabled = nextEnabled,
            seekEnabled = seekEnabled,
            seekBarInteractionSource = seekBarInteractionSource,
            seekBarIntervals = 16,
            seekBack = seekBack,
            seekForward = seekForward,
            skipBackOnResume = skipBackOnResume,
            currentSegment = currentSegment,
            onClickPlaybackDialogType = onClickPlaybackDialogType,
            endsAt = stringResource(R.string.ends_at, endTimeStr),
            extraButtons = extraButtons,
            fade = { arrival.value * exitAlpha() },
            barModifier = barModifier,
            onDownFromButtons = onDownFromButtons,
            scrubHooks = scrubHooks,
        )
    }
}

/** How long the controls, their dimming and the clock take to appear. */
internal const val SHOW_MS = 150
