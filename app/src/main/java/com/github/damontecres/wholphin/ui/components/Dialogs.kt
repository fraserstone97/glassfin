package com.github.damontecres.wholphin.ui.components

import com.github.damontecres.wholphin.ui.tryRequestFocus
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.fillMaxSize
import com.github.damontecres.wholphin.ui.glass.PressAnchor
import com.github.damontecres.wholphin.ui.glass.ap
import kotlin.math.max
import kotlin.math.roundToInt
import com.github.damontecres.wholphin.ui.glass.glassPanel
import com.github.damontecres.wholphin.ui.glass.ProvideGlassFrost
import com.github.damontecres.wholphin.ui.glass.GlassAlertButton
import com.github.damontecres.wholphin.ui.glass.GlassAlertContent
import com.github.damontecres.wholphin.ui.glass.GlassAlert
import com.github.damontecres.wholphin.ui.glass.GlassMenuSlotRow
import com.github.damontecres.wholphin.ui.glass.GlassMenuSeparator
import com.github.damontecres.wholphin.ui.glass.GlassMenuPanel
import com.github.damontecres.wholphin.ui.glass.GlassMenuDialog
import com.github.damontecres.wholphin.ui.glass.LocalGlassDialogMotion
import com.github.damontecres.wholphin.ui.glass.rememberGlassDialogWindow
import android.content.res.Resources
import android.view.KeyEvent
import androidx.annotation.StringRes
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.TrackIndex
import com.github.damontecres.wholphin.services.StreamChoiceResult
import com.github.damontecres.wholphin.ui.FontAwesome
import com.github.damontecres.wholphin.ui.formatBitrate
import com.github.damontecres.wholphin.ui.isNotNullOrBlank
import com.github.damontecres.wholphin.ui.playback.SimpleMediaStream
import com.github.damontecres.wholphin.ui.roundMinutes
import com.github.damontecres.wholphin.util.ExceptionHandler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jellyfin.sdk.model.api.MediaSourceInfo
import org.jellyfin.sdk.model.api.MediaStream
import org.jellyfin.sdk.model.api.MediaStreamType
import org.jellyfin.sdk.model.extensions.ticks
import org.jellyfin.sdk.model.serializer.toUUIDOrNull
import java.util.UUID

/**
 * Parameters for rendering a [DialogPopup]
 */
data class DialogParams(
    val fromLongClick: Boolean,
    val title: String,
    val items: List<DialogItemEntry>,
)

sealed interface DialogItemEntry

data object DialogItemDivider : DialogItemEntry

/**
 * An item within a [DialogPopup]
 */
