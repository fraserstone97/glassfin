package com.github.damontecres.wholphin.ui.playback

import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.GlassMenuSeparator
import com.github.damontecres.wholphin.ui.glass.GlassMenuRow
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.PaddingValues
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.formatMaxBitrate
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialog
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialogItem
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlin.time.Duration

enum class PlaybackDialogType {
    DEBUG,
    CAPTIONS,
    SETTINGS,
    AUDIO,
    PLAYBACK_SPEED,
    VIDEO_SCALE,
    SUBTITLE_DELAY,
    BITRATE,
}

data class PlaybackSettings(
    val showDebugInfo: Boolean,
    val audioIndex: Int?,
    val audioStreams: List<SimpleMediaStream>,
    val subtitleIndex: Int?,
    val subtitleStreams: List<SimpleMediaStream>,
    val playbackSpeed: Float,
    val contentScale: ContentScale,
    val subtitleDelay: Duration,
    val hasSubtitleDownloadPermission: Boolean,
    val playbackSpeedEnabled: Boolean,
    val maxBitrate: Long,
    /** Glassfin: whether "Enhance Dialogue" is on, or null when it doesn't apply to this sound. */
    val enhanceDialogue: Boolean? = null,
)

/**
 * Centralized UI component for displaying dialogs during playback
 *
 * Typically, the user will click something generating a [com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction] which translates into the
 * [PlaybackDialogType] determining which dialog is shown by this component.
 *
 * @see com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
 */
