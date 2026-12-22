package com.github.damontecres.wholphin.ui.playback

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.preferences.AppPreference
import com.github.damontecres.wholphin.ui.AppColors
import com.github.damontecres.wholphin.ui.formatMaxBitrate
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuRow
import com.github.damontecres.wholphin.ui.glass.GlassMenuSeparator
import com.github.damontecres.wholphin.ui.glass.LocalGlassDialogMotion
import com.github.damontecres.wholphin.ui.glass.ShowsGlassDialogClose
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.indexOfFirstOrNull
import com.github.damontecres.wholphin.ui.playback.overlay.BottomDialogItem
import com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction
import com.github.damontecres.wholphin.ui.tryRequestFocus
import com.github.damontecres.wholphin.ui.preferences.subtitle.SubtitleLook
import com.github.damontecres.wholphin.util.audio.AudioSync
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

    /** Glassfin: the show's Audio Sync, from the Audio menu. */
    AUDIO_SYNC,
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
    /** Glassfin: the subtitles' colour, yellow or white (or a style of the viewer's own). */
    val subtitleLook: SubtitleLook = SubtitleLook.YELLOW,
    /** Glassfin: Audio Sync for what's playing, in ms (0 is off). */
    val audioSyncMs: Int = 0,
    /** Glassfin: whether it's kept for an episode, rather than a film. */
    val audioSyncForEpisode: Boolean = false,
)

/**
 * Centralized UI component for displaying dialogs during playback
 *
 * Typically, the user will click something generating a [com.github.damontecres.wholphin.ui.playback.overlay.PlaybackAction] which translates into the
 * [PlaybackDialogType] determining which dialog is shown by this component.
 *
 * Glassfin: one window for the whole menu session, kept while [type] stays set. Moving between
 * menus (Settings to Playback Speed, Audio to Audio Sync, and Back again) crossfades inside it, so
 * there's never a frame without a menu; closing shrinks the menu back toward its button first.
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
    check(type != PlaybackDialogType.DEBUG) { "Should not open a dialog with " + PlaybackDialogType.DEBUG }

    // What Back does in each menu: most keep the controls up while the menu goes.
    fun backFrom(menu: PlaybackDialogType): () -> Unit =
        when (menu) {
            PlaybackDialogType.SETTINGS, PlaybackDialogType.SUBTITLE_DELAY -> onDismissRequest
            else -> {
                {
                    onControllerInteraction.invoke()
                    onDismissRequest.invoke()
                }
            }
        }

    GlassMenuDialog(
        onDismissRequest = backFrom(type),
        alignment = Alignment.BottomEnd,
        // A submenu's Back shows its menu again in this window rather than closing it.
        closeOnBack = !type.backToMenu,
    ) {
        val motion = LocalGlassDialogMotion.current

        // A choice that ends the session: the menu shrinks away, then [then] dismisses it; the
        // choice's own action runs straight after this, without waiting.
        fun closeThen(then: () -> Unit) {
            if (motion != null) motion.close(then = then) else then()
        }

        AnimatedContent(
            targetState = type.takeIf { it != PlaybackDialogType.SUBTITLE_DELAY },
            transitionSpec = { fadeIn(tween(MENU_SWAP_IN_MS)) togetherWith fadeOut(tween(MENU_SWAP_OUT_MS)) using null },
            contentAlignment = Alignment.BottomEnd,
            label = "playerMenu",
            modifier = Modifier.align(Alignment.BottomEnd).padding(PlayerMenuPadding),
        ) { menu ->
            when (menu) {
                null, PlaybackDialogType.DEBUG, PlaybackDialogType.SUBTITLE_DELAY -> {}

                PlaybackDialogType.CAPTIONS -> {
                    SubtitlesPanel(
                        choices = settings.subtitleStreams,
                        currentChoice = settings.subtitleIndex,
                        hasDownloadPermission = settings.hasSubtitleDownloadPermission,
                        look = settings.subtitleLook,
                        onLook = { onPlaybackActionClick.invoke(PlaybackAction.SetSubtitleLook(it)) },
                        onSelectChoice = { subtitleIndex ->
                            closeThen(onDismissRequest)
                            if (subtitleIndex >= 0) {
                                onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(subtitleIndex))
                            } else if (subtitleIndex == TrackIndex.DISABLED) {
                                onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(TrackIndex.DISABLED))
                            } else if (subtitleIndex == TrackIndex.ONLY_FORCED) {
                                onPlaybackActionClick.invoke(PlaybackAction.ToggleCaptions(TrackIndex.ONLY_FORCED))
                            }
                        },
                        onSelectSearch = {
                            closeThen(onDismissRequest)
                            onPlaybackActionClick.invoke(PlaybackAction.SearchCaptions)
                        },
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
                                        supporting = subtitleDelayLabel(settings.subtitleDelay),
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
                    ChoicePanel(
                        choices = options,
                        chevron = { it.data != PlaybackDialogType.DEBUG },
                        onSelect = { choice ->
                            if (choice.data == PlaybackDialogType.DEBUG) {
                                closeThen(onDismissRequest)
                                onPlaybackActionClick.invoke(PlaybackAction.ShowDebug)
                            } else {
                                // Opens the submenu in this window.
                                onDismissRequest.invoke()
                                onClickPlaybackDialogType(choice.data)
                            }
                        },
                    )
                }

                PlaybackDialogType.AUDIO -> {
                    AudioPanel(
                        choices = settings.audioStreams,
                        currentChoice = settings.audioIndex,
                        onSelectChoice = { choice ->
                            closeThen(backFrom(PlaybackDialogType.AUDIO))
                            onPlaybackActionClick.invoke(PlaybackAction.ToggleAudio(choice.index))
                        },
                        enhanceDialogue = settings.enhanceDialogue,
                        onEnhanceDialogue = { onPlaybackActionClick.invoke(PlaybackAction.EnhanceDialogue(it)) },
                        audioSyncMs = settings.audioSyncMs,
                        onAudioSync = { onClickPlaybackDialogType(PlaybackDialogType.AUDIO_SYNC) },
                    )
                }

                PlaybackDialogType.AUDIO_SYNC -> {
                    AudioSyncPanel(
                        currentMs = settings.audioSyncMs,
                        forEpisode = settings.audioSyncForEpisode,
                        onSelect = { onPlaybackActionClick.invoke(PlaybackAction.SetAudioSync(it)) },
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
                    ChoicePanel(
                        title = stringResource(R.string.playback_speed),
                        choices = choices,
                        currentChoice = choices.firstOrNull { it.data == settings.playbackSpeed },
                        onSelect = { choice ->
                            // Back to Settings, in this window.
                            backFrom(PlaybackDialogType.PLAYBACK_SPEED).invoke()
                            onPlaybackActionClick.invoke(PlaybackAction.PlaybackSpeed(choice.data))
                        },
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
                    ChoicePanel(
                        title = stringResource(R.string.video_scale),
                        choices = choices,
                        currentChoice = choices.firstOrNull { it.data == settings.contentScale },
                        onSelect = { choice ->
                            backFrom(PlaybackDialogType.VIDEO_SCALE).invoke()
                            onPlaybackActionClick.invoke(PlaybackAction.Scale(choice.data))
                        },
                    )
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
                    ChoicePanel(
                        title = stringResource(R.string.max_bitrate),
                        choices = choices,
                        currentChoice = choices.firstOrNull { it.data == settings.maxBitrate },
                        onSelect = { choice ->
                            closeThen(backFrom(PlaybackDialogType.BITRATE))
                            onPlaybackActionClick.invoke(PlaybackAction.ChangeBitrate(choice.data))
                        },
                    )
                }
            }
        }

        // The subtitle delay control sits in the middle of the picture, with the controls away.
        AnimatedVisibility(
            visible = type == PlaybackDialogType.SUBTITLE_DELAY,
            enter = fadeIn(tween(MENU_SWAP_IN_MS)),
            exit = fadeOut(tween(MENU_SWAP_OUT_MS)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            ShowsGlassDialogClose(motion)
            Box(
                modifier =
                    Modifier
                        .graphicsLayer { alpha = motion?.closeAlpha ?: 1f }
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
}

/**
 * Glassfin: the menus whose Back shows the menu they were opened from (as PlaybackPage's dismiss
 * does), so Back swaps the menu in place rather than closing the window.
 */
