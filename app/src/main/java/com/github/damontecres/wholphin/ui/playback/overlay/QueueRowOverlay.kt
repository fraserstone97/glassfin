package com.github.damontecres.wholphin.ui.playback.overlay

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import com.github.damontecres.wholphin.services.ImageUrlService
import com.github.damontecres.wholphin.ui.glass.KeepInViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import com.github.damontecres.wholphin.ui.glass.semibold
import com.github.damontecres.wholphin.ui.glass.glassUrl
import com.github.damontecres.wholphin.ui.glass.bold
import com.github.damontecres.wholphin.ui.glass.ap
import com.github.damontecres.wholphin.ui.glass.TileArt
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import com.github.damontecres.wholphin.data.model.BaseItem
import com.github.damontecres.wholphin.data.model.PlaylistItem
import com.github.damontecres.wholphin.ui.components.HiddenFocusBox
import com.github.damontecres.wholphin.ui.ifElse
import com.github.damontecres.wholphin.ui.playback.ControllerViewState
import com.github.damontecres.wholphin.ui.tryRequestFocus

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QueueRowOverlay(
    queue: List<PlaylistItem>,
    controllerViewState: ControllerViewState,
    nextState: OverlayViewState,
    onChangeState: (OverlayViewState) -> Unit,
    onClickPlaylist: (BaseItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val hiddenFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    // Glassfin: Up Next as a tvOS row of landscape lockups with the title and episode under each.
    val imageUrlService = LocalImageUrlService.current
    val density = LocalDensity.current.density
    val shape = ROW_STILL_SHAPE
    Column(modifier = modifier) {
        HiddenFocusBox(hiddenFocusRequester) {
            onChangeState.invoke(nextState)
        }
        BasicText(
            text = "Up Next",
            style = GlassType.Title3.bold,
            color = { Color.White },
            modifier = Modifier.padding(start = 80.ap),
        )
        val edge = with(LocalDensity.current) { 80.ap.toPx() }
        val keepInView = remember(edge) { KeepInViewSpec(edge) }
        CompositionLocalProvider(LocalBringIntoViewSpec provides keepInView) {
        LazyRow(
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
                    },
        ) {
            itemsIndexed(queue) { index, item ->
                val url = remember(item.item.id) { queueStillUrl(imageUrlService, item.item, density) }
                Column(modifier = Modifier.width(shape.w.ap)) {
                    Lockup(
                        shape = shape,
                        onClick = {
                            onClickPlaylist.invoke(item.item)
                            controllerViewState.hideControls()
                        },
                        onFocus = { controllerViewState.pulseControls() },
                        reserveCaption = false,
                        description = item.item.title,
                        modifier =
                            Modifier.ifElse(
                                index == 0,
                                Modifier.focusRequester(focusRequester),
                            ),
                    ) {
                        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.08f))) {
                            GlassImage(url)
                        }
                    }
                    Column(modifier = Modifier.padding(top = 16.ap)) {
                        playerSubtitle(item.item)?.let {
                            BasicText(
                                text = it.uppercase(),
                                style = GlassType.Caption3.semibold,
                                color = { Color.White.copy(alpha = 0.55f) },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicText(
                            text = item.item.title ?: "",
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
        Spacer(Modifier.height(14.ap))
    }
}

/** The still for [item], sized for the Up Next row. */
internal fun queueStillUrl(
    imageUrlService: ImageUrlService,
    item: BaseItem,
    density: Float,
): String? =
    imageUrlService.glassUrl(
        item,
        TileArt.Landscape,
        (ROW_STILL_SHAPE.w * 1.15f * density / 2f).toInt(),
        (ROW_STILL_SHAPE.h * 1.15f * density / 2f).toInt(),
    )

/** Loads the first stills of the Up Next row into memory, as [prefetchChapterStills] does. */
internal fun prefetchQueueStills(
    context: Context,
    imageUrlService: ImageUrlService,
    density: Float,
    queue: List<PlaylistItem>,
) {
    queue.take(ROW_PREFETCH_AHEAD + 1).forEach { item ->
        queueStillUrl(imageUrlService, item.item, density)?.let { prefetchRowStill(context, it, density) }
    }
}