@Composable
fun PlaybackDialog(
    enableSubtitleDelay: Boolean,
    enableVideoScale: Boolean,
    type: PlaybackDialogType,
    settings: PlaybackSettings,
    onDismissRequest: () -> Unit,
    onControllerInteraction: () -> Unit,
    onClickPlaybackDialogType: (PlaybackDialogType) -> Unit,
    onPlaybackActionClick: (PlaybackAction) -> Unit,
    onChangeSubtitleDelay: (Duration) -> Unit,
) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // TODO, shouldn't this work out of the box?
    val leftGravity = remember(isLtr) { if (isLtr) Gravity.START else Gravity.END }
    val rightGravity = remember(isLtr) { if (isLtr) Gravity.END else Gravity.START }
    when (type) {
        PlaybackDialogType.DEBUG -> {
            throw IllegalStateException("Should not open a dialog with " + PlaybackDialogType.DEBUG)
        }

        PlaybackDialogType.CAPTIONS -> {
            SubtitleChoiceBottomDialog(
                choices = settings.subtitleStreams,
                currentChoice = settings.subtitleIndex,
                hasDownloadPermission = settings.hasSubtitleDownloadPermission,
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { subtitleIndex ->
                    onDismissRequest.invoke()
                    if (subtitleIndex >= 0) {
                        onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(subtitleIndex))
                    } else if (subtitleIndex == TrackIndex.DISABLED) {
                        onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(TrackIndex.DISABLED))
                    } else if (subtitleIndex == TrackIndex.ONLY_FORCED) {
                        onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(TrackIndex.ONLY_FORCED))
                    }
                },
                onSelectSearch = {
                    onDismissRequest.invoke()
                    onPlaybackActionClick.invoke(PlaybackAction.SearchCaptions)
                },
                gravity = rightGravity,
            )
        }

        PlaybackDialogType.SETTINGS -> {
            val options =
                buildList {
                    add(
                        BottomDialogItem(
                            data = PlaybackDialogType.PLAYBACK_SPEED,
                            headline = stringResource(R.string.playback_speed),
                            supporting = speedLabel(settings.playbackSpeed.toString()),
                            enabled = settings.playbackSpeedEnabled,
                        ),
                    )
                    if (enableVideoScale) {
                        add(
                            BottomDialogItem(
                                data = PlaybackDialogType.VIDEO_SCALE,
                                headline = stringResource(R.string.video_scale),
                                supporting =
                                    playbackScaleOptions[settings.contentScale]
                                        ?.let { stringResource(it) },
                            ),
                        )
                    }
                    if (enableSubtitleDelay) {
                        add(
                            BottomDialogItem(
                                data = PlaybackDialogType.SUBTITLE_DELAY,
                                headline = stringResource(R.string.subtitle_delay),
                                supporting = settings.subtitleDelay.toString(),
                            ),
                        )
                    }
                    add(
                        BottomDialogItem(
                            data = PlaybackDialogType.BITRATE,
                            headline = stringResource(R.string.max_bitrate),
                            supporting = remember(settings.maxBitrate) { formatMaxBitrate(settings.maxBitrate) },
                        ),
                    )
                    add(
                        BottomDialogItem(
                            data = PlaybackDialogType.DEBUG,
                            headline = stringResource(if (settings.showDebugInfo) R.string.hide_debug_info else R.string.show_debug_info),
                            supporting = null,
                        ),
                    )
                }
            BottomDialog(
                choices = options,
                currentChoice = null,
                chevron = { it.data != PlaybackDialogType.DEBUG },
                onDismissRequest = onDismissRequest,
                onSelectChoice = { _, choice ->
                    if (choice.data == PlaybackDialogType.DEBUG) {
                        onPlaybackActionClick.invoke(PlaybackAction.ShowDebug)
                    } else {
                        onClickPlaybackDialogType(choice.data)
                    }
                },
                gravity = leftGravity,
            )
        }

        PlaybackDialogType.AUDIO -> {
            StreamChoiceBottomDialog(
                choices = settings.audioStreams,
                currentChoice = settings.audioIndex,
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, choice ->
                    onPlaybackActionClick.invoke(PlaybackAction.ToggleAudio(choice.index))
                },
                gravity = rightGravity,
                enhanceDialogue = settings.enhanceDialogue,
                onEnhanceDialogue = { onPlaybackActionClick.invoke(PlaybackAction.EnhanceDialogue(it)) },
            )
        }

        PlaybackDialogType.PLAYBACK_SPEED -> {
            val choices =
                playbackSpeedOptions.map {
                    BottomDialogItem(
                        data = it.toFloat(),
                        headline = speedLabel(it),
                        supporting = null,
                    )
                }
            BottomDialog(
                title = stringResource(R.string.playback_speed),
                choices = choices,
                currentChoice = choices.firstOrNull { it.data == settings.playbackSpeed },
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, value ->
                    onPlaybackActionClick.invoke(PlaybackAction.PlaybackSpeed(value.data))
                },
                gravity = leftGravity,
            )
        }

        PlaybackDialogType.VIDEO_SCALE -> {
            val choices =
                playbackScaleOptions.map { (scale, name) ->
                    BottomDialogItem(
                        data = scale,
                        headline = stringResource(name),
                        supporting = null,
                    )
                }
            BottomDialog(
                title = stringResource(R.string.video_scale),
                choices = choices,
                currentChoice = choices.firstOrNull { it.data == settings.contentScale },
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, choice ->
                    onPlaybackActionClick.invoke(PlaybackAction.Scale(choice.data))
                },
                gravity = leftGravity,
            )
        }

        PlaybackDialogType.SUBTITLE_DELAY -> {
            Dialog(
                onDismissRequest = onDismissRequest,
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                val dialogWindowProvider = LocalView.current.parent as? DialogWindowProvider
                dialogWindowProvider?.window?.setDimAmount(0f)

                Box(
                    modifier =
                        Modifier
                            .wrapContentSize()
                            .background(
                                AppColors.TransparentBlack50,
                                shape = RoundedCornerShape(16.dp),
                            ),
                ) {
                    SubtitleDelay(
                        delay = settings.subtitleDelay,
                        onChangeDelay = onChangeSubtitleDelay,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
        }

        PlaybackDialogType.BITRATE -> {
            val choices =
                AppPreference.bitrateValues.map { bitrate ->
                    BottomDialogItem(
                        data = bitrate,
                        headline = formatMaxBitrate(bitrate),
                        supporting = null,
                    )
                }
            BottomDialog(
                title = stringResource(R.string.max_bitrate),
                choices = choices,
                currentChoice = choices.firstOrNull { it.data == settings.maxBitrate },
                onDismissRequest = {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                },
                onSelectChoice = { _, choice ->
                    onPlaybackActionClick.invoke(PlaybackAction.ChangeBitrate(choice.data))
                },
                gravity = leftGravity,
            )
        }
    }
}

/** Glassfin: the player's menus open just above the circle buttons at the right. */
val PlayerMenuPadding = PaddingValues(end = 80.ap, bottom = 328.ap)
private val PlayerMenuOrigin = TransformOrigin(1f, 1f)
private const val PLAYER_MENU_W = 560

@Composable
fun SubtitleChoiceBottomDialog(
    choices: List<SimpleMediaStream>,
    onDismissRequest: () -> Unit,
    onSelectChoice: (Int) -> Unit,
    onSelectSearch: () -> Unit,
    gravity: Int,
    hasDownloadPermission: Boolean,
    currentChoice: Int? = null,
) {
    // Glassfin: tvOS 26's Subtitles menu: Off, Forced Only, a hairline, the tracks, then search.
    val initialChoice =
        remember(choices) {
            choices.indexOfFirstOrNull { it.index == currentChoice }
        }
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = initialChoice?.plus(3) ?: 0,
        )
    val offFocusRequester = remember { FocusRequester() }
    val forcedFocusRequester = remember { FocusRequester() }
    val choiceFocusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    LaunchedEffect(Unit) {
        val focusRequester =
            when {
                currentChoice == TrackIndex.ONLY_FORCED -> forcedFocusRequester
                initialChoice != null -> choiceFocusRequesters.getOrNull(initialChoice) ?: offFocusRequester
                else -> offFocusRequester
            }
        focusRequester.tryRequestFocus()
    }
    GlassMenuDialog(onDismissRequest = onDismissRequest, padding = PlayerMenuPadding) {
        GlassMenuPanel(
            title = "Subtitles",
            widthPx = PLAYER_MENU_W,
            origin = PlayerMenuOrigin,
            listState = listState,
        ) {
            item {
                GlassMenuRow(
                    title = "Off",
                    checked = currentChoice == TrackIndex.DISABLED,
                    onClick = { onSelectChoice(TrackIndex.DISABLED) },
                    focusRequester = offFocusRequester,
                )
            }
            item {
                GlassMenuRow(
                    title = stringResource(R.string.only_forced_subtitles),
                    checked = currentChoice == TrackIndex.ONLY_FORCED,
                    onClick = { onSelectChoice(TrackIndex.ONLY_FORCED) },
                    focusRequester = forcedFocusRequester,
                )
            }
            if (choices.isNotEmpty()) item { GlassMenuSeparator() }
            itemsIndexed(choices) { index, choice ->
                GlassMenuRow(
                    title = choice.streamTitle ?: choice.displayTitle,
                    subtitle = if (choice.streamTitle != null) choice.displayTitle else null,
                    checked = choice.index == currentChoice,
                    onClick = { onSelectChoice(choice.index) },
                    focusRequester = choiceFocusRequesters[index],
                )
            }
            // Apple hides what can't be used rather than greying it out.
            if (hasDownloadPermission) {
                item { GlassMenuSeparator() }
                item {
                    GlassMenuRow(
                        title = stringResource(R.string.search_and_download),
                        checked = false,
                        onClick = onSelectSearch,
                    )
                }
            }
        }
    }
}

