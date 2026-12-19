package com.github.damontecres.wholphin.ui.playback.overlay

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.size.Scale
import com.github.damontecres.wholphin.services.ImageUrlService
import kotlin.math.roundToInt
import com.github.damontecres.wholphin.ui.glass.KeepInViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import org.jellyfin.sdk.model.api.ImageType
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.LockupShape
import com.github.damontecres.wholphin.ui.glass.Lockup
import com.github.damontecres.wholphin.ui.glass.GlassType
import com.github.damontecres.wholphin.ui.glass.GlassImage
import com.github.damontecres.wholphin.ui.LocalImageUrlService
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.data.model.Chapter
import com.github.damontecres.wholphin.ui.components.HiddenFocusBox
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChapterRowOverlay(
    player: Player,
    controllerViewState: ControllerViewState,
    chapters: List<Chapter>,
    hasNext: Boolean,
    onChangeState: (OverlayViewState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val chapterInteractionSources =
        remember(chapters.size) { List(chapters.size) { MutableInteractionSource() } }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val chapterIndex = remember { currentChapterIndex(chapters, player.currentPosition) }
    val listState = rememberLazyListState(chapterIndex)
    val focusRequester = remember { FocusRequester() }
    val hiddenFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        bringIntoViewRequester.bringIntoView()
        focusRequester.tryRequestFocus()
    }
    // Glassfin: a tvOS row of chapter stills (Glass Home's lockups) under a bold heading, inside
    // the player's 80 px margins; the still for the chapter now playing is focused first.
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val shape = ROW_STILL_SHAPE
    val currentIndex = chapterIndex
    Column(modifier = modifier) {
        HiddenFocusBox(hiddenFocusRequester) {
            onChangeState.invoke(OverlayViewState.CONTROLLER)
        }
        BasicText(
            text = stringResource(R.string.chapters),
            style = GlassType.Title3.bold,
            color = { Color.White },
            modifier = Modifier.padding(start = 80.ap),
        )
        val edge = with(LocalDensity.current) { 80.ap.toPx() }
        val keepInView = remember(edge) { KeepInViewSpec(edge) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides keepInView) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(start = 80.ap, end = 80.ap, top = 34.ap, bottom = 40.ap),
            horizontalArrangement = Arrangement.spacedBy(40.ap),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .focusRestorer(focusRequester)
                    .onFocusChanged {
                        if (it.hasFocus) {
                            controllerViewState.pulseControls()
                        }
                    }.focusProperties {
                        up = hiddenFocusRequester
                    },
        ) {
            itemsIndexed(chapters) { index, chapter ->
                val url = remember(chapter) { chapterStillUrl(imageUrlService, chapter, density) }
                Column(modifier = Modifier.width(shape.w.ap)) {
                    Lockup(
                        shape = shape,
                        onClick = {
                            player.seekTo(chapter.position.inWholeMilliseconds)
                            controllerViewState.hideControls()
                        },
                        onFocus = { controllerViewState.pulseControls() },
                        reserveCaption = false,
                        description = chapter.name ?: "Chapter ${index + 1}",
                        modifier =
                            Modifier
                                .ifElse(
                                    index == chapterIndex,
                                    Modifier
                                        .focusRequester(focusRequester)
                                        .bringIntoViewRequester(
                                            bringIntoViewRequester,
                                        ),
                                ).ifElse(
                                    index == 0,
                                    Modifier.focusProperties {
                                        // Prevent scrolling left on first card to prevent moving down
                                        left =
                                            if (isLtr) FocusRequester.Cancel else FocusRequester.Default
                                        right =
                                            if (isLtr) FocusRequester.Default else FocusRequester.Cancel
                                    },
                                ),
                    ) {
                        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f))) {
                            GlassImage(url)
                        }
                    }
                    Column(modifier = Modifier.padding(top = 16.ap)) {
                        BasicText(
                            text = if (index == currentIndex) "NOW PLAYING" else clockTime(chapter.position.inWholeMilliseconds),
                            style = GlassType.Caption3.semibold,
                            color = { Color.White.copy(alpha = 0.55f) },
                            maxLines = 1,
                        )
                        BasicText(
                            text = chapter.name ?: "Chapter ${index + 1}",
                            style = GlassType.Callout.semibold,
                            color = { Color.White },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        }
        if (hasNext) {
            // Down from the stills opens Up Next.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .onFocusChanged {
                        if (it.isFocused) onChangeState.invoke(OverlayViewState.QUEUE)
                    }.focusable(),
            )
        }
        Spacer(Modifier.height(14.ap))
    }
}

/** The chapter now playing at [positionMs] (the first or last when outside them all). */
internal fun currentChapterIndex(
    chapters: List<Chapter>,
    positionMs: Long,
): Int {
    if (chapters.isEmpty()) return 0
    val position = positionMs.milliseconds
    val index = chapters.indexOfFirst { it.position > position } - 1
    return if (index < 0) {
        // Didn't find a chapter, so it's either the first or last
        if (position < chapters.first().position) 0 else chapters.lastIndex
    } else {
        index
    }.coerceIn(0, chapters.lastIndex)
}

/** The stills in the chapter and Up Next rows. */
internal val ROW_STILL_SHAPE = LockupShape.LandscapeSmall

/** The still for [chapter], sized for the chapter row. */
internal fun chapterStillUrl(
    imageUrlService: ImageUrlService,
    chapter: Chapter,
    density: Float,
): String? =
    imageUrlService.getItemImageUrl(
        itemId = chapter.itemId,
        imageType = ImageType.CHAPTER,
        tag = chapter.tag,
        imageIndex = chapter.index,
        fillWidth = (ROW_STILL_SHAPE.w * 1.15f * density / 2f).toInt(),
        fillHeight = (ROW_STILL_SHAPE.h * 1.15f * density / 2f).toInt(),
    )

/**
 * Loads the stills the chapter row opens on (around the chapter now playing) into memory at the
 * size the row draws them, so they are there as the row slides in and appear without a fade.
 */
internal fun prefetchChapterStills(
    context: Context,
    imageUrlService: ImageUrlService,
    density: Float,
    chapters: List<Chapter>,
    positionMs: Long,
) {
    if (chapters.isEmpty()) return
    val current = currentChapterIndex(chapters, positionMs)
    val from = (current - 1).coerceAtLeast(0)
    val to = (current + ROW_PREFETCH_AHEAD).coerceAtMost(chapters.lastIndex)
    for (i in from..to) {
        chapterStillUrl(imageUrlService, chapters[i], density)?.let { prefetchRowStill(context, it, density) }
    }
}

/** Stills to load past the first one a row opens on: about a screen's width. */
internal const val ROW_PREFETCH_AHEAD = 6

/** One row still into memory, at the px size its lockup lays out at, filled as the lockup crops. */
internal fun prefetchRowStill(
    context: Context,
    url: String,
    density: Float,
) {
    val w = (ROW_STILL_SHAPE.w * density / 2f).roundToInt()
    val h = (ROW_STILL_SHAPE.h * density / 2f).roundToInt()
    context.imageLoader.enqueue(
        ImageRequest
            .Builder(context)
            .data(url)
            .size(w, h)
            .scale(Scale.FILL)
            .build(),
    )
}