data class DialogItem(
    val headlineContent: @Composable () -> Unit,
    val onClick: () -> Unit,
    val overlineContent: @Composable (() -> Unit)? = null,
    val supportingContent: @Composable (() -> Unit)? = null,
    val leadingContent: @Composable (BoxScope.() -> Unit)? = null,
    val trailingContent: @Composable (() -> Unit)? = null,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val dismissOnClick: Boolean = false,
) : DialogItemEntry {
    constructor(
        @StringRes text: Int,
        @StringRes iconStringRes: Int,
        iconColor: Color = Color.Unspecified,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = stringResource(text),
            )
        },
        leadingContent = {
            Text(
                text = stringResource(id = iconStringRes),
                fontFamily = FontAwesome,
                color = iconColor,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        @StringRes iconStringRes: Int,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        leadingContent = {
            Text(
                text = stringResource(id = iconStringRes),
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontFamily = FontAwesome,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        icon: ImageVector,
        iconColor: Color? = null,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = iconColor ?: LocalContentColor.current,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    constructor(
        text: String,
        dismissOnClick: Boolean = false,
        onClick: () -> Unit,
    ) : this(
        headlineContent = {
            Text(
                text = text,
//                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        onClick = onClick,
        dismissOnClick = dismissOnClick,
    )

    companion object {
        fun divider(): DialogItemEntry = DialogItemDivider
    }
}

/**
 * Show a dialog with a list of entries.
 *
 * Glassfin: tvOS's context menu (454 wide, radius 54, 66 px pill rows). It grows out of the
 * control that opened it ([AnchoredMenu]), or from the centre when nothing was pressed.
 *
 * @param waitToLoad items start as disabled for about ~1s, which is useful if the dialog spawned from a long press
 */
@Composable
fun DialogPopup(
    showDialog: Boolean,
    title: String,
    dialogItems: List<DialogItemEntry>,
    onDismissRequest: () -> Unit,
    dismissOnClick: Boolean = true,
    waitToLoad: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
) {
    var waiting by remember { mutableStateOf(waitToLoad) }
    if (showDialog) {
        if (waitToLoad) {
            LaunchedEffect(Unit) {
                // This is a hack because a long click will propagate here and click the first list item
                // So this disables the list items assuming the user will stop pressing when the dialog appears
                // This is also bypassed in the code below if the user releases the enter/d-pad center button
                waiting = true
                delay(1000)
                waiting = false
            }
        } else {
            waiting = false
        }
        val anchor = remember { PressAnchor.take() }
        GlassMenuDialog(
            onDismissRequest = onDismissRequest,
            alignment = Alignment.Center,
            dim = 0.3f,
        ) {
            AnchoredMenu(anchor) { originOf ->
            DialogPopupContent(
                title = title,
                dialogItems = dialogItems,
                waiting = waiting,
                onDismissRequest = onDismissRequest,
                dismissOnClick = dismissOnClick,
                originOf = originOf,
                modifier =
                    Modifier
                        .onKeyEvent { event ->
                            val code = event.nativeKeyEvent.keyCode
                            if (event.nativeKeyEvent.action == KeyEvent.ACTION_UP &&
                                code in
                                setOf(
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                                )
                            ) {
                                waiting = false
                            }
                            false
                        },
            )
            }
        }
    }
}

/**
 * Glassfin: places a context menu as tvOS 26 does, beside the control that opened it. A small
 * control (a button) gets the menu above it when it sits in the lower half of the screen and
 * below it otherwise, lined up with its left edge; a large one (a poster held for its menu) gets
 * it at its side, top edges level, so the poster stays in view. Kept 60 px inside the screen.
 * The menu grows out of the edge nearest the control. With no [anchor] it sits in the centre.
 */
@Composable
private fun AnchoredMenu(
    anchor: Rect?,
    content: @Composable (originOf: () -> TransformOrigin) -> Unit,
) {
    if (anchor == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content { TransformOrigin.Center } }
        return
    }
    val origin = remember { arrayOf(TransformOrigin.Center) }
    Layout(content = { content { origin[0] } }, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val menu = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val margin = 60.ap.roundToPx()
        val gap = 24.ap.roundToPx()
        val right = anchor.right + gap + menu.width <= w - margin
        val left = anchor.left - gap - menu.width >= margin
        val x: Int
        val y: Int
        if (anchor.height > 140.ap.toPx() && (right || left)) {
            x = if (right) (anchor.right + gap).roundToInt() else (anchor.left - gap - menu.width).roundToInt()
            y = anchor.top.roundToInt().coerceIn(margin, max(margin, h - margin - menu.height))
            origin[0] = TransformOrigin(if (right) 0f else 1f, ((anchor.center.y - y) / menu.height).coerceIn(0f, 1f))
        } else {
            val above = anchor.center.y > h / 2f
            x = anchor.left.roundToInt().coerceIn(margin, max(margin, w - margin - menu.width))
            y =
                (if (above) anchor.top - gap - menu.height else anchor.bottom + gap)
                    .roundToInt()
                    .coerceIn(margin, max(margin, h - margin - menu.height))
            origin[0] = TransformOrigin(((anchor.center.x - x) / menu.width).coerceIn(0f, 1f), if (above) 1f else 0f)
        }
        layout(w, h) { menu.place(x, y) }
    }
}

/** Glassfin: the context menu's panel and rows (also shown inside other dialogs). */
@Composable
fun DialogPopupContent(
    title: String,
    dialogItems: List<DialogItemEntry>,
    waiting: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    dismissOnClick: Boolean = true,
    originOf: () -> TransformOrigin = { TransformOrigin.Center },
) {
    val motion = LocalGlassDialogMotion.current
    val focusRequesters = remember(dialogItems.size) { List(dialogItems.size) { FocusRequester() } }
    val firstSelected = remember(dialogItems) { dialogItems.indexOfFirst { it is DialogItem && it.selected } }
    LaunchedEffect(Unit) {
        val first = firstSelected.takeIf { it >= 0 } ?: dialogItems.indexOfFirst { it is DialogItem }
        focusRequesters.getOrNull(first)?.tryRequestFocus()
    }
    GlassMenuPanel(
        title = title.ifBlank { null },
        originOf = originOf,
        modifier = modifier,
        listState = rememberLazyListState(initialFirstVisibleItemIndex = firstSelected.coerceAtLeast(0)),
    ) {
        itemsIndexed(dialogItems) { index, item ->
            when (item) {
                is DialogItemDivider -> {
                    GlassMenuSeparator()
                }

                is DialogItem -> {
                    // Rows stay focusable while waiting (tvOS focuses the first row at once); only
                    // the click is held back, so the long press that opened the menu can't pick one.
                    GlassMenuSlotRow(
                        enabled = item.enabled,
                        onClick = {
                            if (waiting) return@GlassMenuSlotRow
                            if (dismissOnClick || item.dismissOnClick) {
                                // In a menu window the menu shrinks away first; the action
                                // still runs at once.
                                if (motion != null) motion.close(then = onDismissRequest) else onDismissRequest.invoke()
                            }
                            item.onClick.invoke()
                        },
                        headline = item.headlineContent,
                        overline = item.overlineContent,
                        supporting = item.supportingContent,
                        leading = item.leadingContent,
                        trailing = item.trailingContent,
                        focusRequester = focusRequesters[index],
                    )
                }
            }
        }
    }
}

@Composable
fun DialogPopup(
    params: DialogParams,
    onDismissRequest: () -> Unit,
    dismissOnClick: Boolean = true,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
) = DialogPopup(
    showDialog = true,
    waitToLoad = params.fromLongClick,
    title = params.title,
    dialogItems = params.items,
    onDismissRequest = onDismissRequest,
    dismissOnClick = dismissOnClick,
    properties = properties,
    elevation = elevation,
)

/**
 * A dialog that can be scrolled, typically for longer text content
 */
@Composable
fun ScrollableDialog(
    onDismissRequest: () -> Unit,
    width: Dp = 600.dp,
    maxHeight: Dp = 380.dp,
    itemSpacing: Dp = 8.dp,
    content: LazyListScope.() -> Unit,
) {
    val scrollAmount = 100f
    val columnState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun scroll(reverse: Boolean = false) {
        scope.launch(ExceptionHandler()) {
            columnState.scrollBy(if (reverse) -scrollAmount else scrollAmount)
        }
    }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
            ),
    ) {
        // Glassfin: set before the window is first shown, so it opens with the panel's own
        // animation and no flash of Android's darker default dim.
        rememberGlassDialogWindow(dim = DIALOG_DIM, fill = false, exitAnim = R.style.GlassDialogWindowAnim)
        val open = rememberDialogOpen()
        var at by remember { mutableStateOf(Offset.Zero) }
        ProvideGlassFrost {
            LazyColumn(
                state = columnState,
                contentPadding = PaddingValues(24.dp),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                content = content,
                modifier =
                    Modifier
                        .onGloballyPositioned { at = it.positionInWindow() }
                        .dialogOpening(open)
                        .width(width)
                        .heightIn(max = maxHeight)
                        .focusable()
                        .glassPanel(36, origin = { at })
                        .onKeyEvent {
                            if (it.type == KeyEventType.KeyUp) {
                                return@onKeyEvent false
                            }
                            if (it.key == Key.DirectionDown) {
                                scroll(false)
                                return@onKeyEvent true
                            }
                            if (it.key == Key.DirectionUp) {
                                scroll(true)
                                return@onKeyEvent true
                            }
                            return@onKeyEvent false
                        },
            )
        }
    }
}

/**
 * Shows a basic dialog
 */
@Composable
fun BasicDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = properties,
    ) {
        // Glassfin: the menu's dark glass panel, a little less round for larger sheets. The
        // window is set up before it's first shown, so it opens with the panel's own animation
        // and no flash of Android's darker default dim.
        rememberGlassDialogWindow(dim = DIALOG_DIM, fill = false, exitAnim = R.style.GlassDialogWindowAnim)
        val open = rememberDialogOpen()
        var at by remember { mutableStateOf(Offset.Zero) }
        ProvideGlassFrost {
            Box(
                modifier =
                    Modifier
                        .onGloballyPositioned { at = it.positionInWindow() }
                        .dialogOpening(open)
                        .glassPanel(36, origin = { at })
                        .padding(8.dp),
            ) {
                content()
            }
        }
    }
}