@Composable
fun StreamChoiceBottomDialog(
    choices: List<SimpleMediaStream>,
    onDismissRequest: () -> Unit,
    onSelectChoice: (Int, SimpleMediaStream) -> Unit,
    gravity: Int,
    currentChoice: Int? = null,
    enhanceDialogue: Boolean? = null,
    onEnhanceDialogue: (Boolean) -> Unit = {},
) {
    // Glassfin: tvOS 26's Audio menu: the tracks, then (for surround sound) Enhance Dialogue,
    // which ticks on and off in place.
    val focusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    val initialChoice = remember(choices) { choices.indexOfFirstOrNull { it.index == currentChoice } }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialChoice ?: 0)
    LaunchedEffect(Unit) {
        (initialChoice?.let { focusRequesters.getOrNull(it) } ?: focusRequesters.firstOrNull())?.tryRequestFocus()
    }
    GlassMenuDialog(onDismissRequest = onDismissRequest, padding = PlayerMenuPadding) {
        GlassMenuPanel(
            title = "Audio",
            widthPx = PLAYER_MENU_W,
            origin = PlayerMenuOrigin,
            listState = listState,
        ) {
            itemsIndexed(choices) { index, choice ->
                GlassMenuRow(
                    title = choice.streamTitle ?: choice.displayTitle,
                    subtitle = if (choice.streamTitle != null) choice.displayTitle else null,
                    checked = choice.index == currentChoice,
                    onClick = {
                        onDismissRequest()
                        onSelectChoice(index, choice)
                    },
                    focusRequester = focusRequesters[index],
                )
            }
            if (enhanceDialogue != null) {
                item(key = "enhance_dialogue_separator") { GlassMenuSeparator() }
                item(key = "enhance_dialogue") {
                    GlassMenuRow(
                        title = stringResource(R.string.enhance_dialogue),
                        checked = enhanceDialogue,
                        onClick = { onEnhanceDialogue(!enhanceDialogue) },
                    )
                }
            }
        }
    }
}

/** "1.0" → "1×", ".5" → "0.5×", as tvOS labels speeds. */
fun speedLabel(value: String): String {
    val v = value.toFloatOrNull() ?: return value
    val text = if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString().trimEnd('0')
    return "$text\u00D7"
}