private val PlaybackDialogType.backToMenu: Boolean
    get() =
        this == PlaybackDialogType.PLAYBACK_SPEED ||
            this == PlaybackDialogType.VIDEO_SCALE ||
            this == PlaybackDialogType.AUDIO_SYNC

/** Glassfin: moving between player menus: the new one fades in as the old one fades out. */
private const val MENU_SWAP_IN_MS = 150
private const val MENU_SWAP_OUT_MS = 100

/** Glassfin: the player's menus open just above the circle buttons at the right. */
val PlayerMenuPadding = PaddingValues(end = 80.ap, bottom = 328.ap)
private val PlayerMenuOrigin = TransformOrigin(1f, 1f)
private const val PLAYER_MENU_W = 560

/**
 * Glassfin: a list of choices in the player's menu panel. Rows show a checkmark for
 * [currentChoice] (when given) and a chevron where [chevron] says the row opens another menu;
 * choices that can't be used are left out, as Apple does.
 */
@Composable
private fun <T> ChoicePanel(
    choices: List<BottomDialogItem<T>>,
    onSelect: (BottomDialogItem<T>) -> Unit,
    title: String? = null,
    currentChoice: BottomDialogItem<T>? = null,
    chevron: (BottomDialogItem<T>) -> Boolean = { false },
) {
    val initialIndex =
        remember(choices, currentChoice) { choices.indexOfFirstOrNull { it == currentChoice } } ?: 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val focusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    LaunchedEffect(Unit) {
        focusRequesters.getOrNull(initialIndex)?.tryRequestFocus()
    }
    GlassMenuPanel(
        title = title,
        widthPx = PLAYER_MENU_W,
        origin = PlayerMenuOrigin,
        listState = listState,
    ) {
        itemsIndexed(choices) { index, choice ->
            if (choice.enabled) {
                GlassMenuRow(
                    title = choice.headline,
                    subtitle = choice.supporting,
                    checked = if (currentChoice != null) choice == currentChoice else null,
                    chevron = chevron(choice),
                    onClick = { onSelect(choice) },
                    focusRequester = focusRequesters[index],
                )
            }
        }
    }
}