/** Glassfin: the page's dim behind a basic or scrolling dialog. */
private const val DIALOG_DIM = 0.3f

/** Glassfin: a basic dialog's way in, as an alert's: 250 ms, linear. */
private const val DIALOG_OPEN_MS = 250

@Composable
private fun rememberDialogOpen(): Animatable<Float, AnimationVector1D> {
    val open = remember { Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(DIALOG_OPEN_MS, easing = LinearEasing)) }
    return open
}

/**
 * Glassfin: a dialog panel's way in, scaling 0.9 to 1 as it fades in. Its alpha is applied to
 * each thing drawn rather than through an offscreen copy of the panel.
 */
private fun Modifier.dialogOpening(open: Animatable<Float, AnimationVector1D>): Modifier =
    graphicsLayer {
        val s = 0.9f + 0.1f * open.value
        scaleX = s
        scaleY = s
        alpha = open.value
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }

/**
 * Shows a confirmation dialog
 *
 * Glassfin: a tvOS alert, Confirm first and focused.
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    elevation: Dp = 1.dp,
    bodyColor: Color = Color.White.copy(alpha = 0.7f),
    @StringRes cancelStringRes: Int = R.string.cancel,
    @StringRes confirmStringRes: Int = R.string.confirm,
) = GlassAlert(
    onDismissRequest = onCancel,
    title = title,
    message = body,
    messageColor = bodyColor,
    buttons =
        listOf(
            GlassAlertButton(stringResource(confirmStringRes), onConfirm),
            GlassAlertButton(stringResource(cancelStringRes), onCancel),
        ),
)

/**
 * Content for a confirmation dialog
 */
@Composable
fun ConfirmDialogContent(
    title: String,
    body: String?,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    bodyColor: Color = Color.White.copy(alpha = 0.7f),
    @StringRes cancelStringRes: Int = R.string.cancel,
    @StringRes confirmStringRes: Int = R.string.confirm,
) = GlassAlertContent(
    title = title,
    message = body,
    messageColor = bodyColor,
    buttons =
        listOf(
            GlassAlertButton(stringResource(confirmStringRes), onConfirm),
            GlassAlertButton(stringResource(cancelStringRes), onCancel),
        ),
    modifier = modifier,
)

/** Glassfin: tvOS's delete alert, naming the item, with Delete in red. */
@Composable
fun ConfirmDeleteDialog(
    itemTitle: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    elevation: Dp = 3.dp,
) = GlassAlert(
    onDismissRequest = onCancel,
    title = if (itemTitle.isBlank()) stringResource(R.string.delete_item) else "Delete “$itemTitle”?",
    message = "This can't be undone.",
    initialFocus = 1,
    buttons =
        listOf(
            GlassAlertButton(stringResource(R.string.delete), onConfirm, destructive = true),
            GlassAlertButton(stringResource(R.string.cancel), onCancel),
        ),
)

fun chooseVersionParams(
    resources: Resources,
    sources: List<MediaSourceInfo>,
    chosenSourceId: UUID?,
    onClick: (Int) -> Unit,
): DialogParams =
    DialogParams(
        fromLongClick = false,
        title = resources.getString(R.string.choose_stream, resources.getString(R.string.version)),
        items =
            sources.filter { it.id.isNotNullOrBlank() }.mapIndexed { index, source ->
                val uuid = source.id?.toUUIDOrNull()
                val videoStream =
                    source.mediaStreams?.firstOrNull { it.type == MediaStreamType.VIDEO }
                val title = source.name ?: source.path ?: source.id ?: ""
                DialogItem(
                    headlineContent = {
                        Text(text = title)
                    },
                    leadingContent = {
                        SelectedLeadingContent(uuid != null && uuid == chosenSourceId)
                    },
                    supportingContent = {
                        val text =
                            remember {
                                buildList {
                                    videoStream?.displayTitle?.let(::add)
                                    source.bitrate?.let(::formatBitrate)?.let(::add)
                                }.joinToString(", ")
                            }
                        Text(text)
                    },
                    trailingContent = {
                        val runtime =
                            remember {
                                source.runTimeTicks
                                    ?.ticks
                                    ?.roundMinutes
                                    .toString()
                            }
                        Text(runtime)
                    },
                    onClick = { onClick.invoke(index) },
                )
            },
    )