/** Glassfin: tvOS 26's Subtitles menu: Off, Forced Only, a hairline, the tracks, then search. */
@Composable
private fun SubtitlesPanel(
    choices: List<SimpleMediaStream>,
    onSelectChoice: (Int) -> Unit,
    onSelectSearch: () -> Unit,
    hasDownloadPermission: Boolean,
    look: SubtitleLook,
    onLook: (SubtitleLook) -> Unit,
    currentChoice: Int? = null,
) {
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
        // Each press swaps yellow and white in place, so it can be judged against the picture
        item(key = "colour_separator") { GlassMenuSeparator() }
        item(key = "colour") {
            GlassMenuRow(
                title = stringResource(R.string.subtitle_look),
                subtitle = stringArrayResource(R.array.subtitle_looks)[look.ordinal],
                checked = false,
                onClick = { onLook(look.next) },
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

/**
 * Glassfin: tvOS 26's Audio menu: the tracks, then (for surround sound) Enhance Dialogue, which
 * ticks on and off in place, then Audio Sync.
 */
@Composable
private fun AudioPanel(
    choices: List<SimpleMediaStream>,
    onSelectChoice: (SimpleMediaStream) -> Unit,
    currentChoice: Int? = null,
    enhanceDialogue: Boolean? = null,
    onEnhanceDialogue: (Boolean) -> Unit = {},
    audioSyncMs: Int? = null,
    onAudioSync: () -> Unit = {},
) {
    val focusRequesters = remember(choices.size) { List(choices.size) { FocusRequester() } }
    val initialChoice = remember(choices) { choices.indexOfFirstOrNull { it.index == currentChoice } }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialChoice ?: 0)
    LaunchedEffect(Unit) {
        (initialChoice?.let { focusRequesters.getOrNull(it) } ?: focusRequesters.firstOrNull())?.tryRequestFocus()
    }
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
                onClick = { onSelectChoice(choice) },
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
        if (audioSyncMs != null) {
            item(key = "audio_sync_separator") { GlassMenuSeparator() }
            item(key = "audio_sync") {
                GlassMenuRow(
                    title = "Audio Sync",
                    subtitle = AudioSync.label(audioSyncMs),
                    checked = false,
                    chevron = true,
                    onClick = onAudioSync,
                )
            }
        }
    }
}

/**
 * Glassfin: Audio Sync for an episode or film whose sound is out of step in the file itself. A choice applies
 * at once with the menu still open, so it can be judged against the picture; Back returns to Audio.
 */
@Composable
private fun AudioSyncPanel(
    currentMs: Int,
    forEpisode: Boolean,
    onSelect: (Int) -> Unit,
) {
    val choices = AudioSync.choicesMs
    val focusRequesters = remember { List(choices.size) { FocusRequester() } }
    val initial = remember { choices.indexOf(currentMs).takeIf { it >= 0 } ?: choices.indexOf(0) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (initial - 2).coerceAtLeast(0))
    LaunchedEffect(Unit) { focusRequesters[initial].tryRequestFocus() }
    GlassMenuPanel(
        title = if (forEpisode) "Audio Sync for this episode" else "Audio Sync for this film",
        widthPx = PLAYER_MENU_W,
        origin = PlayerMenuOrigin,
        listState = listState,
    ) {
        itemsIndexed(choices) { index, ms ->
            GlassMenuRow(
                title = AudioSync.label(ms),
                checked = ms == currentMs,
                onClick = { onSelect(ms) },
                focusRequester = focusRequesters[index],
            )
        }
    }
}

/** "1.0" → "1×", ".5" → "0.5×", as tvOS labels speeds. */
fun speedLabel(value: String): String {
    val v = value.toFloatOrNull() ?: return value
    val text = if (v == v.toInt().toFloat()) v.toInt().toString() else v.toString().trimEnd('0')
    return "$text\u00D7"
}

/** Glassfin: a subtitle delay in milliseconds, as Audio Sync shows its own: "0 ms", "+250 ms", "−500 ms". */
fun subtitleDelayLabel(delay: Duration): String {
    val ms = delay.inWholeMilliseconds
    return when {
        ms > 0 -> "+$ms ms"
        ms < 0 -> "\u2212${-ms} ms"
        else -> "0 ms"
    }
}