@StringRes
fun resourceFor(type: MediaStreamType): Int =
    when (type) {
        MediaStreamType.AUDIO -> R.string.audio
        MediaStreamType.VIDEO -> R.string.video
        MediaStreamType.SUBTITLE -> R.string.subtitles
        MediaStreamType.EMBEDDED_IMAGE -> 0
        MediaStreamType.DATA -> 0
        MediaStreamType.LYRIC -> 0
    }

fun chooseStream(
    resources: Resources,
    streams: List<MediaStream>,
    streamChoice: StreamChoiceResult?,
    type: MediaStreamType,
    preferredSubtitleLanguage: String?,
    onClick: (Int) -> Unit,
): DialogParams {
    val filteredStreams = streams.filter { it.type == type }
    val currentIndex = streamChoice?.stream?.index
    return DialogParams(
        fromLongClick = false,
        title = resources.getString(R.string.choose_stream, resources.getString(resourceFor(type))),
        items =
            buildList {
                if (type == MediaStreamType.SUBTITLE) {
                    add(
                        DialogItem(
                            selected = currentIndex == null,
                            leadingContent = {
                                SelectedLeadingContent(currentIndex == null)
                            },
                            headlineContent = {
                                Text(text = stringResource(R.string.none))
                            },
                            supportingContent = {
                            },
                            trailingContent =
                                if (currentIndex == null && streamChoice != null) {
                                    {
                                        Text(
                                            text = streamChoice.reason.description.getString(),
                                        )
                                    }
                                } else {
                                    null
                                },
                            onClick = { onClick.invoke(TrackIndex.DISABLED) },
                        ),
                    )
                    add(
                        DialogItem(
                            leadingContent = {
                                SelectedLeadingContent(currentIndex == TrackIndex.ONLY_FORCED)
                            },
                            headlineContent = {
                                Text(text = stringResource(R.string.only_forced_subtitles))
                            },
                            supportingContent = {
                            },
                            onClick = { onClick.invoke(TrackIndex.ONLY_FORCED) },
                        ),
                    )
                    if (filteredStreams.isNotEmpty()) {
                        add(DialogItemDivider)
                    }
                }
                addAll(
                    filteredStreams
                        .let {
                            if (type == MediaStreamType.SUBTITLE && preferredSubtitleLanguage.isNotNullOrBlank()) {
                                it.sortedByDescending { it.language != null && it.language == preferredSubtitleLanguage }
                            } else {
                                it
                            }
                        }.mapIndexed { index, stream ->
                            val simpleStream = SimpleMediaStream.from(resources, stream, true)
                            DialogItem(
                                selected = currentIndex == stream.index,
                                leadingContent = {
                                    SelectedLeadingContent(currentIndex == stream.index)
                                },
                                headlineContent = {
                                    Text(
                                        text =
                                            simpleStream.streamTitle
                                                ?: simpleStream.displayTitle,
                                    )
                                },
                                supportingContent = {
                                    if (simpleStream.streamTitle != null) Text(text = simpleStream.displayTitle)
                                },
                                trailingContent =
                                    if (currentIndex == stream.index) {
                                        {
                                            Text(
                                                text = streamChoice.reason.description.getString(),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                onClick = { onClick.invoke(stream.index) },
                            )
                        },
                )
            },
    )
}
